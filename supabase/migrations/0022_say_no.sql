-- Batch A: saying no everywhere. Mute a person (no invites or notifications from them, still friends), decline a
-- challenge, hide a match from history, delete a love note or turn notes off, and old drawing games fade away.
begin;

-- ============================================================ mute
create table public.mutes (
  user_id    uuid not null references public.profiles(id) on delete cascade,
  muted_id   uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, muted_id),
  check (user_id <> muted_id)
);
alter table public.mutes enable row level security;
revoke all on public.mutes from anon, authenticated;

create function game.muted(u uuid, other uuid) returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from mutes where user_id = u and muted_id = other)
$$;

create function public.mute_player(p_user uuid, p_on boolean default true) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if p_user is null or p_user = u then raise exception 'pick someone else' using errcode = '22023'; end if;
  if p_on then insert into mutes (user_id, muted_id) values (u, p_user) on conflict do nothing;
  else delete from mutes where user_id = u and muted_id = p_user; end if;
  return case when p_on then 'muted' else 'unmuted' end;
end $$;

create function public.my_mutes() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(game.player_card(muted_id) order by created_at desc), '[]') from mutes where user_id = auth.uid()
$$;

-- notifications skip people who muted whoever triggered them
create or replace function game.notify(p_user uuid, p_kind text, p_data jsonb) returns void language plpgsql volatile security definer set search_path = public as $$
begin
  if p_user is null or not exists (select 1 from push_tokens where user_id = p_user) then return; end if;
  if auth.uid() is not null and game.muted(p_user, auth.uid()) then return; end if;
  insert into push_outbox (user_id, kind, data) values (p_user, p_kind, p_data);
end $$;

-- ============================================================ decline a challenge
create function public.decline_challenge(p_match uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  update match_players p set state = 'left' from matches m
  where p.match_id = p_match and p.user_id = u and p.state = 'invited' and m.id = p.match_id and m.mode = 'challenge';
  return 'ok';
end $$;

-- ============================================================ hide a match from my history
alter table public.match_players add column hidden boolean not null default false;
create function public.hide_match(p_match uuid, p_hide boolean default true) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  update match_players set hidden = p_hide where match_id = p_match and user_id = game.need_profile();
  return 'ok';
end $$;
create or replace function public.my_history(p_limit int default 30, p_before timestamptz default null) returns jsonb
language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(game.match_view(x.id) order by x.created_at desc), '[]') from (
    select m.id, m.created_at from matches m join match_players p on p.match_id = m.id
    where p.user_id = auth.uid() and p.state = 'done' and not p.hidden and (p_before is null or m.created_at < p_before)
    order by m.created_at desc limit least(p_limit, 100)
  ) x
$$;

-- ============================================================ love notes: delete one, or turn them off
alter table public.profiles add column notes_off boolean not null default false;
create function public.delete_note(p_id bigint) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  delete from notes where id = p_id and auth.uid() in (from_id, to_id);
  return 'ok';
end $$;
create function public.set_notes_off(p_off boolean) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  update profiles set notes_off = p_off where id = game.need_profile();
  return 'ok';
end $$;
create or replace function public.send_note(p_body text, p_match uuid default null) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); pt uuid := game.partner_of(u);
begin
  if pt is null then raise exception 'pick your partner first'; end if;
  if (select notes_off from profiles where id = pt) then raise exception 'they''ve turned off notes for now' using errcode = 'P0001'; end if;
  if char_length(btrim(coalesce(p_body, ''))) not between 1 and 280 then raise exception 'write 1 to 280 characters'; end if;
  if (select count(*) from notes where from_id = u and created_at > now() - interval '1 hour') >= 30 then raise exception 'that''s a lot of notes! try again in a bit'; end if;
  if p_match is not null and not exists (select 1 from match_players where match_id = p_match and user_id = u) then p_match := null; end if;
  insert into notes (from_id, to_id, body, match_id) values (u, pt, btrim(p_body), p_match);
  return public.my_couple();
end $$;

-- ============================================================ inbox and invites leave out muted people
create or replace function public.my_inbox() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'requests', (select count(*) from friendships where status = 'pending' and requester <> auth.uid() and auth.uid() in (user_a, user_b)),
    'request_from', coalesce((select jsonb_agg(game.player_card(f.requester) order by f.created_at desc)
                from (select * from friendships where status = 'pending' and requester <> auth.uid() and auth.uid() in (user_a, user_b)
                      order by created_at desc limit 10) f), '[]'),
    'accepted', coalesce((select jsonb_agg(game.player_card(case when f.user_a = auth.uid() then f.user_b else f.user_a end) order by f.accepted_at desc)
                from (select * from friendships where status = 'accepted' and requester = auth.uid() and accepted_at > now() - interval '3 days'
                      order by accepted_at desc limit 10) f), '[]'),
    'invites', coalesce((select jsonb_agg(game.match_view(m.id) order by m.created_at desc) from matches m join match_players p on p.match_id = m.id
                where p.user_id = auth.uid() and p.state = 'invited' and m.mode = 'live' and m.status = 'waiting' and m.created_at > now() - interval '15 minutes'
                  and not game.muted(auth.uid(), m.host)), '[]'),
    'challenges', coalesce((select jsonb_agg(game.match_view(m.id) order by m.created_at desc) from matches m join match_players p on p.match_id = m.id
                where p.user_id = auth.uid() and p.state = 'invited' and m.mode = 'challenge' and m.status = 'playing' and not game.muted(auth.uid(), m.host)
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

create or replace function public.room_invites() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', r.id, 'from', game.player_card(r.host)) order by r.created_at desc), '[]')
  from draw_rooms r where r.guest = auth.uid() and r.state = 'lobby' and r.created_at > now() - interval '10 minutes'
    and not game.blocked(r.host, r.guest) and game.are_friends(r.host, r.guest) and not game.muted(r.guest, r.host)
$$;

-- drawing games with no move for 14 days drop off the list (they come back if either of you plays)
create or replace function public.draw_list() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(c order by (c->>'my_turn')::boolean desc, c->>'updated' desc), '[]')
  from (select game.draw_card(g, auth.uid()) c from draw_games g
        where auth.uid() in (g.user_a, g.user_b) and game.are_friends(g.user_a, g.user_b) and g.updated_at > now() - interval '14 days') x
$$;

revoke execute on function public.mute_player(uuid, boolean), public.my_mutes(), public.decline_challenge(uuid), public.hide_match(uuid, boolean),
  public.delete_note(bigint), public.set_notes_off(boolean) from public, anon;
grant execute on function public.mute_player(uuid, boolean), public.my_mutes(), public.decline_challenge(uuid), public.hide_match(uuid, boolean),
  public.delete_note(bigint), public.set_notes_off(boolean) to authenticated;
revoke execute on function game.muted(uuid, uuid) from public, anon, authenticated;
commit;
