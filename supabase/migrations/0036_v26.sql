-- 2.6: a freeze for the one daily streak, frames you earn, a daily question for everyone, weekend tournaments,
-- the end-of-season card, home announcements, and everything the admin web portal needs.
begin;

-- ============================================================ streak freeze for the daily goal
-- Every 7 days of streak earns a freeze (hold at most 2); missing a day spends one automatically.
-- Freezes can also be bought with spare XP (XP you spend never lowers your level).
alter table public.profiles add column goal_freezes int not null default 0, add column goal_frozen date[] not null default '{}',
                            add column xp_spent int not null default 0, add column banned boolean not null default false;

create or replace function public.my_day() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); today date := (now() at time zone 'Asia/Kolkata')::date; n int; p profiles; missed int;
begin
  select * into p from profiles where id = u for update;
  -- missed days since the last goal: cover them with freezes if there are enough
  if p.goal_day is not null and p.goal_day < today - 1 and p.goal_streak > 0 then
    missed := (today - 1) - p.goal_day;
    if missed <= p.goal_freezes then
      p.goal_frozen := p.goal_frozen || array(select p.goal_day + g from generate_series(1, missed) g);
      p.goal_freezes := p.goal_freezes - missed; p.goal_day := today - 1;
      update profiles set goal_freezes = p.goal_freezes, goal_day = p.goal_day, goal_frozen = p.goal_frozen where id = u;
      perform game.notify(u, 'freeze_used', jsonb_build_object('key', 'fz:' || today, 'days', missed));
    end if;
  end if;
  n := game.acts_on(u, today);
  if n >= 2 and (p.goal_day is null or p.goal_day < today) then
    p.goal_streak := case when p.goal_day = today - 1 then p.goal_streak + 1 else 1 end;
    p.goal_day := today; p.goal_best := greatest(p.goal_best, p.goal_streak);
    if p.goal_streak % 7 = 0 then p.goal_freezes := least(2, p.goal_freezes + 1); end if;
    update profiles set goal_day = p.goal_day, goal_streak = p.goal_streak, goal_best = p.goal_best, goal_freezes = p.goal_freezes where id = u;
  end if;
  return jsonb_build_object('done', n, 'goal', 2, 'met', p.goal_day = today,
    'streak', case when p.goal_day >= today - 1 then p.goal_streak else 0 end, 'best', p.goal_best,
    'freezes', p.goal_freezes, 'spare_xp', p.xp - p.xp_spent, 'next_freeze', 7 - (case when p.goal_day >= today - 1 then p.goal_streak else 0 end) % 7,
    -- the last 30 days: played (goal met), frozen, some (played but under the goal) or none
    'days', (select jsonb_agg(jsonb_build_object('d', d, 's',
        case when d = any(p.goal_frozen) then 'frozen' when game.acts_on(u, d) >= 2 then 'played' when game.acts_on(u, d) > 0 then 'some' else 'none' end) order by d)
      from generate_series(today - 29, today, interval '1 day') g, lateral (select g::date d) x));
end $$;

create function public.buy_freeze() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); p profiles;
begin
  select * into p from profiles where id = u for update;
  if p.goal_freezes >= 2 then raise exception 'you already hold 2 freezes' using errcode = 'P0001'; end if;
  if p.xp - p.xp_spent < 300 then raise exception 'a freeze costs 300 spare XP' using errcode = 'P0001'; end if;
  update profiles set goal_freezes = goal_freezes + 1, xp_spent = xp_spent + 300 where id = u;
  return public.my_day();
end $$;

-- banned players can't play
create or replace function game.need_profile() returns uuid language plpgsql stable security definer set search_path = public as $$
declare u uuid := game.me(); b boolean;
begin
  select banned into b from profiles where id = u;
  if b is null then raise exception 'create your profile first' using errcode = 'P0002'; end if;
  if b then raise exception 'this account is suspended' using errcode = '42501'; end if;
  return u;
end $$;

-- ============================================================ frames you earn: the best league and season tier you ever reached
alter table public.profiles add column league_best smallint not null default 0, add column season_best smallint not null default 0;
create function game.tier_index(pts int) returns smallint language sql immutable as $$
  select (case when pts >= 4500 then 4 when pts >= 2500 then 3 when pts >= 1200 then 2 when pts >= 400 then 1 else 0 end)::smallint
$$;
create or replace function game.sync_league_tier() returns trigger language plpgsql security definer set search_path = public as $$
begin
  update profiles set league_tier = new.tier, league_best = greatest(league_best, new.tier)
  where id = new.user_id and (league_tier is distinct from new.tier or league_best < new.tier);
  return new;
end $$;


-- ============================================================ which frames you've earned (the old check only knew the season tiers)
-- league frames l0..l6 (best league ever), season tiers (best tier ever), heart (squad badge), flame (30-day best streak),
-- event frames (the event's badge), and b:<badge> for any badge you own
create function game.frame_ok(u uuid, f text) returns boolean language sql stable security definer set search_path = public as $$
  select f is null or exists (select 1 from profiles p where p.id = u and (
       (f ~ '^l[0-6]$' and substr(f, 2)::int <= p.league_best)
    or (f in ('bronze', 'silver', 'gold', 'plat', 'diamond') and array_position(array['bronze', 'silver', 'gold', 'plat', 'diamond'], f) - 1 <= greatest(p.season_best, game.tier_index(p.season_pts)))
    or (f = 'heart' and 'squad' = any(p.badges))
    or (f = 'flame' and greatest(p.goal_best, p.streak_best) >= 30)
    or (f like 'b:%' and substr(f, 3) = any(p.badges))
    or exists (select 1 from events e where e.frame = f and e.badge = any(p.badges))))
$$;
alter table public.profiles drop constraint if exists profiles_frame_check;
create function game.check_frame() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if new.frame is distinct from old.frame and not game.frame_ok(new.id, new.frame) then
    raise exception 'you have not unlocked that frame yet' using errcode = 'P0001';
  end if;
  return new;
end $$;
create trigger check_frame before update of frame on public.profiles for each row execute function game.check_frame();

create function public.my_frames() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('league_best', p.league_best, 'season_best', greatest(p.season_best, game.tier_index(p.season_pts)),
    'streak_best', greatest(p.goal_best, p.streak_best), 'badges', to_jsonb(p.badges),
    'events', coalesce((select jsonb_agg(jsonb_build_object('frame', e.frame, 'badge', e.badge, 'name', e.name, 'goal', e.goal)) from events e where e.frame is not null), '[]'))
  from profiles p where p.id = auth.uid()
$$;

-- friends you played most recently (any game), newest first
create function public.recent_friends() returns jsonb language sql stable security definer set search_path = public as $$
  with f as (select case when user_a = auth.uid() then user_b else user_a end id from friendships where status = 'accepted' and auth.uid() in (user_a, user_b)),
  t as (
    select o.user_id id, max(m.created_at) at from match_players me join match_players o on o.match_id = me.match_id and o.user_id <> me.user_id
      join matches m on m.id = me.match_id where me.user_id = auth.uid() and o.user_id in (select id from f) group by o.user_id
    union all select case when drawer = auth.uid() then guesser else drawer end, max(created_at) from draw_turns where auth.uid() in (drawer, guesser) group by 1
    union all select case when from_id = auth.uid() then to_id else from_id end, max(created_at) from hum_turns where auth.uid() in (from_id, to_id) group by 1)
  select coalesce(jsonb_agg(id order by at desc), '[]') from (select id, max(at) at from t where id in (select id from f) group by id order by 2 desc limit 5) x
$$;

-- ============================================================ the end-of-season card
create table public.season_results (
  user_id uuid not null references public.profiles(id) on delete cascade,
  season  text not null,
  pts     int not null,
  tier    smallint not null,
  seen    boolean not null default false,
  primary key (user_id, season)
);
alter table public.season_results enable row level security;
revoke all on public.season_results from anon, authenticated;
create function game.season_rollover() returns trigger language plpgsql security definer set search_path = public as $$
begin
  new.season_best := greatest(coalesce(new.season_best, 0), game.tier_index(new.season_pts));
  if old.season is not null and new.season is distinct from old.season and old.season_pts > 0 then
    insert into season_results (user_id, season, pts, tier) values (old.id, old.season, old.season_pts, game.tier_index(old.season_pts))
    on conflict do nothing;
  end if;
  return new;
end $$;
create trigger season_rollover before update of season, season_pts on public.profiles for each row execute function game.season_rollover();

create function public.my_season_result() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('season', season, 'pts', pts, 'tier', tier) from season_results where user_id = auth.uid() and not seen order by season desc limit 1
$$;
create function public.season_result_seen(p_season text) returns text language sql volatile security definer set search_path = public as $$
  update season_results set seen = true where user_id = auth.uid() and season = p_season returning 'ok'
$$;

-- backfill best league / season from what's stored
update public.profiles p set league_best = greatest(p.league_tier, coalesce((select max(tier) from league_members m where m.user_id = p.id), 0)),
  season_best = game.tier_index(p.season_pts) where true;

-- ============================================================ daily question for everyone
create table public.daily_questions (day date primary key, question_id bigint not null references public.questions(id) on delete cascade);
create table public.daily_q_answers (
  day     date not null,
  user_id uuid not null references public.profiles(id) on delete cascade,
  answer  text not null,
  right_one boolean not null,
  at      timestamptz not null default now(),
  primary key (day, user_id)
);
alter table public.daily_questions enable row level security;
alter table public.daily_q_answers enable row level security;
revoke all on public.daily_questions, public.daily_q_answers from anon, authenticated;

-- today's question: the one the admin set, otherwise one picked from the date (same for everyone)
create function game.daily_q_id(d date) returns bigint language sql stable security definer set search_path = public as $$
  select coalesce((select question_id from daily_questions where day = d),
    (select id from questions where status = 'live' and topic_id not in ('current') order by md5(id::text || d::text) limit 1))
$$;
create function public.daily_question() returns jsonb language plpgsql stable security definer set search_path = public as $$
declare u uuid := auth.uid(); d date := (now() at time zone 'Asia/Kolkata')::date; q questions; l text := game.draw_lang(auth.uid()); mine daily_q_answers;
        qt text; a text; w text[];
begin
  select * into q from questions where id = game.daily_q_id(d);
  if q.id is null then return null; end if;
  qt := coalesce(q.tr->l->>'q', q.q); a := coalesce(q.tr->l->>'a', q.a);
  w := coalesce((select array_agg(x) from jsonb_array_elements_text(q.tr->l->'w') x), q.w);
  select * into mine from daily_q_answers where day = d and user_id = u;
  return jsonb_build_object('day', d, 'topic', q.topic_id, 'q', qt,
    'options', (select jsonb_agg(o order by md5(o || d::text)) from unnest(array[a] || w) o),
    'answered', mine.user_id is not null, 'mine', mine.answer, 'right', case when mine.user_id is not null then a end,
    'stats', case when mine.user_id is not null then (select jsonb_build_object('n', count(*), 'pct', coalesce(round(100.0 * count(*) filter (where right_one) / nullif(count(*), 0)), 0)) from daily_q_answers where day = d) end);
end $$;
create function public.answer_daily_question(p_answer text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); d date := (now() at time zone 'Asia/Kolkata')::date; q questions; l text := game.draw_lang(auth.uid()); ok boolean;
begin
  select * into q from questions where id = game.daily_q_id(d);
  ok := p_answer = coalesce(q.tr->l->>'a', q.a) or p_answer = q.a;
  insert into daily_q_answers (day, user_id, answer, right_one) values (d, u, p_answer, ok) on conflict do nothing;
  if ok and found then update profiles set xp = xp + 10 where id = u; end if;
  return public.daily_question();
end $$;

-- ============================================================ weekend tournaments: best single score in one topic wins
create table public.tournaments (
  id     bigserial primary key,
  name   text not null,
  topic  text not null references public.topics(id),
  starts timestamptz not null,
  ends   timestamptz not null,
  color  text not null default '#f59e0b',
  awarded boolean not null default false
);
alter table public.tournaments enable row level security;
revoke all on public.tournaments from anon, authenticated;
create function game.tournament_board(t public.tournaments) returns table (user_id uuid, best int, r bigint) language sql stable security definer set search_path = public as $$
  select p.user_id, max(p.score) best, rank() over (order by max(p.score) desc, min(p.finished_at))
  from match_players p join matches m on m.id = p.match_id
  where m.topic_id = t.topic and not m.practice and p.state = 'done' and p.finished_at between t.starts and t.ends
  group by p.user_id
$$;
create function public.tournament() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare t tournaments; u uuid := auth.uid(); b record;
begin
  -- hand out the medals for any finished tournament (once)
  for t in select * from tournaments where ends < now() and not awarded loop
    for b in select * from game.tournament_board(t) where r <= 3 loop
      update profiles set badges = (select array_agg(distinct x order by x) from unnest(badges || (case b.r when 1 then 't_gold' when 2 then 't_silver' else 't_bronze' end)::text) x) where id = b.user_id;
    end loop;
    update tournaments set awarded = true where id = t.id;
  end loop;
  select * into t from tournaments where ends > now() order by starts limit 1;
  if t.id is null then return null; end if;
  return jsonb_build_object('id', t.id, 'name', t.name, 'topic', t.topic, 'starts', t.starts, 'ends', t.ends, 'color', t.color, 'live', t.starts <= now(),
    'top', coalesce((select jsonb_agg(jsonb_build_object('card', game.player_card(x.user_id), 'best', x.best, 'rank', x.r) order by x.r) from (select * from game.tournament_board(t) order by r limit 20) x), '[]'),
    'me', (select jsonb_build_object('best', x.best, 'rank', x.r) from game.tournament_board(t) x where x.user_id = u),
    'players', (select count(*) from game.tournament_board(t)));
end $$;

-- ============================================================ announcements on Home (and as a push if the admin wants)
create table public.announcements (
  id         bigserial primary key,
  title      text not null,
  body       text,
  lang       text check (lang in ('en', 'hi', 'ml')),        -- null = everyone
  starts     timestamptz not null default now(),
  ends       timestamptz not null default now() + interval '7 days',
  created_at timestamptz not null default now()
);
alter table public.announcements enable row level security;
revoke all on public.announcements from anon, authenticated;
create function public.announcements_now() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'title', title, 'body', body) order by created_at desc), '[]')
  from announcements where now() between starts and ends and (lang is null or lang = (select lang from profiles where id = auth.uid()))
$$;

-- ============================================================ admin portal
create function game.admin_only() returns void language plpgsql stable security definer set search_path = public as $$
begin
  if not game.is_admin() then raise exception 'admins only' using errcode = '42501'; end if;
end $$;

create function public.admin_stats() returns jsonb language plpgsql stable security definer set search_path = public as $$
declare today date := (now() at time zone 'Asia/Kolkata')::date;
begin
  perform game.admin_only();
  return jsonb_build_object(
    'users', (select count(*) from profiles), 'new_7d', (select count(*) from profiles where created_at > now() - interval '7 days'),
    'guests', (select count(*) from profiles p join auth.users a on a.id = p.id where a.is_anonymous),
    'active_today', (select count(distinct user_id) from match_players where finished_at at time zone 'Asia/Kolkata' >= today),
    'active_7d', (select count(distinct user_id) from match_players where finished_at > now() - interval '7 days'),
    'matches_today', (select count(*) from matches where created_at at time zone 'Asia/Kolkata' >= today),
    'matches_7d', (select count(*) from matches where created_at > now() - interval '7 days'),
    'games_7d', jsonb_build_object(
      'quiz', (select count(*) from matches where created_at > now() - interval '7 days'),
      'draw', (select count(*) from draw_turns where created_at > now() - interval '7 days'),
      'hum', (select count(*) from hum_turns where created_at > now() - interval '7 days'),
      'chain', (select count(*) from play_rooms where kind = 'chain' and created_at > now() - interval '7 days'),
      'story', (select count(*) from play_rooms where kind = 'story' and created_at > now() - interval '7 days'),
      'mind', (select count(*) from mind_games where created_at > now() - interval '7 days')),
    'questions', (select count(*) from questions where status = 'live'), 'hidden', (select count(*) from questions where status = 'hidden'),
    'pending', (select count(*) from submissions where status = 'pending'),
    'reports', (select count(*) from player_reports where status = 'new'),
    'feedback', (select count(*) from feedback where status = 'new'),
    'crashes_7d', (select count(*) from crash_reports where created_at > now() - interval '7 days'),
    'db_mb', (select round(pg_database_size(current_database()) / 1048576.0)));
end $$;

create function public.admin_topics() returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return (select jsonb_agg(jsonb_build_object('id', t.id, 'name', t.name, 'icon', t.icon, 'color', t.color, 'category', t.category, 'position', t.position,
            'live', (select count(*) from questions q where q.topic_id = t.id and q.status = 'live'),
            'hidden', (select count(*) from questions q where q.topic_id = t.id and q.status = 'hidden')) order by t.position, t.name) from topics t);
end $$;
create function public.admin_save_topic(p jsonb) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  perform game.admin_only();
  insert into topics (id, name, icon, color, category, position) values (p->>'id', p->>'name', coalesce(p->>'icon', 'star'), coalesce(p->>'color', '#1d9bf0'), coalesce(p->>'category', 'world'), coalesce((p->>'position')::int, 100))
  on conflict (id) do update set name = excluded.name, icon = excluded.icon, color = excluded.color, category = excluded.category, position = excluded.position;
  return 'ok';
end $$;

create function public.admin_questions(p_topic text, p_search text, p_status text, p_offset int) returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return jsonb_build_object('total', (select count(*) from questions where (p_topic is null or topic_id = p_topic) and (p_status is null or status = p_status)
                                        and (p_search is null or q ilike '%' || p_search || '%' or a ilike '%' || p_search || '%')),
    'rows', coalesce((select jsonb_agg(to_jsonb(x) - 'norm' order by x.id desc) from (
      select id, topic_id, q, a, w, difficulty, status, reports, seen_n, right_n, fact, tr, source, added_at from questions
      where (p_topic is null or topic_id = p_topic) and (p_status is null or status = p_status)
        and (p_search is null or q ilike '%' || p_search || '%' or a ilike '%' || p_search || '%')
      order by id desc limit 50 offset coalesce(p_offset, 0)) x), '[]'));
end $$;

create function public.admin_save_question(p jsonb) returns bigint language plpgsql volatile security definer set search_path = public as $$
declare qid bigint := nullif(p->>'id', '')::bigint; ws text[] := array(select jsonb_array_elements_text(p->'w'));
        nm text := regexp_replace(lower(p->>'q'), '[\s!-/:-@\[-`{-~]+', '', 'g');
begin
  perform game.admin_only();
  if coalesce(array_length(ws, 1), 0) <> 3 then raise exception 'give exactly 3 wrong answers' using errcode = '22023'; end if;
  if qid is null then
    insert into questions (topic_id, q, a, w, difficulty, status, fact, tr, source, license, norm)
    values (p->>'topic_id', p->>'q', p->>'a', ws, coalesce((p->>'difficulty')::int, 2), coalesce(p->>'status', 'live'), nullif(p->>'fact', ''),
            case when jsonb_typeof(p->'tr') = 'object' then p->'tr' end, 'admin', 'original', nm)
    returning id into qid;
  else
    update questions set topic_id = p->>'topic_id', q = p->>'q', a = p->>'a', w = ws, difficulty = coalesce((p->>'difficulty')::int, difficulty),
      status = coalesce(p->>'status', status), fact = nullif(p->>'fact', ''), tr = case when jsonb_typeof(p->'tr') = 'object' then p->'tr' else tr end,
      norm = nm, reports = case when coalesce(p->>'status', status) = 'live' then 0 else reports end
    where id = qid;
  end if;
  return qid;
end $$;

-- many at once: [{"q":..,"a":..,"w":[..3..],"difficulty":2}, ...]; duplicates are skipped
create function public.admin_import_questions(p_topic text, p_rows jsonb) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare r jsonb; added int := 0; skipped int := 0;
begin
  perform game.admin_only();
  for r in select * from jsonb_array_elements(p_rows) loop
    begin
      insert into questions (topic_id, q, a, w, difficulty, source, license, norm)
      values (p_topic, r->>'q', r->>'a', array(select jsonb_array_elements_text(r->'w')), coalesce((r->>'difficulty')::int, 2), 'admin', 'original',
              regexp_replace(lower(r->>'q'), '[\s!-/:-@\[-`{-~]+', '', 'g'));
      added := added + 1;
    exception when unique_violation or check_violation or not_null_violation then skipped := skipped + 1;
    end;
  end loop;
  return jsonb_build_object('added', added, 'skipped', skipped);
end $$;

-- events, tournaments, daily questions, announcements: list / save / delete
create function public.admin_schedule() returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return jsonb_build_object(
    'events', coalesce((select jsonb_agg(to_jsonb(e) order by e.starts desc) from events e), '[]'),
    'tournaments', coalesce((select jsonb_agg(to_jsonb(t) order by t.starts desc) from tournaments t), '[]'),
    'daily', coalesce((select jsonb_agg(jsonb_build_object('day', d.day, 'question_id', d.question_id, 'q', q.q, 'a', q.a) order by d.day desc)
                       from daily_questions d join questions q on q.id = d.question_id where d.day > current_date - 30), '[]'),
    'announcements', coalesce((select jsonb_agg(to_jsonb(a) order by a.created_at desc) from (select * from announcements order by created_at desc limit 30) a), '[]'));
end $$;

create function public.admin_save(p_kind text, p jsonb) returns text language plpgsql volatile security definer set search_path = public as $$
declare who uuid;
begin
  perform game.admin_only();
  if p_kind = 'event' then
    insert into events (id, name, starts, ends, topic, badge, frame, goal, color, icon)
    values (p->>'id', p->>'name', (p->>'starts')::timestamptz, (p->>'ends')::timestamptz, nullif(p->>'topic', ''), p->>'badge', nullif(p->>'frame', ''),
            coalesce((p->>'goal')::int, 5), coalesce(p->>'color', '#1d9bf0'), coalesce(p->>'icon', 'star'))
    on conflict (id) do update set name = excluded.name, starts = excluded.starts, ends = excluded.ends, topic = excluded.topic, badge = excluded.badge,
      frame = excluded.frame, goal = excluded.goal, color = excluded.color, icon = excluded.icon;
  elsif p_kind = 'tournament' then
    if nullif(p->>'id', '') is null then insert into tournaments (name, topic, starts, ends, color) values (p->>'name', p->>'topic', (p->>'starts')::timestamptz, (p->>'ends')::timestamptz, coalesce(p->>'color', '#f59e0b'));
    else update tournaments set name = p->>'name', topic = p->>'topic', starts = (p->>'starts')::timestamptz, ends = (p->>'ends')::timestamptz, color = coalesce(p->>'color', color) where id = (p->>'id')::bigint; end if;
  elsif p_kind = 'daily' then
    insert into daily_questions (day, question_id) values ((p->>'day')::date, (p->>'question_id')::bigint) on conflict (day) do update set question_id = excluded.question_id;
  elsif p_kind = 'announcement' then
    insert into announcements (title, body, lang, starts, ends) values (p->>'title', nullif(p->>'body', ''), nullif(p->>'lang', ''),
      coalesce((p->>'starts')::timestamptz, now()), coalesce((p->>'ends')::timestamptz, now() + interval '7 days'));
    if (p->>'push')::boolean then
      for who in select id from profiles where not banned and (nullif(p->>'lang', '') is null or lang = p->>'lang') loop
        perform game.notify(who, 'announce', jsonb_build_object('key', 'an:' || md5(p->>'title'), 'title', p->>'title', 'body', coalesce(p->>'body', '')));
      end loop;
    end if;
  elsif p_kind = 'draw_word' then
    insert into draw_words (level, en, hi, ml, parts, pack) values ((p->>'level')::int, p->>'en', p->>'hi', p->>'ml', p->'parts', coalesce(p->>'pack', 'everyday'))
    on conflict (en) do update set level = excluded.level, hi = excluded.hi, ml = excluded.ml, parts = excluded.parts, pack = excluded.pack;
  elsif p_kind = 'hum_song' then
    insert into hum_songs (title, film, lang, level) values (p->>'title', p->>'film', p->>'lang', coalesce((p->>'level')::int, 1))
    on conflict (title) do update set film = excluded.film, lang = excluded.lang, level = excluded.level;
  elsif p_kind = 'mind_prompt' then
    insert into mind_prompts (id, en, hi, ml) values (coalesce((p->>'id')::int, (select coalesce(max(id), 0) + 1 from mind_prompts)), p->>'en', p->>'hi', p->>'ml')
    on conflict (id) do update set en = excluded.en, hi = excluded.hi, ml = excluded.ml;
  elsif p_kind = 'couple_prompt' then
    insert into couple_prompts (id, q, o) values (coalesce((p->>'id')::int, (select coalesce(max(id), 0) + 1 from couple_prompts)), p->>'q', array(select jsonb_array_elements_text(p->'o')))
    on conflict (id) do update set q = excluded.q, o = excluded.o;
  elsif p_kind = 'config' then
    update app_config set value = p->'value', updated_at = now() where key = p->>'key';
  else raise exception 'unknown kind' using errcode = '22023';
  end if;
  return 'ok';
end $$;

create function public.admin_delete(p_kind text, p_id text) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  perform game.admin_only();
  case p_kind
    when 'event' then delete from events where id = p_id;
    when 'tournament' then delete from tournaments where id = p_id::bigint;
    when 'daily' then delete from daily_questions where day = p_id::date;
    when 'announcement' then delete from announcements where id = p_id::bigint;
    when 'hum_song' then delete from hum_songs where id = p_id::int and not exists (select 1 from hum_turns where song_id = p_id::int);
    when 'mind_prompt' then delete from mind_prompts where id = p_id::int;
    when 'couple_prompt' then delete from couple_prompts where id = p_id::int and not exists (select 1 from couple_days d where p_id::int = any(d.prompts));
    when 'draw_word' then delete from draw_words where id = p_id::int and not exists (select 1 from draw_turns where word_id = p_id::int);
    else raise exception 'unknown kind' using errcode = '22023';
  end case;
  return 'ok';
end $$;

create function public.admin_content() returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return jsonb_build_object(
    'draw_words', coalesce((select jsonb_agg(jsonb_build_object('id', id, 'level', level, 'en', en, 'hi', hi, 'ml', ml, 'pack', pack) order by pack, level, en) from draw_words), '[]'),
    'hum_songs', coalesce((select jsonb_agg(to_jsonb(s) order by s.lang, s.level, s.title) from hum_songs s), '[]'),
    'mind_prompts', coalesce((select jsonb_agg(to_jsonb(m) order by m.id) from mind_prompts m), '[]'),
    'couple_prompts', coalesce((select jsonb_agg(to_jsonb(c) order by c.id) from couple_prompts c), '[]'),
    'config', (select jsonb_object_agg(key, jsonb_build_object('value', value, 'note', note)) from app_config));
end $$;

create function public.admin_users(p_search text) returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return coalesce((select jsonb_agg(jsonb_build_object('id', p.id, 'username', p.username, 'name', p.name, 'email', a.email, 'guest', a.is_anonymous,
      'xp', p.xp, 'played', p.played, 'banned', p.banned, 'admin', p.is_admin, 'created', p.created_at, 'last', a.last_sign_in_at,
      'reports', (select count(distinct reporter) from player_reports r where r.reported = p.id)) order by p.created_at desc)
    from (select * from profiles where p_search is null or username ilike '%' || p_search || '%' or name ilike '%' || p_search || '%' order by created_at desc limit 100) p
    join auth.users a on a.id = p.id), '[]');
end $$;

create function public.admin_user_action(p_user uuid, p_action text, p_value text) returns text language plpgsql volatile security definer set search_path = public, auth as $$
begin
  perform game.admin_only();
  if p_user = auth.uid() then raise exception 'not on yourself' using errcode = '22023'; end if;
  case p_action
    when 'rename' then update profiles set name = left(btrim(p_value), 24) where id = p_user;
    when 'ban' then update profiles set banned = true where id = p_user;
    when 'unban' then update profiles set banned = false where id = p_user;
    when 'delete' then delete from auth.users where id = p_user;
    else raise exception 'unknown action' using errcode = '22023';
  end case;
  return 'ok';
end $$;

create function public.admin_feedback_shot(p_id bigint) returns text language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return (select shot from feedback where id = p_id);
end $$;


-- feedback with a "has a screenshot" flag, and questions players flagged as wrong
create function public.admin_feedback() returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return coalesce((select jsonb_agg(jsonb_build_object('id', f.id, 'kind', f.kind, 'body', f.body, 'version', f.app_version, 'device', f.device, 'status', f.status,
            'at', f.created_at, 'by', game.player_card(f.user_id), 'shot', f.shot is not null) order by f.created_at desc)
          from (select * from feedback order by (status = 'new') desc, created_at desc limit 100) f), '[]');
end $$;
create function public.admin_reported_questions() returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  perform game.admin_only();
  return coalesce((select jsonb_agg(to_jsonb(x) - 'norm' order by x.reports desc, x.id desc) from (
    select id, topic_id, q, a, w, difficulty, status, reports, seen_n, right_n, fact from questions where reports > 0 order by reports desc limit 100) x), '[]');
end $$;

-- the first tournament: this weekend, Bollywood
insert into public.tournaments (name, topic, starts, ends, color)
select 'Bollywood Weekend Cup', 'bollywood', '2026-12-18 18:00+05:30', '2026-12-20 23:59+05:30', '#f59e0b' where exists (select 1 from public.topics where id = 'bollywood');

revoke execute on function public.admin_feedback(), public.admin_reported_questions(), public.my_frames(), public.recent_friends(), public.buy_freeze(), public.my_season_result(), public.season_result_seen(text), public.daily_question(), public.answer_daily_question(text),
  public.tournament(), public.announcements_now(), public.admin_stats(), public.admin_topics(), public.admin_save_topic(jsonb), public.admin_questions(text, text, text, int),
  public.admin_save_question(jsonb), public.admin_import_questions(text, jsonb), public.admin_schedule(), public.admin_save(text, jsonb), public.admin_delete(text, text),
  public.admin_content(), public.admin_users(text), public.admin_user_action(uuid, text, text), public.admin_feedback_shot(bigint) from public, anon;
grant execute on function public.admin_feedback(), public.admin_reported_questions(), public.my_frames(), public.recent_friends(), public.buy_freeze(), public.my_season_result(), public.season_result_seen(text), public.daily_question(), public.answer_daily_question(text),
  public.tournament(), public.announcements_now(), public.admin_stats(), public.admin_topics(), public.admin_save_topic(jsonb), public.admin_questions(text, text, text, int),
  public.admin_save_question(jsonb), public.admin_import_questions(text, jsonb), public.admin_schedule(), public.admin_save(text, jsonb), public.admin_delete(text, text),
  public.admin_content(), public.admin_users(text), public.admin_user_action(uuid, text, text), public.admin_feedback_shot(bigint) to authenticated;
commit;
