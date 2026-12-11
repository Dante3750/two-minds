-- Rematch: you can rematch the person you just played, even a quick-match stranger (never someone blocked),
-- and the invite says it's a rematch ("Rohan wants a rematch! ⚔️").
begin;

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

create or replace function game.push_match_player() returns trigger language plpgsql security definer set search_path = public as $$
declare m matches; host_name text;
begin
  select * into m from matches where id = new.match_id;
  if m.id is null then return null; end if;
  host_name := (select name from profiles where id = m.host);
  -- invited to a live match
  if tg_op = 'INSERT' and new.state = 'invited' and m.mode = 'live' then
    perform game.notify(new.user_id, 'live_invite', jsonb_strip_nulls(jsonb_build_object('name', host_name, 'topic', m.topic_id, 'match', m.id, 'key', 'l:' || m.id,
      'rematch', case when m.rematch_of is not null then '1' end)));
  end if;
  if tg_op = 'UPDATE' and new.state = 'done' and old.state is distinct from 'done' and m.mode = 'challenge' then
    if new.user_id = m.host then
      -- the challenger finished: the friends they challenged can play now
      perform game.notify(p.user_id, 'challenge', jsonb_strip_nulls(jsonb_build_object('name', host_name, 'topic', m.topic_id, 'match', m.id, 'key', 'c:' || m.id,
        'rematch', case when m.rematch_of is not null then '1' end)))
      from match_players p where p.match_id = m.id and p.state = 'invited';
    else
      -- someone played my challenge: tell me how it went
      perform game.notify(m.host, 'result', jsonb_build_object('name', (select name from profiles where id = new.user_id), 'topic', m.topic_id, 'match', m.id,
        'score', new.score::text, 'my', coalesce((select score from match_players where match_id = m.id and user_id = m.host), 0)::text, 'key', 'r:' || m.id));
    end if;
  end if;
  return null;
end $$;

commit;
