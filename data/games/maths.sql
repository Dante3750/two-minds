create or replace function public.mind_answer(p_game uuid, p_answers text[]) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g mind_games; a text[]; other uuid; h int[] := '{}';
begin
  select * into g from mind_games where id = p_game and u in (user_a, user_b) for update;
  if g.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  if g.state <> 'open' or (case when g.user_a = u then g.ans_a else g.ans_b end) is not null then raise exception 'you already answered' using errcode = 'P0001'; end if;
  select array_agg(left(btrim(x), 40) order by i) into a from unnest(p_answers) with ordinality t(x, i);
  if coalesce(array_length(a, 1), 0) <> 5 or exists (select 1 from unnest(a) x where char_length(x) < 1) then raise exception 'answer all five' using errcode = '22023'; end if;
  if g.user_a = u then g.ans_a := a; else g.ans_b := a; end if;
  other := case when g.user_a = u then g.user_b else g.user_a end;
  if g.ans_a is not null and g.ans_b is not null then
    select coalesce(array_agg(i - 1), '{}') into h from generate_series(1, 5) i where game.mind_same(g.ans_a[i], g.ans_b[i]);
    update mind_games set ans_a = g.ans_a, ans_b = g.ans_b, hits = h, matched = coalesce(array_length(h, 1), 0), state = 'done', done_at = now() where id = g.id returning * into g;
    update profiles set xp = xp + 5 * g.matched where id in (g.user_a, g.user_b);
    perform game.notify(other, 'mind_done', jsonb_build_object('key', 'md:' || g.id, 'name', (select name from profiles where id = u), 'matched', g.matched));
  else
    update mind_games set ans_a = g.ans_a, ans_b = g.ans_b where id = g.id returning * into g;
    perform game.notify(other, 'mind', jsonb_build_object('key', 'm:' || g.id, 'name', (select name from profiles where id = u)));
  end if;
  return game.mind_view(g, u);
end $$;

-- ============================================================ Speed Maths duel
-- 60 seconds of quick sums. You play your run, then your friend plays the same sums; most right wins. Solo runs keep a best score.
-- The sums come from a seed, so both players get exactly the same ones; the server scores the answers and checks the time.
create table public.math_duels (
  id         uuid primary key default gen_random_uuid(),
  user_a     uuid not null references public.profiles(id) on delete cascade,     -- who started it
  user_b     uuid references public.profiles(id) on delete cascade,              -- null: a solo run
  seed       int not null,
  a_score    int, b_score int,
  a_started  timestamptz, b_started timestamptz,
  state      text not null default 'a_turn' check (state in ('a_turn', 'b_turn', 'done')),
  hidden_for uuid[] not null default '{}',
  created_at timestamptz not null default now(),
  done_at    timestamptz
);
create index on public.math_duels (user_a, created_at desc);
create index on public.math_duels (user_b, created_at desc);
alter table public.math_duels enable row level security;
revoke all on public.math_duels from anon, authenticated;
alter table public.profiles add column if not exists math_best int not null default 0;

-- 60 sums that get harder: small + and −, then times tables, then bigger numbers and exact division
create function game.math_problems(seed int) returns jsonb language plpgsql immutable as $$
declare out jsonb := '[]'; i int; h bigint; x int; y int; op int; q text; a int;
begin
  for i in 1..60 loop
    h := ('x' || substr(md5(seed::text || ':' || i), 1, 12))::bit(48)::bigint;
    op := (h % 4)::int; x := ((h / 4) % 1000)::int; y := ((h / 4000) % 1000)::int;
    if i <= 12 then
      x := x % 10 + 1; y := y % 10 + 1;
      if op % 2 = 0 then q := x || ' + ' || y; a := x + y; else q := greatest(x, y) + 1 || ' − ' || least(x, y); a := greatest(x, y) + 1 - least(x, y); end if;
    elsif i <= 28 then
      if op = 0 then x := x % 40 + 10; y := y % 40 + 5; q := x || ' + ' || y; a := x + y;
      elsif op = 1 then x := x % 50 + 30; y := y % 29 + 1; q := x || ' − ' || y; a := x - y;
      else x := x % 9 + 2; y := y % 9 + 2; q := x || ' × ' || y; a := x * y; end if;
    else
      if op = 0 then x := x % 400 + 50; y := y % 300 + 20; q := x || ' + ' || y; a := x + y;
      elsif op = 1 then x := x % 400 + 200; y := y % 190 + 10; q := x || ' − ' || y; a := x - y;
      elsif op = 2 then x := x % 18 + 3; y := y % 11 + 2; q := x || ' × ' || y; a := x * y;
      else y := y % 11 + 2; a := x % 15 + 2; q := (a * y) || ' ÷ ' || y; end if;
    end if;
    out := out || jsonb_build_object('q', q, 'a', a);
  end loop;
  return out;
end $$;

create function game.math_view(d public.math_duels, u uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', d.id, 'state', d.state, 'solo', d.user_b is null,
    'friend', case when d.user_b is not null then game.player_card(case when d.user_a = u then d.user_b else d.user_a end) end,
    'my_turn', (d.state = 'a_turn' and d.user_a = u and d.a_score is null) or (d.state = 'b_turn' and d.user_b = u),
    'mine', case when d.user_a = u then d.a_score else d.b_score end,
    'theirs', case when d.state = 'done' or (d.user_a = u) then (case when d.user_a = u then d.b_score else d.a_score end) end,
    'at', d.created_at)
$$;

-- start a run: solo (no friend) or a duel with a friend; returns the sums to play now
create function public.math_start(p_friend uuid default null) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); d math_duels;
begin
  if game.is_off('maths') then raise exception 'Speed Maths is resting for a bit' using errcode = 'P0001'; end if;
  if p_friend is not null and (not game.are_friends(u, p_friend) or game.blocked(u, p_friend)) then raise exception 'you can only duel friends' using errcode = 'P0001'; end if;
  insert into math_duels (user_a, user_b, seed, a_started) values (u, p_friend, (random() * 2000000000)::int, now()) returning * into d;
  return jsonb_build_object('id', d.id, 'problems', game.math_problems(d.seed), 'secs', 60);
end $$;

-- the friend's turn: same sums
create function public.math_play(p_id uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); d math_duels;
begin
  select * into d from math_duels where id = p_id and user_b = u for update;
  if d.id is null or d.state <> 'b_turn' then raise exception 'this duel is not waiting for you' using errcode = 'P0001'; end if;
  if d.b_started is not null and d.b_started < now() - interval '90 seconds' then raise exception 'you already played this one' using errcode = 'P0001'; end if;
  update math_duels set b_started = coalesce(b_started, now()) where id = d.id;
  return jsonb_build_object('id', d.id, 'problems', game.math_problems(d.seed), 'secs', 60, 'friend', game.player_card(d.user_a), 'to_beat', d.a_score);
end $$;

-- hand in: the answers in order (null = skipped). Scored here; late runs (over 60s plus a little lag) don't count.
create function public.math_finish(p_id uuid, p_answers int[]) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); d math_duels; pr jsonb; sc int; started timestamptz; mine boolean;
begin
  select * into d from math_duels where id = p_id and u in (user_a, user_b) for update;
  if d.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  mine := d.user_a = u;
  started := case when mine then d.a_started else d.b_started end;
  if (mine and d.a_score is not null) or (not mine and (d.state <> 'b_turn' or d.b_score is not null)) then raise exception 'already handed in' using errcode = 'P0001'; end if;
  if started is null or now() > started + interval '75 seconds' then raise exception 'time''s up: that run took too long to arrive' using errcode = 'P0001'; end if;
  pr := game.math_problems(d.seed);
  select count(*) into sc from unnest(p_answers[1:60]) with ordinality t(x, i) where x is not null and x = (pr->(i::int - 1)->>'a')::int;
  if mine then
    update math_duels set a_score = sc, state = case when user_b is null then 'done' else 'b_turn' end, done_at = case when user_b is null then now() end where id = d.id returning * into d;
    if d.user_b is not null then perform game.notify(d.user_b, 'math', jsonb_build_object('key', 'mt:' || d.id, 'name', (select name from profiles where id = u), 'score', sc)); end if;
  else
    update math_duels set b_score = sc, state = 'done', done_at = now() where id = d.id returning * into d;
    perform game.notify(d.user_a, 'math_done', jsonb_build_object('key', 'md2:' || d.id, 'name', (select name from profiles where id = u), 'score', sc, 'my', d.a_score));
  end if;
  update profiles set xp = xp + sc, math_best = greatest(math_best, sc) where id = u;
  return game.math_view(d, u) || jsonb_build_object('best', (select math_best from profiles where id = u));
end $$;

create function public.math_list() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('best', (select math_best from profiles where id = auth.uid()),
    'games', coalesce((select jsonb_agg(game.math_view(d, auth.uid()) order by (d.state = 'b_turn' and d.user_b = auth.uid()) desc, d.created_at desc)
      from (select * from math_duels where auth.uid() in (user_a, user_b) and user_b is not null and not (auth.uid() = any(hidden_for))
              and (state <> 'done' or done_at > now() - interval '14 days') and not (state = 'a_turn')
            order by created_at desc limit 20) d where not game.blocked(d.user_a, d.user_b)), '[]'),
    'board', coalesce((select jsonb_agg(jsonb_build_object('card', game.player_card(p.id), 'best', p.math_best) order by p.math_best desc)
      from profiles p where p.math_best > 0 and (p.id = auth.uid() or game.are_friends(p.id, auth.uid()))), '[]'))
$$;

-- say no to a duel (or clear a finished one from my list)
create function public.math_remove(p_id uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  update math_duels set hidden_for = array_append(hidden_for, u), state = case when state = 'b_turn' and user_b = u then 'done' else state end,
    done_at = coalesce(done_at, now()) where id = p_id and u in (user_a, user_b) and not (u = any(hidden_for));
  return 'ok';
end $$;

-- the daily goal counts maths runs too
create or replace function game.acts_on(u uuid, d date) returns int language sql stable security definer set search_path = public as $$
  select (
    (select count(*) from match_players where user_id = u and state = 'done' and (finished_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from draw_turns where drawer = u and (created_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from draw_turns where guesser = u and result is not null and (done_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from hum_turns where from_id = u and (created_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from hum_turns where to_id = u and guessed_at is not null and (guessed_at at time zone 'Asia/Kolkata')::date = d)
  + (select count(distinct room_id) from play_moves where user_id = u and body is not null and (at at time zone 'Asia/Kolkata')::date = d)
  + (select count(*) from mind_games where u in (user_a, user_b) and ((created_at at time zone 'Asia/Kolkata')::date = d or (done_at at time zone 'Asia/Kolkata')::date = d))
  + (select count(*) from math_duels where (user_a = u and a_score is not null and (a_started at time zone 'Asia/Kolkata')::date = d)
                                        or (user_b = u and b_score is not null and (b_started at time zone 'Asia/Kolkata')::date = d))
  )::int
$$;

revoke execute on function public.hum_offer(text), public.math_start(uuid), public.math_play(uuid), public.math_finish(uuid, int[]), public.math_list(), public.math_remove(uuid) from public, anon;
grant execute on function public.hum_offer(text), public.math_start(uuid), public.math_play(uuid), public.math_finish(uuid, int[]), public.math_list(), public.math_remove(uuid) to authenticated;
commit;
