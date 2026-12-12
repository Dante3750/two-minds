-- Live word games for two, sharing one room system:
--   chain: say a word that starts with the last letter of theirs (15s a turn, 3 lives each; the other player can call out a fake word)
--   story: add one line each to a story (30s a turn, 10 turns), then share it
begin;

create table public.play_rooms (
  id         uuid primary key default gen_random_uuid(),
  kind       text not null check (kind in ('chain', 'story')),
  host       uuid not null references public.profiles(id) on delete cascade,
  guest      uuid not null references public.profiles(id) on delete cascade,
  state      text not null default 'lobby' check (state in ('lobby', 'playing', 'over')),
  turn       uuid,                                  -- whose move it is
  turn_ends  timestamptz,
  turns      int not null default 0,                -- moves made or missed
  lives_host int not null default 3,
  lives_guest int not null default 3,
  winner     uuid,
  seen_host  timestamptz,
  seen_guest timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index on public.play_rooms (guest, state);
create table public.play_moves (
  id      bigserial primary key,
  room_id uuid not null references public.play_rooms(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  body    text,                                     -- null = ran out of time
  ok      boolean not null default true,            -- false once called out as not a real word
  at      timestamptz not null default now()
);
create index on public.play_moves (room_id, id);
alter table public.play_rooms enable row level security;
alter table public.play_moves enable row level security;
revoke all on public.play_rooms, public.play_moves from anon, authenticated;

create function game.secs(kind text) returns int language sql immutable as $$ select case kind when 'chain' then 15 else 30 end $$;

-- first and last letter, ignoring vowel signs and other marks in Hindi and Malayalam ("बिल्ली" ends in ल, "പൂച്ച" ends in ച)
create function game.chain_clean(s text) returns text language sql immutable as $$
  select regexp_replace(lower(btrim(coalesce(s, ''))), '[^[:alnum:]ऀ-ॿഀ-ൿ]+', '', 'g')
$$;
create function game.chain_last(s text) returns text language sql immutable as $$
  -- Malayalam chillu letters (ൻ ർ ൽ ൾ ൺ ൿ) count as their full letter, so "അവൻ" goes on with ന
  select translate(right(regexp_replace(game.chain_clean(s), '[ऀ-ःऺ-ॏॢॣ॒॑ഀ-ഃ഻഼ാ-ൗൢൣ]+$', ''), 1), 'ൺൻർൽൾൿ', 'ണനരലളക')
$$;
create function game.chain_first(s text) returns text language sql immutable as $$ select left(game.chain_clean(s), 1) $$;

create function game.play_for(p_room uuid) returns public.play_rooms language plpgsql volatile security definer set search_path = public as $$
declare r play_rooms; u uuid := auth.uid();
begin
  select * into r from play_rooms where id = p_room for update;
  if r.id is null or u not in (r.host, r.guest) then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  -- the clock: a missed turn costs a life in the chain, and just passes in the story
  while r.state = 'playing' and r.turn_ends < now() loop
    insert into play_moves (room_id, user_id, body, at) values (r.id, r.turn, null, r.turn_ends);
    if r.kind = 'chain' then
      if r.turn = r.host then r.lives_host := r.lives_host - 1; else r.lives_guest := r.lives_guest - 1; end if;
    end if;
    r.turns := r.turns + 1;
    r.turn := case when r.turn = r.host then r.guest else r.host end;
    r.turn_ends := r.turn_ends + make_interval(secs => game.secs(r.kind));
    if (r.kind = 'chain' and least(r.lives_host, r.lives_guest) <= 0) or (r.kind = 'story' and r.turns >= 10) then
      r.state := 'over'; r.turn := null; r.turn_ends := null;
      if r.kind = 'chain' then r.winner := case when r.lives_host <= 0 then r.guest else r.host end; end if;
    end if;
  end loop;
  if u = r.host then r.seen_host := now(); else r.seen_guest := now(); end if;
  update play_rooms set state = r.state, turn = r.turn, turn_ends = r.turn_ends, turns = r.turns, lives_host = r.lives_host, lives_guest = r.lives_guest,
    winner = r.winner, seen_host = r.seen_host, seen_guest = r.seen_guest, updated_at = now() where id = r.id;
  return r;
end $$;

create function game.play_view(r public.play_rooms, u uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', r.id, 'kind', r.kind, 'state', r.state,
    'friend', game.player_card(case when r.host = u then r.guest else r.host end),
    'my_turn', r.turn = u, 'left_ms', case when r.turn_ends is not null then greatest(0, (extract(epoch from (r.turn_ends - now())) * 1000)::int) end,
    'turns', r.turns, 'my_lives', case when r.host = u then r.lives_host else r.lives_guest end,
    'their_lives', case when r.host = u then r.lives_guest else r.lives_host end,
    'won', case when r.winner is null then null else r.winner = u end,
    'friend_here', coalesce(case when r.host = u then r.seen_guest else r.seen_host end > now() - interval '15 seconds', false),
    'need', case when r.kind = 'chain' then (select game.chain_last(body) from play_moves where room_id = r.id and body is not null and ok order by id desc limit 1) end,
    'moves', coalesce((select jsonb_agg(jsonb_build_object('id', m.id, 'mine', m.user_id = u, 'body', m.body, 'ok', m.ok) order by m.id) from play_moves m where m.room_id = r.id), '[]'))
$$;

create function public.play_invite(p_friend uuid, p_kind text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r play_rooms;
begin
  if p_kind not in ('chain', 'story') then raise exception 'unknown game' using errcode = '22023'; end if;
  if p_friend is null or p_friend = u or game.blocked(u, p_friend) or not game.are_friends(u, p_friend) then raise exception 'you can only play this with friends' using errcode = '42501'; end if;
  if game.muted(p_friend, u) then raise exception 'they can''t play right now' using errcode = 'P0001'; end if;
  update play_rooms set state = 'over', turn = null, turn_ends = null, updated_at = now()
    where state <> 'over' and ((host = u and guest = p_friend) or (host = p_friend and guest = u));
  insert into play_rooms (kind, host, guest, seen_host) values (p_kind, u, p_friend, now()) returning * into r;
  perform game.notify(p_friend, 'play_' || p_kind, jsonb_build_object('key', 'p:' || r.id, 'room', r.id, 'name', (select name from profiles where id = u)));
  return game.play_view(r, u);
end $$;

-- live word games waiting for me (invites from the last 10 minutes)
create function public.play_invites() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', r.id, 'kind', r.kind, 'from', game.player_card(r.host)) order by r.created_at desc), '[]')
  from play_rooms r where r.guest = auth.uid() and r.state = 'lobby' and r.created_at > now() - interval '10 minutes' and not game.blocked(r.guest, r.host)
$$;

create function public.play_join(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r play_rooms := game.play_for(p_room);
begin
  if r.guest <> u then raise exception 'not your invite' using errcode = '42501'; end if;
  if r.state = 'lobby' then
    -- the guest starts: it's their first move that gets the game going
    update play_rooms set state = 'playing', turn = u, turn_ends = now() + make_interval(secs => game.secs(r.kind) + 5), updated_at = now() where id = r.id returning * into r;
  end if;
  return game.play_view(r, u);
end $$;

create function public.play_decline(p_room uuid) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  update play_rooms set state = 'over', updated_at = now() where id = p_room and guest = auth.uid() and state = 'lobby';
  return 'ok';
end $$;

create function public.play_leave(p_room uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := auth.uid();
begin
  update play_rooms set state = 'over', turn = null, turn_ends = null,
    winner = case when kind = 'chain' and state = 'playing' then (case when host = u then guest else host end) else winner end, updated_at = now()
  where id = p_room and u in (host, guest) and state <> 'over';
  return 'ok';
end $$;

create function public.play_state(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare r play_rooms := game.play_for(p_room);
begin
  return game.play_view(r, auth.uid());
end $$;

create function public.play_move(p_room uuid, p_text text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r play_rooms := game.play_for(p_room); t text := btrim(regexp_replace(coalesce(p_text, ''), '\s+', ' ', 'g')); prev text;
begin
  if r.state <> 'playing' then raise exception 'the game is over' using errcode = 'P0001'; end if;
  if r.turn <> u then raise exception 'wait for your turn' using errcode = 'P0001'; end if;
  if r.kind = 'chain' then
    if t ~ '\s' or char_length(game.chain_clean(t)) < 2 or char_length(t) > 24 then raise exception 'one word, at least 2 letters' using errcode = '22023'; end if;
    select body into prev from play_moves where room_id = r.id and body is not null and ok order by id desc limit 1;
    if prev is not null and game.chain_first(t) <> game.chain_last(prev) then
      raise exception 'it has to start with "%"', upper(game.chain_last(prev)) using errcode = '22023';
    end if;
    if exists (select 1 from play_moves where room_id = r.id and ok and game.chain_clean(body) = game.chain_clean(t)) then raise exception 'already used' using errcode = '22023'; end if;
  else
    if char_length(t) < 2 or char_length(t) > 140 then raise exception 'write one line (up to 140 letters)' using errcode = '22023'; end if;
  end if;
  insert into play_moves (room_id, user_id, body) values (r.id, u, t);
  r.turns := r.turns + 1;
  if r.kind = 'story' and r.turns >= 10 then
    update play_rooms set state = 'over', turn = null, turn_ends = null, turns = r.turns, updated_at = now() where id = r.id returning * into r;
  else
    update play_rooms set turn = case when u = host then guest else host end, turn_ends = now() + make_interval(secs => game.secs(kind)), turns = r.turns, updated_at = now()
    where id = r.id returning * into r;
  end if;
  return game.play_view(r, u);
end $$;

-- word chain: "that's not a word!" on the other player's latest word, while it's my turn. They lose a life and I go on from the word before.
create function public.play_reject(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r play_rooms := game.play_for(p_room); m play_moves;
begin
  if r.kind <> 'chain' or r.state <> 'playing' or r.turn <> u then raise exception 'you can only call out their last word on your turn' using errcode = 'P0001'; end if;
  select * into m from play_moves where room_id = r.id order by id desc limit 1;
  if m.id is null or m.user_id = u or m.body is null or not m.ok then raise exception 'nothing to call out' using errcode = 'P0001'; end if;
  update play_moves set ok = false where id = m.id;
  if m.user_id = r.host then r.lives_host := r.lives_host - 1; else r.lives_guest := r.lives_guest - 1; end if;
  if least(r.lives_host, r.lives_guest) <= 0 then
    update play_rooms set state = 'over', turn = null, turn_ends = null, lives_host = r.lives_host, lives_guest = r.lives_guest, winner = u, updated_at = now() where id = r.id returning * into r;
  else
    update play_rooms set lives_host = r.lives_host, lives_guest = r.lives_guest, turn_ends = now() + make_interval(secs => game.secs(kind)), updated_at = now() where id = r.id returning * into r;
  end if;
  return game.play_view(r, u);
end $$;

revoke execute on function public.play_invite(uuid, text), public.play_invites(), public.play_join(uuid), public.play_decline(uuid), public.play_leave(uuid),
  public.play_state(uuid), public.play_move(uuid, text), public.play_reject(uuid) from public, anon;
grant execute on function public.play_invite(uuid, text), public.play_invites(), public.play_join(uuid), public.play_decline(uuid), public.play_leave(uuid),
  public.play_state(uuid), public.play_move(uuid, text), public.play_reject(uuid) to authenticated;
commit;
