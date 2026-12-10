-- Replay opponents: when nobody is online for Quick Match, play against a real player's recorded match.
-- The replay reuses the bot machinery: the recorded answers and times go in matches.bot.picks, plus who played them.
begin;

alter table public.matches drop constraint matches_mode_check;
alter table public.matches add constraint matches_mode_check check (mode in ('bot','live','quick','challenge','daily','replay'));

create or replace function game.match_view(m uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'id', x.id, 'mode', x.mode, 'topic', x.topic_id, 'time_ms', x.time_ms, 'status', x.status, 'host', x.host,
    'practice', x.practice, 'created_at', x.created_at, 'started_at', x.started_at,
    'bot', case when x.bot is null then null else jsonb_build_object('name', x.bot->>'name', 'level', (x.bot->>'level')::int, 'lv', (x.bot->>'lv')::int,
                 'replay', x.bot ? 'user', 'xp', (x.bot->>'xp')::int, 'color', x.bot->>'color', 'frame', x.bot->>'frame', 'username', x.bot->>'username') end,
    'players', (select coalesce(jsonb_agg(game.player_card(p.user_id) || jsonb_build_object('seat', p.seat, 'state', p.state, 'score', p.score, 'result', p.result, 'xp_gained', p.xp) order by p.seat), '[]')
                from match_players p where p.match_id = x.id))
  from matches x where x.id = m
$$;

create or replace function public.submit_answer(p_match uuid, p_round int, p_option int, p_ms int) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); x matches; a answers; elapsed int; v_ms int; orig int; pts int; total int;
        right_pos int; opp jsonb := null; o answers; gpick int; gms int; gpts int; i int;
begin
  select * into x from matches where id = p_match;
  select * into a from answers where match_id = p_match and user_id = u and round = p_round for update;
  if x.id is null or a.match_id is null then raise exception 'round not served' using errcode = 'P0001'; end if;
  if a.choice is not null then raise exception 'already answered' using errcode = 'P0001'; end if;

  elapsed := (extract(epoch from (now() - a.served_at)) * 1000)::int;
  if p_option between 0 and 3 and elapsed <= x.time_ms + 5000 then
    v_ms := least(x.time_ms, greatest(coalesce(p_ms, x.time_ms), elapsed - 2000, 0));
    orig := x.orders[p_round * 4 + p_option + 1];
  else
    v_ms := x.time_ms; orig := -1;
  end if;
  pts := case when orig = 0 then game.points(x.time_ms - v_ms, x.time_ms, p_round = 6) else 0 end;
  update answers set choice = orig, ms = v_ms, points = pts, answered_at = now() where match_id = p_match and user_id = u and round = p_round;
  update match_players set last_active = now() where match_id = p_match and user_id = u;
  select sum(points) into total from answers where match_id = p_match and user_id = u;

  for i in 0..3 loop if x.orders[p_round * 4 + i + 1] = 0 then right_pos := i; end if; end loop;

  -- the other side's answer for this round, now that mine is in
  if x.bot is not null then
    gpick := (x.bot->'picks'->p_round->>0)::int; gms := (x.bot->'picks'->p_round->>1)::int;
    gpts := case when gpick = 0 then game.points(x.time_ms - gms, x.time_ms, p_round = 6) else 0 end;
    opp := jsonb_build_object('option', case when gpick = -1 then -1 else (select k from generate_series(0, 3) k where x.orders[p_round * 4 + k + 1] = gpick) end, 'ms', gms, 'points', gpts);
  else
    select an.* into o from answers an
    where an.match_id = p_match and an.user_id <> u and an.round = p_round and an.choice is not null
      and (x.mode <> 'challenge' or an.user_id = x.host or u = x.host)
    order by (an.user_id = x.host) desc limit 1;
    if o.match_id is not null then
      opp := jsonb_build_object('user', o.user_id, 'option', case when o.choice = -1 then -1 else (select k from generate_series(0, 3) k where x.orders[p_round * 4 + k + 1] = o.choice) end, 'ms', o.ms, 'points', o.points);
    end if;
  end if;
  return jsonb_build_object('round', p_round, 'right', right_pos, 'you', jsonb_build_object('option', case when orig = -1 then -1 else p_option end, 'ms', v_ms, 'points', pts, 'total', total), 'opp', opp);
end $$;

create or replace function public.match_detail(p_match uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare u uuid := game.me(); x matches;
begin
  select * into x from matches where id = p_match;
  if not exists (select 1 from match_players where match_id = p_match and user_id = u and state = 'done') then raise exception 'finish the match first' using errcode = '42501'; end if;
  return game.match_view(p_match) || jsonb_build_object('rounds', (
    select jsonb_agg(jsonb_build_object('round', r - 1, 'q', q.q, 'a', q.a, 'question_id', null,
      'picks', (select jsonb_object_agg(an.user_id, jsonb_build_object('choice', an.choice, 'text', case when an.choice between 1 and 3 then q.w[an.choice] when an.choice = 0 then q.a end, 'ms', an.ms, 'points', an.points))
                from answers an join match_players mp on mp.match_id = an.match_id and mp.user_id = an.user_id
                where an.match_id = p_match and an.round = r - 1 and (mp.state = 'done' or an.user_id = u)),
      'bot', case when x.bot is null then null else jsonb_build_object('choice', (x.bot->'picks'->(r::int - 1)->>0)::int,
             'ms', (x.bot->'picks'->(r::int - 1)->>1)::int,
             'points', case when (x.bot->'picks'->(r::int - 1)->>0)::int = 0 then game.points(x.time_ms - (x.bot->'picks'->(r::int - 1)->>1)::int, x.time_ms, r = 7) else 0 end,
             'text', case when (x.bot->'picks'->(r::int - 1)->>0)::int between 1 and 3 then q.w[(x.bot->'picks'->(r::int - 1)->>0)::int] when (x.bot->'picks'->(r::int - 1)->>0)::int = 0 then q.a end) end)
      order by r)
    from unnest(x.qids) with ordinality t(qid, r) join questions q on q.id = t.qid));
end $$;

-- Pick a real, finished 7-round game on this topic (same answer time) by someone else, preferring questions
-- I haven't seen, and start a match where their answers and timing play back round by round.
create function public.replay_match(p_topic text, p_time_ms int default 10000) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); src_match uuid; src_user uuid; ids bigint[]; v_picks jsonb; m uuid; prof profiles;
begin
  if p_time_ms not in (10000, 15000) then p_time_ms := 10000; end if;
  if p_topic <> 'mixed' and not exists (select 1 from topics where id = p_topic) then raise exception 'unknown topic' using errcode = '22023'; end if;
  delete from quick_queue where user_id = u;

  select c.mid, c.uid, c.qids into src_match, src_user, ids from (
    select x.id mid, mp.user_id uid, x.qids
    from matches x join match_players mp on mp.match_id = x.id
    where x.topic_id = p_topic and x.time_ms = p_time_ms and not x.practice and mp.state = 'done' and mp.user_id <> u
      and (select count(*) from answers a where a.match_id = x.id and a.user_id = mp.user_id and a.choice is not null) = 7
      and exists (select 1 from answers a where a.match_id = x.id and a.user_id = mp.user_id and a.choice >= 0)   -- they actually played
    order by x.created_at desc limit 300
  ) c
  order by (select count(*) from seen s where s.user_id = u and s.question_id = any(c.qids)), random()
  limit 1;
  if src_match is null then return null; end if;

  select jsonb_agg(jsonb_build_array(choice, ms) order by round) into v_picks from answers where match_id = src_match and user_id = src_user;
  select * into prof from profiles where id = src_user;
  insert into matches (mode, topic_id, qids, orders, time_ms, status, host, bot, started_at)
  values ('replay', p_topic, ids, game.new_orders(), p_time_ms, 'playing', u,
          jsonb_build_object('name', prof.name, 'username', prof.username, 'color', prof.color, 'frame', prof.frame, 'xp', prof.xp,
                             'level', 1, 'lv', 0, 'user', src_user, 'from', src_match, 'picks', v_picks), now())
  returning id into m;
  insert into match_players (match_id, user_id, seat, state) values (m, u, 1, 'playing');
  return game.match_view(m);
end $$;

revoke execute on function public.replay_match(text, int) from public, anon;
grant execute on function public.replay_match(text, int) to authenticated;

commit;
