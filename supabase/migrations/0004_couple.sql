-- Couple features: two friends pick each other as partners, then get
--   * "Us today": 3 daily questions; each answers about themselves and guesses the other's answer,
--   * a shared streak for days you both played,
--   * love notes to each other (also offered after a match between you).
-- Everything goes through security-definer functions; the tables are not readable directly.

alter table public.profiles add column if not exists partner_pick uuid references public.profiles(id) on delete set null;

create table public.couple_prompts (
  id  int primary key,
  q   text not null,
  o   text[] not null check (array_length(o, 1) = 4)
);

create table public.couple_days (
  user_a  uuid not null references public.profiles(id) on delete cascade,
  user_b  uuid not null references public.profiles(id) on delete cascade,
  day     date not null,
  prompts int[] not null,
  primary key (user_a, user_b, day),
  check (user_a < user_b)
);

create table public.couple_answers (
  user_a  uuid not null,
  user_b  uuid not null,
  day     date not null,
  user_id uuid not null references public.profiles(id) on delete cascade,
  self    smallint[] not null,
  guess   smallint[] not null,
  at      timestamptz not null default now(),
  primary key (user_a, user_b, day, user_id),
  foreign key (user_a, user_b, day) references public.couple_days on delete cascade
);

create table public.couple_stats (
  user_a      uuid not null references public.profiles(id) on delete cascade,
  user_b      uuid not null references public.profiles(id) on delete cascade,
  streak_cur  int not null default 0,
  streak_best int not null default 0,
  last_day    date,
  days        int not null default 0,
  matched     int not null default 0,     -- guesses that were right, all time
  asked       int not null default 0,     -- guesses made, all time
  primary key (user_a, user_b),
  check (user_a < user_b)
);

create table public.notes (
  id         bigserial primary key,
  from_id    uuid not null references public.profiles(id) on delete cascade,
  to_id      uuid not null references public.profiles(id) on delete cascade,
  body       text not null check (char_length(btrim(body)) between 1 and 280),
  match_id   uuid references public.matches(id) on delete set null,
  created_at timestamptz not null default now(),
  read_at    timestamptz
);
create index notes_to on public.notes (to_id, created_at desc);

alter table public.couple_prompts enable row level security;
alter table public.couple_days    enable row level security;
alter table public.couple_answers enable row level security;
alter table public.couple_stats   enable row level security;
alter table public.notes          enable row level security;
revoke all on public.couple_prompts, public.couple_days, public.couple_answers, public.couple_stats, public.notes from anon, authenticated;
revoke update (partner_pick) on public.profiles from anon, authenticated;

-- ------------------------------------------------------------------ helpers
create function game.local_day() returns date language sql stable as $$
  select (now() at time zone 'Asia/Kolkata')::date
$$;

-- my partner: the person I picked, if they picked me back
create function game.partner_of(u uuid) returns uuid language sql stable security definer set search_path = public as $$
  select p.partner_pick from profiles p join profiles o on o.id = p.partner_pick and o.partner_pick = p.id where p.id = u
$$;

-- today's three prompts for a couple (picked once, the same for both)
create function game.couple_today(a uuid, b uuid) returns int[] language plpgsql volatile security definer set search_path = public as $$
declare d date := game.local_day(); ids int[];
begin
  select prompts into ids from couple_days where user_a = least(a, b) and user_b = greatest(a, b) and day = d;
  if ids is not null then return ids; end if;
  -- prefer prompts this couple hasn't had yet
  select array_agg(id) into ids from (
    select cp.id from couple_prompts cp
    order by (select count(*) from couple_days cd where cd.user_a = least(a, b) and cd.user_b = greatest(a, b) and cp.id = any(cd.prompts)), random()
    limit 3) x;
  if ids is null or array_length(ids, 1) < 3 then raise exception 'no couple questions yet'; end if;
  insert into couple_days (user_a, user_b, day, prompts) values (least(a, b), greatest(a, b), d, ids)
    on conflict do nothing;
  select prompts into ids from couple_days where user_a = least(a, b) and user_b = greatest(a, b) and day = d;
  return ids;
end $$;

-- ------------------------------------------------------------------ public functions
-- pick (or clear, with null) who my partner is; they have to be a friend
create function public.set_partner(p_user uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if p_user is not null then
    if p_user = u then raise exception 'pick someone else'; end if;
    if not game.are_friends(u, p_user) then raise exception 'add them as a friend first'; end if;
  end if;
  update profiles set partner_pick = p_user where id = u;
  return public.my_couple();
end $$;

create function public.my_couple() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare
  u uuid := game.need_profile(); pt uuid := game.partner_of(u); pick uuid; d date := game.local_day();
  ids int[]; mine couple_answers; theirs couple_answers; st couple_stats; today jsonb := null; reveal jsonb := null;
begin
  select partner_pick into pick from profiles where id = u;
  if pt is not null then
    ids := game.couple_today(u, pt);
    select * into mine from couple_answers where user_a = least(u, pt) and user_b = greatest(u, pt) and day = d and user_id = u;
    select * into theirs from couple_answers where user_a = least(u, pt) and user_b = greatest(u, pt) and day = d and user_id = pt;
    if mine.user_id is not null and theirs.user_id is not null then
      reveal := jsonb_build_object('my_self', mine.self, 'my_guess', mine.guess, 'their_self', theirs.self, 'their_guess', theirs.guess);
    end if;
    today := jsonb_build_object(
      'day', d,
      'prompts', (select jsonb_agg(jsonb_build_object('q', cp.q, 'o', cp.o) order by k) from unnest(ids) with ordinality as t(pid, k) join couple_prompts cp on cp.id = t.pid),
      'answered', mine.user_id is not null,
      'partner_answered', theirs.user_id is not null,
      'reveal', reveal);
    select * into st from couple_stats where user_a = least(u, pt) and user_b = greatest(u, pt);
  end if;
  return jsonb_build_object(
    'partner', case when pt is not null then game.player_card(pt) end,
    'picked', case when pick is not null and pt is null then game.player_card(pick) end,
    'picked_me', coalesce((select jsonb_agg(game.player_card(p.id)) from profiles p where p.partner_pick = u and p.id is distinct from pt), '[]'),
    'streak', case when st.last_day >= d - 1 then coalesce(st.streak_cur, 0) else 0 end,
    'best', coalesce(st.streak_best, 0), 'days', coalesce(st.days, 0),
    'matched', coalesce(st.matched, 0), 'asked', coalesce(st.asked, 0),
    'today', today,
    'notes', coalesce((select jsonb_agg(jsonb_build_object('id', n.id, 'mine', n.from_id = u, 'body', n.body, 'at', n.created_at, 'read', n.read_at is not null) order by n.created_at desc)
              from (select * from notes where pt is not null and ((from_id = u and to_id = pt) or (from_id = pt and to_id = u)) order by created_at desc limit 30) n), '[]'));
end $$;

-- answer today's three: p_self = my own answers, p_guess = what I think my partner answered (option indexes 0-3)
create function public.couple_answer(p_self int[], p_guess int[]) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); pt uuid := game.partner_of(u); d date := game.local_day(); other couple_answers; got int := 0; i int;
begin
  if pt is null then raise exception 'pick your partner first'; end if;
  if coalesce(array_length(p_self, 1), 0) <> 3 or coalesce(array_length(p_guess, 1), 0) <> 3
     or exists (select 1 from unnest(p_self || p_guess) v where v not between 0 and 3) then raise exception 'answer all three'; end if;
  perform game.couple_today(u, pt);
  insert into couple_answers (user_a, user_b, day, user_id, self, guess) values (least(u, pt), greatest(u, pt), d, u, p_self, p_guess)
    on conflict do nothing;
  if not found then raise exception 'you already answered today'; end if;
  select * into other from couple_answers where user_a = least(u, pt) and user_b = greatest(u, pt) and day = d and user_id = pt;
  if other.user_id is not null then
    for i in 1..3 loop
      if p_guess[i] = other.self[i] then got := got + 1; end if;
      if other.guess[i] = p_self[i] then got := got + 1; end if;
    end loop;
    insert into couple_stats as s (user_a, user_b, streak_cur, streak_best, last_day, days, matched, asked)
      values (least(u, pt), greatest(u, pt), 1, 1, d, 1, got, 6)
    on conflict (user_a, user_b) do update set
      streak_cur = case when s.last_day = d then s.streak_cur when s.last_day = d - 1 then s.streak_cur + 1 else 1 end,
      streak_best = greatest(s.streak_best, case when s.last_day = d then s.streak_cur when s.last_day = d - 1 then s.streak_cur + 1 else 1 end),
      days = s.days + case when s.last_day = d then 0 else 1 end,
      last_day = d, matched = s.matched + got, asked = s.asked + 6;
  end if;
  return public.my_couple();
end $$;

-- a note to my partner (optionally about a match we played)
create function public.send_note(p_body text, p_match uuid default null) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); pt uuid := game.partner_of(u);
begin
  if pt is null then raise exception 'pick your partner first'; end if;
  if char_length(btrim(coalesce(p_body, ''))) not between 1 and 280 then raise exception 'write 1 to 280 characters'; end if;
  if (select count(*) from notes where from_id = u and created_at > now() - interval '1 hour') >= 30 then raise exception 'that''s a lot of notes! try again in a bit'; end if;
  if p_match is not null and not exists (select 1 from match_players where match_id = p_match and user_id = u) then p_match := null; end if;
  insert into notes (from_id, to_id, body, match_id) values (u, pt, btrim(p_body), p_match);
  return public.my_couple();
end $$;

create function public.read_notes() returns void language sql volatile security definer set search_path = public as $$
  update notes set read_at = now() where to_id = auth.uid() and read_at is null
$$;

-- inbox, now also with unread notes and "your partner answered today"
create or replace function public.my_inbox() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'requests', (select count(*) from friendships where status = 'pending' and requester <> auth.uid() and auth.uid() in (user_a, user_b)),
    'invites', coalesce((select jsonb_agg(game.match_view(m.id) order by m.created_at desc) from matches m join match_players p on p.match_id = m.id
                where p.user_id = auth.uid() and p.state = 'invited' and m.mode = 'live' and m.status = 'waiting' and m.created_at > now() - interval '15 minutes'), '[]'),
    'challenges', coalesce((select jsonb_agg(game.match_view(m.id) order by m.created_at desc) from matches m join match_players p on p.match_id = m.id
                where p.user_id = auth.uid() and p.state = 'invited' and m.mode = 'challenge' and m.status = 'playing'
                  and exists (select 1 from match_players h where h.match_id = m.id and h.user_id = m.host and h.state = 'done')), '[]'),
    'results', coalesce((select jsonb_agg(jsonb_build_object('match', m.id, 'topic', m.topic_id, 'my_score', mine.score, 'player', game.player_card(o.user_id), 'score', o.score, 'at', o.finished_at) order by o.finished_at desc)
                from matches m join match_players mine on mine.match_id = m.id and mine.user_id = auth.uid()
                join match_players o on o.match_id = m.id and o.user_id <> auth.uid() and o.state = 'done'
                where m.mode = 'challenge' and m.host = auth.uid() and o.finished_at > now() - interval '3 days'), '[]'),
    'notes', coalesce((select jsonb_agg(jsonb_build_object('id', n.id, 'from', game.player_card(n.from_id), 'body', n.body) order by n.created_at desc)
                from (select * from notes where to_id = auth.uid() and read_at is null order by created_at desc limit 10) n), '[]'),
    'partner_waiting', exists (
                select 1 from couple_answers a
                where a.day = game.local_day() and a.user_id = game.partner_of(auth.uid())
                  and a.user_a = least(auth.uid(), a.user_id) and a.user_b = greatest(auth.uid(), a.user_id)
                  and not exists (select 1 from couple_answers b where b.user_a = a.user_a and b.user_b = a.user_b and b.day = a.day and b.user_id = auth.uid())))
$$;

revoke execute on function public.set_partner(uuid), public.my_couple(), public.couple_answer(int[], int[]), public.send_note(text, uuid), public.read_notes() from public, anon;
grant execute on function public.set_partner(uuid), public.my_couple(), public.couple_answer(int[], int[]), public.send_note(text, uuid), public.read_notes() to authenticated;
revoke execute on function game.local_day(), game.partner_of(uuid), game.couple_today(uuid, uuid) from public, anon, authenticated;
