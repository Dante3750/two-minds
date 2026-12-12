-- More reasons to come back: weekly leagues, a streak freeze, emoji reactions in live games, a yearly recap for couples,
-- an invite reward, and guest accounts that can be kept later.
begin;

-- ============================================================ weekly leagues
-- Every week you're placed in a group of up to 20 at your league level. Every match's XP counts.
-- When the week ends: the top 5 go up a league, the bottom 5 go down (in groups of 10 or more), the rest stay.
create table public.league_members (
  week    date not null,
  user_id uuid not null references public.profiles(id) on delete cascade,
  tier    smallint not null check (tier between 0 and 6),
  grp     int not null,
  points  int not null default 0,
  joined  timestamptz not null default now(),
  primary key (week, user_id)
);
create index on public.league_members (week, tier, grp);
alter table public.league_members enable row level security;
revoke all on public.league_members from anon, authenticated;

-- the league a player starts this week in: from how they finished last time they played
create function game.league_tier_for(u uuid) returns smallint language plpgsql stable security definer set search_path = public as $$
declare last league_members; pos int; n int;
begin
  select * into last from league_members where user_id = u and week < game.week_of() order by week desc limit 1;
  if last.user_id is null then return 0; end if;
  select count(*) into n from league_members where week = last.week and tier = last.tier and grp = last.grp;
  select count(*) + 1 into pos from league_members m where m.week = last.week and m.tier = last.tier and m.grp = last.grp
    and (m.points > last.points or (m.points = last.points and m.joined < last.joined));
  if last.week < game.week_of() - 7 then return last.tier; end if;             -- missed a week or more: stay where you were
  if pos <= 5 and last.points > 0 and n > 1 then return least(6, last.tier + 1); end if;
  if n >= 10 and pos > n - 5 then return greatest(0, last.tier - 1); end if;
  return last.tier;
end $$;

create function game.league_join(u uuid) returns public.league_members language plpgsql volatile security definer set search_path = public as $$
declare m league_members; w date := game.week_of(); t smallint; g int;
begin
  select * into m from league_members where week = w and user_id = u;
  if m.user_id is not null then return m; end if;
  t := game.league_tier_for(u);
  perform pg_advisory_xact_lock(hashtext('league:' || w || ':' || t));
  select grp into g from league_members where week = w and tier = t group by grp having count(*) < 20 order by grp limit 1;
  if g is null then select coalesce(max(grp), 0) + 1 into g from league_members where week = w and tier = t; end if;
  insert into league_members (week, user_id, tier, grp) values (w, u, t, g) on conflict do nothing;
  select * into m from league_members where week = w and user_id = u;
  return m;
end $$;

-- every XP a match gives also goes to this week's league
create function game.league_points() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if coalesce(new.xp, 0) > coalesce(old.xp, 0) then
    perform game.league_join(new.user_id);
    update league_members set points = points + (coalesce(new.xp, 0) - coalesce(old.xp, 0)) where week = game.week_of() and user_id = new.user_id;
  end if;
  return new;
end $$;
create trigger league_points after update of xp on public.match_players for each row execute function game.league_points();

create function public.league() returns jsonb language plpgsql stable security definer set search_path = public as $$
declare u uuid := game.need_profile(); m league_members; n int;
begin
  select * into m from league_members where week = game.week_of() and user_id = u;
  if m.user_id is null then
    return jsonb_build_object('joined', false, 'tier', game.league_tier_for(u), 'ends', game.week_of() + 7);
  end if;
  select count(*) into n from league_members where week = m.week and tier = m.tier and grp = m.grp;
  return jsonb_build_object('joined', true, 'tier', m.tier, 'ends', m.week + 7, 'size', n,
    'up', case when m.tier < 6 then least(5, greatest(n - 1, 0)) else 0 end, 'down', case when m.tier > 0 and n >= 10 then 5 else 0 end,
    'rows', (select jsonb_agg(jsonb_build_object('player', game.player_card(x.user_id), 'points', x.points, 'me', x.user_id = u) order by x.points desc, x.joined)
             from league_members x where x.week = m.week and x.tier = m.tier and x.grp = m.grp));
end $$;

-- ============================================================ streak freeze
-- One free freeze a week: miss a single day and your streak carries on (used automatically).
alter table public.profiles add column freeze_week date, add column freeze_used date;
create function game.streak_freeze() returns trigger language plpgsql as $$
declare today date := (now() at time zone 'utc')::date;
begin
  if new.streak_day = today and old.streak_day = today - 2 and new.streak_cur = 1 and old.streak_cur >= 1
     and (old.freeze_week is distinct from game.week_of()) then
    new.streak_cur := old.streak_cur + 1;
    new.streak_best := greatest(new.streak_best, new.streak_cur);
    new.freeze_week := game.week_of();
    new.freeze_used := today;
  end if;
  return new;
end $$;
create trigger streak_freeze before update of streak_cur on public.profiles for each row execute function game.streak_freeze();

-- ============================================================ emoji reactions in live games
create table public.match_reactions (
  id         bigserial primary key,
  match_id   uuid not null references public.matches(id) on delete cascade,
  user_id    uuid not null references public.profiles(id) on delete cascade,
  emoji      text not null check (emoji in ('😂', '🔥', '😱', '👏', '😤', '❤️')),
  created_at timestamptz not null default now()
);
create index on public.match_reactions (match_id, id);
alter table public.match_reactions enable row level security;
revoke all on public.match_reactions from anon, authenticated;

create function public.react(p_match uuid, p_emoji text) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if not exists (select 1 from match_players where match_id = p_match and user_id = u) then raise exception 'match not found' using errcode = 'P0002'; end if;
  if (select count(*) from match_reactions where match_id = p_match and user_id = u and created_at > now() - interval '3 seconds') >= 3 then return 'slow down'; end if;
  insert into match_reactions (match_id, user_id, emoji) values (p_match, u, p_emoji);
  return 'ok';
end $$;

create function public.reactions(p_match uuid, p_after bigint default 0) returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', r.id, 'emoji', r.emoji) order by r.id), '[]')
  from match_reactions r
  where r.match_id = p_match and r.id > coalesce(p_after, 0) and r.user_id <> auth.uid()
    and exists (select 1 from match_players where match_id = p_match and user_id = auth.uid())
$$;

-- ============================================================ "us" recap
create function public.couple_recap(p_year int default null) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare u uuid := game.need_profile(); pt uuid := game.partner_of(u); y int := coalesce(p_year, extract(year from now())::int);
        a uuid; b uuid; r jsonb;
begin
  if pt is null then return null; end if;
  a := least(u, pt); b := greatest(u, pt);
  with games as (
    select x.id, x.topic_id, me.score my, them.score their
    from matches x join match_players me on me.match_id = x.id and me.user_id = u join match_players them on them.match_id = x.id and them.user_id = pt
    where extract(year from x.created_at) = y and me.state = 'done' and them.state = 'done'
  )
  select jsonb_build_object('year', y, 'partner', game.player_card(pt),
    'games', (select count(*) from games),
    'my_wins', (select count(*) from games where my > their), 'their_wins', (select count(*) from games where their > my),
    'draws', (select count(*) from games where my = their),
    'top_topic', (select topic_id from games group by topic_id order by count(*) desc, topic_id limit 1),
    'days', (select count(distinct day) from couple_answers where user_a = a and user_b = b and extract(year from day) = y),
    'streak_best', coalesce((select streak_best from couple_stats where user_a = a and user_b = b), 0),
    'match_pct', coalesce((select case when asked > 0 then matched * 100 / asked end from couple_stats where user_a = a and user_b = b), 0),
    'notes_me', (select count(*) from notes where from_id = u and to_id = pt and extract(year from created_at) = y),
    'notes_them', (select count(*) from notes where from_id = pt and to_id = u and extract(year from created_at) = y),
    'drawings', (select count(*) from draw_turns t join draw_games g on g.id = t.game_id where g.user_a = a and g.user_b = b and t.result = 'solved' and extract(year from t.created_at) = y))
  into r;
  return r;
end $$;

-- ============================================================ invite reward
-- A new player (in their first week) can enter a friend's code: you become friends and both get the heart frame.
alter table public.profiles add column invited_by uuid references public.profiles(id) on delete set null;
alter table public.profiles drop constraint if exists profiles_frame_check;
alter table public.profiles add constraint profiles_frame_check check (frame in ('bronze','silver','gold','plat','diamond','flame','heart'));

create function public.claim_invite(p_code text) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); me profiles; t uuid; c text := lower(regexp_replace(coalesce(p_code, ''), '[^a-zA-Z0-9]', '', 'g'));
begin
  select * into me from profiles where id = u;
  if me.invited_by is not null then return 'already'; end if;
  if me.created_at < now() - interval '7 days' then return 'too_late'; end if;
  select id into t from profiles where code = c or username = c;
  if t is null then return 'not_found'; end if;
  if t = u then return 'self'; end if;
  if game.blocked(u, t) then return 'not_found'; end if;
  update profiles set invited_by = t where id = u;
  insert into friendships (user_a, user_b, requester, status, accepted_at) values (least(u, t), greatest(u, t), u, 'accepted', now())
  on conflict (user_a, user_b) do update set status = 'accepted', accepted_at = coalesce(friendships.accepted_at, now());
  update profiles set badges = (select array_agg(distinct e order by e) from unnest(badges || array['squad']) e) where id in (u, t);
  perform game.notify(t, 'friend_accepted', jsonb_build_object('name', me.name, 'key', 'i:' || u));
  return 'ok';
end $$;

-- ============================================================ guests
-- Guest accounts (Supabase anonymous sign-in) play like everyone else; my_profile says so, so the app can offer to keep it.
create or replace function public.my_profile() returns jsonb language sql stable security definer set search_path = public as $$
  select to_jsonb(p) - 'is_admin' || jsonb_build_object('is_admin', p.is_admin,
    'guest', coalesce((select (to_jsonb(au) ->> 'is_anonymous')::boolean from auth.users au where au.id = p.id), false),
    'freeze_ready', p.freeze_week is distinct from game.week_of(),
    'week', coalesce((select jsonb_build_object('points', points, 'games', games) from weekly where user_id = p.id and week = game.week_of()), '{"points":0,"games":0}'),
    'topics', coalesce((select jsonb_object_agg(topic_id, jsonb_build_object('xp', xp, 'played', played, 'won', won, 'best', best)) from topic_stats where user_id = p.id), '{}'))
  from profiles p where p.id = auth.uid()
$$;

revoke execute on function public.league(), public.react(uuid, text), public.reactions(uuid, bigint), public.couple_recap(int), public.claim_invite(text) from public, anon;
grant execute on function public.league(), public.react(uuid, text), public.reactions(uuid, bigint), public.couple_recap(int), public.claim_invite(text) to authenticated;
revoke execute on function game.league_tier_for(uuid), game.league_join(uuid) from public, anon, authenticated;
commit;
