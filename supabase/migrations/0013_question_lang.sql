-- Questions in every language.
-- A question is stored once; questions.tr holds its Hindi and Malayalam text ({"hi": {"q","a","w"}, "ml": {...}}).
-- Each player gets it in their own language (profiles.lang), so two players with different languages share the same
-- question and the same answers. questions.lang marks a question that only works in one language (an idiom,
-- regional cinema): it's only used when everyone playing uses that language, never for links or the Daily Duel.
begin;

alter table public.questions add column tr jsonb, add column lang text check (lang in ('hi','ml'));
alter table public.profiles add column lang text not null default 'en' check (lang in ('en','hi','ml'));

-- the app says which language this player wants questions in
create function public.set_lang(p_lang text) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if p_lang not in ('en','hi','ml') then p_lang := 'en'; end if;
  update profiles set lang = p_lang where id = u;
  return p_lang;
end $$;
revoke execute on function public.set_lang(text) from public, anon;
grant execute on function public.set_lang(text) to authenticated;

-- a question in a language: its translation when there is one, otherwise the original
create function game.qt(q public.questions, l text) returns jsonb language sql immutable as $$
  select jsonb_build_object('q', coalesce(q.tr->l->>'q', q.q), 'a', coalesce(q.tr->l->>'a', q.a),
                            'w', case when jsonb_array_length(coalesce(q.tr->l->'w', '[]')) = 3 then q.tr->l->'w' else to_jsonb(q.w) end)
$$;

create or replace function game.pick(p_topic text, p_users uuid[]) returns bigint[] language sql volatile security definer set search_path = public as $$
  with seen_by as (
    select question_id, count(*) n, max(seen_at) last from seen where user_id = any(p_users) group by question_id
  ), chosen as (
    select q.id, q.difficulty from questions q left join seen_by s on s.question_id = q.id
    where q.status = 'live' and (p_topic in ('mixed','daily') or q.topic_id = p_topic)
      -- questions in only one language: only when the caller allows it and everyone playing uses that language
      and (q.lang is null or (current_setting('twominds.lang_ok', true) = '1'
           and q.lang = all(select coalesce(pr.lang, 'en') from profiles pr where pr.id = any(p_users))))
    order by coalesce(s.n, 0), s.last nulls first, random()
    limit 7
  )
  select array_agg(id order by difficulty, random()) from chosen
$$;

create or replace function public.start_match(p_mode text, p_topic text, p_opponent uuid default null, p_bot_level int default 1, p_time_ms int default 10000, p_rematch uuid default null) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); m uuid; ids bigint[]; ord smallint[]; d date := (now() at time zone 'utc')::date; prac boolean := false;
begin
  if p_mode not in ('bot','live','challenge','daily') then raise exception 'unknown mode %', p_mode using errcode = '22023'; end if;
  if p_time_ms not in (10000, 15000) then p_time_ms := 10000; end if;
  if p_mode <> 'daily' and p_topic <> 'mixed' and not exists (select 1 from topics where id = p_topic) then raise exception 'unknown topic' using errcode = '22023'; end if;
  -- a rematch must point at a match I played in
  if p_rematch is not null and not exists (select 1 from match_players where match_id = p_rematch and user_id = u) then p_rematch := null; end if;
  -- friends, or the person I just played (a quick-match stranger can be rematched), never someone blocked
  if p_opponent is not null and (p_opponent = u or game.blocked(u, p_opponent) or not (game.are_friends(u, p_opponent)
      or (p_rematch is not null and exists (select 1 from match_players where match_id = p_rematch and user_id = p_opponent)))) then
    raise exception 'you can only invite friends' using errcode = '42501';
  end if;
  if p_mode = 'live' and p_opponent is null then raise exception 'pick a friend to play live' using errcode = '22023'; end if;

  if p_mode = 'daily' then
    -- the same seven questions for everyone today; the first play counts, replays are practice
    select qids, orders into ids, ord from daily where day = d;
    if ids is null then
      ids := game.pick('daily', '{}'); ord := game.new_orders();
      insert into daily (day, qids, orders) values (d, ids, ord) on conflict (day) do nothing;
      select qids, orders into ids, ord from daily where day = d;
    end if;
    prac := exists (select 1 from matches x join match_players p on p.match_id = x.id where x.mode = 'daily' and x.day = d and p.user_id = u and not x.practice);
    p_topic := 'daily';
  else
    -- one-language questions are fine for practice and live (we know who plays); never for links or the daily
    perform set_config('twominds.lang_ok', case when p_mode in ('bot','live') then '1' else '0' end, true);
    ids := game.pick(p_topic, array_remove(array[u, p_opponent], null)); ord := game.new_orders();
  end if;
  if coalesce(array_length(ids, 1), 0) < 7 then raise exception 'not enough questions in this topic yet' using errcode = 'P0001'; end if;

  insert into matches (mode, topic_id, qids, orders, time_ms, status, host, bot, practice, day, rematch_of, started_at)
  values (p_mode, p_topic, ids, ord, p_time_ms, case when p_mode = 'live' then 'waiting' else 'playing' end, u,
          case when p_mode = 'bot' then game.bot_for(ids, least(2, greatest(0, p_bot_level)), p_time_ms) end,
          prac, case when p_mode = 'daily' then d end, p_rematch, case when p_mode <> 'live' then now() end)
  returning id into m;
  insert into match_players (match_id, user_id, seat, state) values (m, u, 1, case when p_mode = 'live' then 'ready' else 'playing' end);
  if p_opponent is not null then
    insert into match_players (match_id, user_id, seat, state) values (m, p_opponent, 2, 'invited');
  end if;
  return game.match_view(m);
end $$;

create or replace function public.quick_match(p_topic text, p_time_ms int default 10000) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); other uuid; m uuid; ids bigint[];
begin
  if game.is_off('quick') then raise exception 'Quick match is resting for a bit. Try a practice match!' using errcode = 'P0001'; end if;
  if p_time_ms not in (10000, 15000) then p_time_ms := 10000; end if;
  if p_topic <> 'mixed' and not exists (select 1 from topics where id = p_topic) then raise exception 'unknown topic' using errcode = '22023'; end if;
  -- someone may already have matched me
  select x.id into m from matches x join match_players p on p.match_id = x.id
  where p.user_id = u and x.mode = 'quick' and x.status = 'playing' and p.state = 'playing' and x.created_at > now() - interval '2 minutes'
    and not exists (select 1 from answers where match_id = x.id and user_id = u)
  order by x.created_at desc limit 1;
  if m is not null then delete from quick_queue where user_id = u; return game.match_view(m); end if;

  delete from quick_queue where created_at < now() - interval '30 seconds';
  select user_id into other from quick_queue
  where topic_id = p_topic and time_ms = p_time_ms and user_id <> u and not game.blocked(u, user_id)
  order by created_at limit 1 for update skip locked;
  if other is null then
    insert into quick_queue (user_id, topic_id, time_ms) values (u, p_topic, p_time_ms)
    on conflict (user_id) do update set topic_id = excluded.topic_id, time_ms = excluded.time_ms, created_at = now();
    return null;
  end if;
  delete from quick_queue where user_id in (u, other);
  perform set_config('twominds.lang_ok', '1', true);
  ids := game.pick(p_topic, array[u, other]);
  if coalesce(array_length(ids, 1), 0) < 7 then raise exception 'not enough questions in this topic yet' using errcode = 'P0001'; end if;
  insert into matches (mode, topic_id, qids, orders, time_ms, status, host, started_at)
  values ('quick', p_topic, ids, game.new_orders(), p_time_ms, 'playing', other, now()) returning id into m;
  insert into match_players (match_id, user_id, seat, state) values (m, other, 1, 'playing'), (m, u, 2, 'playing');
  return game.match_view(m);
end $$;

create or replace function public.replay_match(p_topic text, p_time_ms int default 10000) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); src_match uuid; src_user uuid; ids bigint[]; v_picks jsonb; m uuid; prof profiles;
begin
  if game.is_off('replay') then return null; end if;
  if p_time_ms not in (10000, 15000) then p_time_ms := 10000; end if;
  if p_topic <> 'mixed' and not exists (select 1 from topics where id = p_topic) then raise exception 'unknown topic' using errcode = '22023'; end if;
  delete from quick_queue where user_id = u;

  select c.mid, c.uid, c.qids into src_match, src_user, ids from (
    select x.id mid, mp.user_id uid, x.qids
    from matches x join match_players mp on mp.match_id = x.id
    where x.topic_id = p_topic and x.time_ms = p_time_ms and not x.practice and mp.state = 'done' and mp.user_id <> u
      and not game.blocked(u, mp.user_id)
      -- skip recorded games that used a one-language question in a language I don't play in
      and not exists (select 1 from questions qq where qq.id = any(x.qids) and qq.lang is not null
                      and qq.lang <> coalesce((select lang from profiles where id = u), 'en'))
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

create or replace function public.get_round(p_match uuid, p_round int) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); x matches; p match_players; q questions; opts text[]; i int; ghost int; done_rounds int; t jsonb;
begin
  select * into x from matches where id = p_match;
  select * into p from match_players where match_id = p_match and user_id = u;
  if x.id is null or p.user_id is null then raise exception 'match not found' using errcode = 'P0002'; end if;
  if x.status <> 'playing' or p.state <> 'playing' then raise exception 'match is not in play' using errcode = 'P0001'; end if;
  if p_round < 0 or p_round > 6 then raise exception 'bad round' using errcode = '22023'; end if;
  select count(*) into done_rounds from answers where match_id = p_match and user_id = u and choice is not null;
  if p_round > done_rounds then raise exception 'answer the earlier rounds first' using errcode = 'P0001'; end if;

  insert into answers (match_id, user_id, round) values (p_match, u, p_round) on conflict do nothing;
  update match_players set last_active = now() where match_id = p_match and user_id = u;
  select * into q from questions where id = x.qids[p_round + 1];
  insert into seen (user_id, question_id) values (u, q.id) on conflict (user_id, question_id) do update set seen_at = now();
  t := game.qt(q, (select lang from profiles where id = u));      -- in my language when we have it
  for i in 0..3 loop
    opts[i + 1] := case when x.orders[p_round * 4 + i + 1] = 0 then t->>'a' else t->'w'->>(x.orders[p_round * 4 + i + 1] - 1) end;
  end loop;
  -- when the other side "answers": the bot's time, or the challenger's (only the time, never the pick)
  if x.bot is not null then ghost := (x.bot->'picks'->p_round->>1)::int;
  elsif x.mode = 'challenge' and u <> x.host then
    select case when choice = -1 then null else ms end into ghost from answers where match_id = p_match and user_id = x.host and round = p_round;
  end if;
  return jsonb_build_object('round', p_round, 'q', t->>'q', 'options', to_jsonb(opts), 'time_ms', x.time_ms, 'bonus', p_round = 6,
    'topic', q.topic_id, 'new', q.added_at > now() - interval '7 days' and q.source <> 'bank', 'ghost_ms', ghost);
end $$;

create or replace function public.match_detail(p_match uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare u uuid := game.me(); x matches; l text := coalesce((select lang from profiles where id = game.me()), 'en');
begin
  select * into x from matches where id = p_match;
  if not exists (select 1 from match_players where match_id = p_match and user_id = u and state = 'done') then raise exception 'finish the match first' using errcode = '42501'; end if;
  return game.match_view(p_match) || jsonb_build_object('rounds', (
    select jsonb_agg(jsonb_build_object('round', r - 1, 'q', game.qt(row(q.*)::public.questions, l)->>'q', 'a', game.qt(row(q.*)::public.questions, l)->>'a', 'question_id', null,
      'picks', (select jsonb_object_agg(an.user_id, jsonb_build_object('choice', an.choice, 'text', case when an.choice between 1 and 3 then game.qt(row(q.*)::public.questions, l)->'w'->>(an.choice - 1) when an.choice = 0 then game.qt(row(q.*)::public.questions, l)->>'a' end, 'ms', an.ms, 'points', an.points))
                from answers an join match_players mp on mp.match_id = an.match_id and mp.user_id = an.user_id
                where an.match_id = p_match and an.round = r - 1 and (mp.state = 'done' or an.user_id = u)),
      'bot', case when x.bot is null then null else jsonb_build_object('choice', (x.bot->'picks'->(r::int - 1)->>0)::int,
             'ms', (x.bot->'picks'->(r::int - 1)->>1)::int,
             'points', case when (x.bot->'picks'->(r::int - 1)->>0)::int = 0 then game.points(x.time_ms - (x.bot->'picks'->(r::int - 1)->>1)::int, x.time_ms, r = 7) else 0 end,
             'text', case when (x.bot->'picks'->(r::int - 1)->>0)::int between 1 and 3 then game.qt(row(q.*)::public.questions, l)->'w'->>((x.bot->'picks'->(r::int - 1)->>0)::int - 1) when (x.bot->'picks'->(r::int - 1)->>0)::int = 0 then game.qt(row(q.*)::public.questions, l)->>'a' end) end)
      order by r)
    from unnest(x.qids) with ordinality t(qid, r) join questions q on q.id = t.qid));
end $$;

commit;
