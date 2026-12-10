-- Keeping the app healthy:
--   * app_config: minimum/latest app version, a notice banner, and feature switches (turn a feature off without an update)
--   * crash reports and feedback sent from the app
--   * blocking and reporting players
-- Tables are not readable directly; everything goes through the functions below.
begin;

-- ============================================================ config
create table public.app_config (
  key        text primary key,
  value      jsonb not null,
  note       text,
  updated_at timestamptz not null default now()
);
insert into public.app_config (key, value, note) values
  ('min_version',    '0',    'Versions below this must update before playing (Play version code)'),
  ('latest_version', '0',    'Versions below this get a gentle "update available" prompt'),
  ('notice',         'null', 'A banner for everyone, e.g. {"en":"Maintenance tonight 11pm"}; null hides it'),
  ('off',            '[]',   'Features switched off. Known: replay, google, couple, suggest, quick, live, daily');

-- anyone (signed in or not) can read it: the app checks it before sign-in too
create function public.get_config() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_object_agg(key, value), '{}') from app_config
$$;

create function game.is_off(p_feature text) returns boolean language sql stable security definer set search_path = public as $$
  select coalesce((select value ? p_feature from app_config where key = 'off'), false)
$$;

create function game.is_admin() returns boolean language sql stable security definer set search_path = public as $$
  select coalesce((select is_admin from profiles where id = auth.uid()), false)
$$;

-- ============================================================ crashes and feedback
create table public.crash_reports (
  id          bigserial primary key,
  user_id     uuid references public.profiles(id) on delete set null,
  app_version text,
  device      text,
  android     text,
  stack       text not null,
  created_at  timestamptz not null default now()
);
create index on public.crash_reports (created_at desc);

create table public.feedback (
  id          bigserial primary key,
  user_id     uuid not null references public.profiles(id) on delete cascade,
  kind        text not null check (kind in ('bug','idea','other')),
  body        text not null check (char_length(body) between 1 and 2000),
  app_version text,
  device      text,
  status      text not null default 'new' check (status in ('new','done')),
  created_at  timestamptz not null default now()
);

-- the app sends this on the next start after a crash; works before sign-in too
create function public.report_crash(p_version text, p_device text, p_android text, p_stack text) returns text
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := (select id from profiles where id = auth.uid());
begin
  if coalesce(btrim(p_stack), '') = '' then return 'empty'; end if;
  -- don't let a crash loop (or anyone) flood the table
  if (select count(*) from crash_reports where created_at > now() - interval '1 hour') >= 300 then return 'busy'; end if;
  if u is not null and (select count(*) from crash_reports where user_id = u and created_at > now() - interval '1 day') >= 20 then return 'busy'; end if;
  insert into crash_reports (user_id, app_version, device, android, stack)
  values (u, left(p_version, 40), left(p_device, 80), left(p_android, 20), left(p_stack, 8000));
  return 'thanks';
end $$;

create function public.send_feedback(p_kind text, p_body text, p_version text default null, p_device text default null) returns text
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if p_kind not in ('bug','idea','other') then p_kind := 'other'; end if;
  if char_length(btrim(coalesce(p_body, ''))) not between 1 and 2000 then raise exception 'write 1 to 2000 characters' using errcode = '22023'; end if;
  if (select count(*) from feedback where user_id = u and created_at > now() - interval '1 hour') >= 10 then
    raise exception 'thanks! that''s plenty for now, try again in an hour' using errcode = 'P0001';
  end if;
  insert into feedback (user_id, kind, body, app_version, device) values (u, p_kind, btrim(p_body), left(p_version, 40), left(p_device, 80));
  return 'thanks';
end $$;

-- ============================================================ blocking and reporting players
create table public.blocks (
  user_id    uuid not null references public.profiles(id) on delete cascade,
  blocked_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, blocked_id),
  check (user_id <> blocked_id)
);
create index on public.blocks (blocked_id);

create table public.player_reports (
  id         bigserial primary key,
  reporter   uuid not null references public.profiles(id) on delete cascade,
  reported   uuid not null references public.profiles(id) on delete cascade,
  reason     text not null check (reason in ('name','rude','cheating','other')),
  note       text check (char_length(note) <= 300),
  match_id   uuid references public.matches(id) on delete set null,
  status     text not null default 'new' check (status in ('new','done')),
  created_at timestamptz not null default now(),
  unique (reporter, reported, reason)
);

-- either of them blocked the other
create function game.blocked(a uuid, b uuid) returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from blocks where (user_id = a and blocked_id = b) or (user_id = b and blocked_id = a))
$$;

-- blocking ends the friendship and the couple link, and stops requests, quick matches and replays between you
create function public.block_player(p_user uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if p_user is null or p_user = u then raise exception 'pick someone else' using errcode = '22023'; end if;
  if not exists (select 1 from profiles where id = p_user) then raise exception 'player not found' using errcode = 'P0002'; end if;
  insert into blocks (user_id, blocked_id) values (u, p_user) on conflict do nothing;
  delete from friendships where user_a = least(u, p_user) and user_b = greatest(u, p_user);
  update profiles set partner_pick = null where (id = u and partner_pick = p_user) or (id = p_user and partner_pick = u);
  -- pending live invites between the two go away
  update match_players mp set state = 'left' from matches m
  where m.id = mp.match_id and m.mode = 'live' and m.status = 'waiting' and mp.state = 'invited'
    and ((mp.user_id = u and m.host = p_user) or (mp.user_id = p_user and m.host = u));
  return 'blocked';
end $$;

create function public.unblock_player(p_user uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  delete from blocks where user_id = u and blocked_id = p_user;
  return 'unblocked';
end $$;

create function public.my_blocks() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(game.player_card(blocked_id) order by created_at desc), '[]') from blocks where user_id = auth.uid()
$$;

create function public.report_player(p_user uuid, p_reason text, p_note text default null, p_match uuid default null, p_block boolean default false) returns text
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if p_user is null or p_user = u then raise exception 'pick someone else' using errcode = '22023'; end if;
  if p_reason not in ('name','rude','cheating','other') then p_reason := 'other'; end if;
  if (select count(*) from player_reports where reporter = u and created_at > now() - interval '1 day') >= 20 then return 'thanks'; end if;
  if p_match is not null and not exists (select 1 from match_players where match_id = p_match and user_id = u) then p_match := null; end if;
  insert into player_reports (reporter, reported, reason, note, match_id)
  values (u, p_user, p_reason, nullif(left(btrim(coalesce(p_note, '')), 300), ''), p_match)
  on conflict (reporter, reported, reason) do update set note = coalesce(excluded.note, player_reports.note), created_at = now(), status = 'new';
  if p_block then perform public.block_player(p_user); end if;
  return 'thanks';
end $$;

-- ============================================================ admin view
create function public.admin_inbox() returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
  if not game.is_admin() then raise exception 'admins only' using errcode = '42501'; end if;
  return jsonb_build_object(
    'feedback', coalesce((select jsonb_agg(jsonb_build_object('id', f.id, 'kind', f.kind, 'body', f.body, 'version', f.app_version, 'device', f.device,
                  'at', f.created_at, 'by', game.player_card(f.user_id)) order by f.created_at desc)
                from (select * from feedback where status = 'new' order by created_at desc limit 50) f), '[]'),
    'reports', coalesce((select jsonb_agg(jsonb_build_object('id', r.id, 'reason', r.reason, 'note', r.note, 'at', r.created_at,
                  'by', game.player_card(r.reporter), 'player', game.player_card(r.reported),
                  'count', (select count(distinct reporter) from player_reports x where x.reported = r.reported)) order by r.created_at desc)
                from (select * from player_reports where status = 'new' order by created_at desc limit 50) r), '[]'),
    -- crashes grouped by their first line, newest first
    'crashes', coalesce((select jsonb_agg(c order by c->>'last' desc) from (
                  select jsonb_build_object('first', split_part(stack, E'\n', 1), 'count', count(*), 'users', count(distinct user_id),
                    'last', max(created_at), 'version', max(app_version), 'stack', (array_agg(stack order by created_at desc))[1]) c
                  from crash_reports where created_at > now() - interval '30 days' group by split_part(stack, E'\n', 1)
                  order by max(created_at) desc limit 30) g), '[]'));
end $$;

create function public.admin_close(p_kind text, p_id bigint) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  if not game.is_admin() then raise exception 'admins only' using errcode = '42501'; end if;
  if p_kind = 'feedback' then update feedback set status = 'done' where id = p_id;
  elsif p_kind = 'report' then update player_reports set status = 'done' where id = p_id;
  end if;
  return 'done';
end $$;

-- ============================================================ existing functions that now respect blocks and switches
create or replace function public.friend_request(p_who text) returns text
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); w text := lower(regexp_replace(btrim(p_who), '^@', '')); t uuid; f friendships;
begin
  select id into t from profiles where username = w or code = regexp_replace(w, '[^a-z0-9]', '', 'g');
  if t is null then return 'not_found'; end if;
  if t = u then return 'self'; end if;
  if exists (select 1 from blocks where user_id = u and blocked_id = t) then return 'blocked'; end if;
  if exists (select 1 from blocks where user_id = t and blocked_id = u) then return 'not_found'; end if;
  select * into f from friendships where user_a = least(u, t) and user_b = greatest(u, t);
  if found then
    if f.status = 'accepted' then return 'already'; end if;
    if f.requester <> u then          -- they asked me already: that's a yes
      update friendships set status = 'accepted', accepted_at = now() where user_a = f.user_a and user_b = f.user_b;
      return 'accepted';
    end if;
    return 'pending';
  end if;
  insert into friendships (user_a, user_b, status, requester) values (least(u, t), greatest(u, t), 'pending', u);
  return 'sent';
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

-- ============================================================ permissions
alter table public.app_config     enable row level security;
alter table public.crash_reports  enable row level security;
alter table public.feedback       enable row level security;
alter table public.blocks         enable row level security;
alter table public.player_reports enable row level security;
revoke all on public.app_config, public.crash_reports, public.feedback, public.blocks, public.player_reports from anon, authenticated;

revoke execute on function public.get_config(), public.report_crash(text, text, text, text) from public;
grant execute on function public.get_config(), public.report_crash(text, text, text, text) to anon, authenticated;
revoke execute on function public.send_feedback(text, text, text, text), public.block_player(uuid), public.unblock_player(uuid), public.my_blocks(),
  public.report_player(uuid, text, text, uuid, boolean), public.admin_inbox(), public.admin_close(text, bigint) from public, anon;
grant execute on function public.send_feedback(text, text, text, text), public.block_player(uuid), public.unblock_player(uuid), public.my_blocks(),
  public.report_player(uuid, text, text, uuid, boolean), public.admin_inbox(), public.admin_close(text, bigint) to authenticated;
revoke execute on function game.is_off(text), game.is_admin(), game.blocked(uuid, uuid) from public, anon, authenticated;

commit;
