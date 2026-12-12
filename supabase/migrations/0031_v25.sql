-- 2.5: one daily goal and streak, a weekly wrap-up, questions that learn which ones are broken, a word filter,
-- friend suggestions, feedback with a screenshot, and seasonal events.
begin;

-- ============================================================ how much someone played on a day (India time), across every game
create function game.acts_on(u uuid, d date) returns int language sql stable security definer set search_path = public as $$
  select (
    (select count(*) from match_players where user_id = u and state = 'done' and (finished_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from draw_turns where drawer = u and (created_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from draw_turns where guesser = u and result is not null and (done_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from hum_turns where from_id = u and (created_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from hum_turns where to_id = u and guessed_at is not null and (guessed_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(distinct room_id) from play_moves where user_id = u and body is not null and (at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from mind_games where u in (user_a, user_b) and ((created_at at time zone 'Asia/Kolkata')::date = d or (done_at at time zone 'Asia/Kolkata')::date = d))
  )::int
$$;

-- ============================================================ daily goal: play any 2 games a day, one streak for everything
alter table public.profiles add column goal_day date, add column goal_streak int not null default 0, add column goal_best int not null default 0;
create function public.my_day() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); today date := (now() at time zone 'Asia/Kolkata')::date; n int := game.acts_on(u, today); p profiles;
begin
  select * into p from profiles where id = u;
  if n >= 2 and (p.goal_day is null or p.goal_day < today) then
    p.goal_streak := case when p.goal_day = today - 1 then p.goal_streak + 1 else 1 end;
    p.goal_day := today; p.goal_best := greatest(p.goal_best, p.goal_streak);
    update profiles set goal_day = p.goal_day, goal_streak = p.goal_streak, goal_best = p.goal_best where id = u;
  end if;
  return jsonb_build_object('done', n, 'goal', 2, 'met', p.goal_day = today,
    'streak', case when p.goal_day >= today - 1 then p.goal_streak else 0 end, 'best', p.goal_best);
end $$;

-- ============================================================ your week, as one card
create function public.my_wrapped() returns jsonb language sql stable security definer set search_path = public as $$
  with u as (select auth.uid() id), since as (select now() - interval '7 days' t),
  m as (select p.score, p.result, x.topic_id from match_players p join matches x on x.id = p.match_id, u, since
        where p.user_id = u.id and p.state = 'done' and p.finished_at > since.t and not x.practice),
  fr as (select case when f.user_a = u.id then f.user_b else f.user_a end id from friendships f, u where f.status = 'accepted' and u.id in (f.user_a, f.user_b)),
  board as (select user_id, points, rank() over (order by points desc) r from weekly where week = game.week_of() and (user_id in (select id from fr) or user_id = (select id from u)))
  select jsonb_build_object(
    'matches', (select count(*) from m), 'wins', (select count(*) from m where result = 'w'), 'best', (select coalesce(max(score), 0) from m),
    'topic', (select topic_id from m where topic_id not in ('mixed', 'daily') group by topic_id order by count(*) desc limit 1),
    'drawings', (select count(*) from draw_turns, u, since where drawer = u.id and created_at > since.t),
    'guessed', (select count(*) from draw_turns, u, since where guesser = u.id and result = 'solved' and done_at > since.t),
    'hums', (select count(*) from hum_turns, u, since where from_id = u.id and created_at > since.t),
    'named', (select count(*) from hum_turns, u, since where to_id = u.id and state = 'right' and guessed_at > since.t),
    'words', (select count(*) from play_moves pm join play_rooms r on r.id = pm.room_id, u, since where pm.user_id = u.id and r.kind = 'chain' and pm.ok and pm.body is not null and pm.at > since.t),
    'stories', (select count(*) from play_rooms, u, since where kind = 'story' and state = 'over' and u.id in (host, guest) and updated_at > since.t),
    'mind', (select coalesce(sum(matched), 0) from mind_games, u, since where u.id in (user_a, user_b) and state = 'done' and done_at > since.t),
    'days', (select count(*) from generate_series(0, 6) g, u where game.acts_on(u.id, ((now() at time zone 'Asia/Kolkata')::date - g)) > 0),
    'rank', (select r from board where user_id = (select id from u)), 'of', (select count(*) from board))
$$;

-- ============================================================ questions learn: how often each is answered right; ones nobody gets right are probably wrong
alter table public.questions add column seen_n int not null default 0, add column right_n int not null default 0;
create function game.count_answer() returns trigger language plpgsql security definer set search_path = public as $$
declare qid bigint;
begin
  if new.choice is null or (tg_op = 'UPDATE' and old.choice is not null) then return new; end if;
  select qids[new.round + 1] into qid from matches where id = new.match_id;
  if qid is null then return new; end if;
  update questions set seen_n = seen_n + 1, right_n = right_n + (new.choice = 0)::int,
    -- 40+ answers and almost nobody right: the "right" answer is likely wrong, so take it out until someone checks
    status = case when seen_n + 1 >= 40 and (right_n + (new.choice = 0)::int) * 100 < (seen_n + 1) * 3 then 'hidden' else status end
  where id = qid;
  return new;
end $$;
create trigger count_answer after insert or update of choice on public.answers for each row execute function game.count_answer();

create function public.admin_hard_questions() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'topic', topic_id, 'q', q, 'a', a, 'seen', seen_n, 'right', right_n, 'status', status) order by right_n::float / seen_n), '[]')
  from (select * from questions where seen_n >= 10 and (select is_admin from profiles where id = auth.uid()) order by right_n::float / seen_n limit 30) x
$$;

-- ============================================================ a word filter for text other people read (stories, word chain, notes, mind match)
-- (the names filter from 0012 already has a list; this adds more and reuses it)
insert into public.bad_words (word, lang) values
  ('fuck', 'en'), ('fucker', 'en'), ('fucking', 'en'), ('motherfucker', 'en'), ('bitch', 'en'), ('bastard', 'en'), ('asshole', 'en'), ('cunt', 'en'), ('slut', 'en'), ('whore', 'en'), ('pussy', 'en'), ('chutiya', 'en'), ('chutiye', 'en'), ('madarchod', 'en'), ('behenchod', 'en'), ('bhenchod', 'en'), ('bhosdi', 'en'), ('bhosdike', 'en'), ('gandu', 'en'), ('चूतिया', 'hi'), ('मादरचोद', 'hi'), ('बहनचोद', 'hi'), ('भोसड़ी', 'hi'), ('भोसडी', 'hi'), ('गांडू', 'hi'), ('रंडी', 'hi'), ('लंड', 'hi'), ('लौड़ा', 'hi'), ('myre', 'en'), ('thayoli', 'en'), ('മൈര്', 'ml'), ('മൈരേ', 'ml'), ('പൂറ്', 'ml'), ('തായോളി', 'ml'), ('കുണ്ണ', 'ml'), ('പൂറി', 'ml')
on conflict (word) do nothing;
create function game.is_clean(s text) returns boolean language sql stable security definer set search_path = public as $$
  select not game.is_rude(s)
$$;
create function game.check_clean() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if not game.is_clean(new.body) then raise exception 'let''s keep it friendly' using errcode = '22023'; end if;
  return new;
end $$;
create function game.check_clean_mind() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if not game.is_clean(array_to_string(coalesce(new.ans_a, '{}') || coalesce(new.ans_b, '{}'), ' ')) then raise exception 'let''s keep it friendly' using errcode = '22023'; end if;
  return new;
end $$;
create trigger check_clean before insert on public.play_moves for each row execute function game.check_clean();
create trigger check_clean before insert on public.notes for each row execute function game.check_clean();
create trigger check_clean before update of ans_a, ans_b on public.mind_games for each row execute function game.check_clean_mind();

-- ============================================================ people you may know: friends of friends, and people you played recently
create function public.friend_suggestions() returns jsonb language sql stable security definer set search_path = public as $$
  with me as (select auth.uid() id),
  fr as (select case when f.user_a = me.id then f.user_b else f.user_a end id from friendships f, me where me.id in (f.user_a, f.user_b)),
  fof as (select case when f.user_a = fr.id then f.user_b else f.user_a end id, count(*) n from friendships f join fr on fr.id in (f.user_a, f.user_b)
          where f.status = 'accepted' group by 1),
  rec as (select distinct p2.user_id id from match_players p1 join match_players p2 on p2.match_id = p1.match_id and p2.user_id <> p1.user_id, me
          where p1.user_id = me.id and p1.finished_at > now() - interval '30 days'),
  pool as (select id, max(n) mutual, bool_or(recent) recent from (select id, n, false recent from fof union all select id, 0, true from rec) x group by id)
  select coalesce(jsonb_agg(jsonb_build_object('card', game.player_card(pool.id), 'mutual', pool.mutual, 'recent', pool.recent) order by pool.recent desc, pool.mutual desc), '[]')
  from (select pool.* from pool, me where pool.id <> me.id and pool.id not in (select id from fr) and not game.blocked(me.id, pool.id)
        and exists (select 1 from profiles p where p.id = pool.id and p.username is not null) order by recent desc, mutual desc limit 8) pool
$$;

-- ============================================================ feedback can carry a screenshot (shake the phone to send one)
alter table public.feedback add column shot text check (shot is null or char_length(shot) <= 700000);
create function public.send_feedback_shot(p_kind text, p_body text, p_version text, p_device text, p_shot text) returns text
language plpgsql volatile security definer set search_path = public as $$
declare r text;
begin
  r := public.send_feedback(p_kind, p_body, p_version, p_device);
  if p_shot is not null then update feedback set shot = p_shot where id = (select max(id) from feedback where user_id = auth.uid()); end if;
  return r;
end $$;

-- ============================================================ seasonal events: a themed question pack, a goal, a badge and a frame
create table public.events (
  id      text primary key,
  name    text not null,
  starts  timestamptz not null,
  ends    timestamptz not null,
  topic   text,
  badge   text not null,
  frame   text,
  goal    int not null default 5,
  color   text not null default '#1d9bf0',
  icon    text not null default 'star'
);
alter table public.events enable row level security;
revoke all on public.events from anon, authenticated;
create function public.current_event() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare e events; n int; u uuid := auth.uid();
begin
  select * into e from events where now() between starts and ends order by starts desc limit 1;
  if e.id is null then return null; end if;
  select count(*) into n from match_players p join matches m on m.id = p.match_id
    where p.user_id = u and p.state = 'done' and p.finished_at between e.starts and e.ends and not m.practice;
  if n >= e.goal and u is not null then
    update profiles set badges = (select array_agg(distinct x order by x) from unnest(badges || e.badge) x) where id = u and not (e.badge = any(badges));
  end if;
  return jsonb_build_object('id', e.id, 'name', e.name, 'ends', e.ends, 'topic', e.topic, 'badge', e.badge, 'frame', e.frame, 'goal', e.goal,
    'done', least(n, e.goal), 'color', e.color, 'icon', e.icon);
end $$;

revoke execute on function public.my_day(), public.my_wrapped(), public.admin_hard_questions(), public.friend_suggestions(),
  public.send_feedback_shot(text, text, text, text, text), public.current_event() from public, anon;
grant execute on function public.my_day(), public.my_wrapped(), public.admin_hard_questions(), public.friend_suggestions(),
  public.send_feedback_shot(text, text, text, text, text), public.current_event() to authenticated;
commit;
