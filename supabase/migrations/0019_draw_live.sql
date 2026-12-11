-- Live Draw & Guess: both friends in one room at the same time. One draws (the lines reach the other phone live over
-- Supabase Realtime, with a saved copy here as a fallback), the other keeps sending guesses like chat messages until one
-- is right or the 80 seconds run out. Then they swap.
begin;

create table public.draw_rooms (
  id         uuid primary key default gen_random_uuid(),
  host       uuid not null references public.profiles(id) on delete cascade,
  guest      uuid not null references public.profiles(id) on delete cascade,
  drawer     uuid not null references public.profiles(id) on delete cascade,
  state      text not null default 'lobby' check (state in ('lobby', 'pick', 'drawing', 'reveal', 'over')),
  round      int not null default 0,
  offer      int[],
  word_id    int references public.draw_words(id),
  strokes    jsonb not null default '[]',
  ends_at    timestamptz,
  solved_ms  int,                                   -- how long the guess took; null = nobody got it
  host_pts   int not null default 0,
  guest_pts  int not null default 0,
  seen_host  timestamptz not null default now(),    -- last time each phone checked in (to spot a player who left)
  seen_guest timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index on public.draw_rooms (guest, state);
create index on public.draw_rooms (host, state);

create table public.draw_room_chat (
  id         bigserial primary key,
  room_id    uuid not null references public.draw_rooms(id) on delete cascade,
  round      int not null,
  user_id    uuid not null references public.profiles(id) on delete cascade,
  body       text not null check (char_length(body) between 1 and 60),
  right_one  boolean not null default false,
  created_at timestamptz not null default now()
);
create index on public.draw_room_chat (room_id, id);

alter table public.draw_rooms enable row level security;
alter table public.draw_room_chat enable row level security;
revoke all on public.draw_rooms, public.draw_room_chat from anon, authenticated;

create function game.room_for(p_room uuid) returns public.draw_rooms language plpgsql volatile security definer set search_path = public as $$
declare r draw_rooms; u uuid := game.need_profile();
begin
  select * into r from draw_rooms where id = p_room and u in (host, guest) for update;
  if r.id is null then raise exception 'room not found' using errcode = 'P0002'; end if;
  -- time's up: show the word
  if r.state = 'drawing' and r.ends_at < now() then
    update draw_rooms set state = 'reveal', updated_at = now() where id = r.id returning * into r;
  end if;
  return r;
end $$;

-- what one phone sees: never the word while the other one is still guessing it
create function game.room_view(r public.draw_rooms, u uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare other uuid := case when r.host = u then r.guest else r.host end; w draw_words; l text := game.draw_lang(u);
begin
  if r.word_id is not null then select * into w from draw_words where id = r.word_id; end if;
  return jsonb_build_object('id', r.id, 'state', r.state, 'round', r.round, 'i_draw', r.drawer = u, 'friend', game.player_card(other),
    'me_pts', case when r.host = u then r.host_pts else r.guest_pts end, 'friend_pts', case when r.host = u then r.guest_pts else r.host_pts end,
    'left_ms', case when r.state = 'drawing' then greatest(0, (extract(epoch from (r.ends_at - now())) * 1000)::int) end,
    'word', case when w.id is not null and (r.drawer = u or r.state in ('reveal', 'over')) then game.draw_word(w, l) end,
    'size', case when w.id is not null then jsonb_array_length(w.parts->l) end,
    'level', w.level, 'solved_ms', r.solved_ms,
    'friend_here', coalesce(case when r.host = u then r.seen_guest else r.seen_host end > now() - interval '20 seconds', false),
    'chat', coalesce((select jsonb_agg(jsonb_build_object('id', c.id, 'mine', c.user_id = u, 'body', case when c.right_one then null else c.body end, 'right', c.right_one) order by c.id)
                      from (select * from draw_room_chat where room_id = r.id and round = r.round order by id desc limit 40) c), '[]'));
end $$;

-- invite a friend to draw live (one open room per pair; an old one is reused)
create function public.room_invite(p_friend uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms;
begin
  if p_friend is null or p_friend = u then raise exception 'pick a friend' using errcode = '22023'; end if;
  if game.blocked(u, p_friend) or not game.are_friends(u, p_friend) then raise exception 'you can only draw with friends' using errcode = '42501'; end if;
  update draw_rooms set state = 'over', updated_at = now()
    where state <> 'over' and ((host = u and guest = p_friend) or (host = p_friend and guest = u));
  insert into draw_rooms (host, guest, drawer) values (u, p_friend, u) returning * into r;
  perform game.notify(p_friend, 'draw_live', jsonb_build_object('key', 'r:' || r.id, 'room', r.id, 'name', (select name from profiles where id = u)));
  return game.room_view(r, u);
end $$;

-- live rooms waiting for me to join (invites from the last 10 minutes)
create function public.room_invites() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', r.id, 'from', game.player_card(r.host)) order by r.created_at desc), '[]')
  from draw_rooms r where r.guest = auth.uid() and r.state = 'lobby' and r.created_at > now() - interval '10 minutes'
$$;

create function public.room_join(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room);
begin
  if r.guest <> u then raise exception 'not your invite' using errcode = '42501'; end if;
  if r.state = 'lobby' then
    update draw_rooms set state = 'pick', round = 1, seen_guest = now(), updated_at = now() where id = r.id returning * into r;
  end if;
  return game.room_view(r, u);
end $$;

-- every phone polls this about once a second (it also marks me as still here)
create function public.room_state(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room); v jsonb;
begin
  if r.host = u then update draw_rooms set seen_host = now() where id = r.id; else update draw_rooms set seen_guest = now() where id = r.id; end if;
  v := game.room_view(r, u);
  -- the saved copy of the drawing, for a phone that missed the live lines (only while it's being guessed or after)
  if r.drawer <> u and r.state in ('drawing', 'reveal') then v := v || jsonb_build_object('strokes', r.strokes); end if;
  return v;
end $$;

create function public.room_offer(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room); l text := game.draw_lang(u);
begin
  if r.state <> 'pick' or r.drawer <> u then raise exception 'not your turn to draw' using errcode = 'P0001'; end if;
  if r.offer is null then
    select array_agg(id order by level) into r.offer from (select distinct on (level) id, level from draw_words order by level, random()) x;
    update draw_rooms set offer = r.offer where id = r.id;
  end if;
  return (select jsonb_agg(jsonb_build_object('id', w.id, 'level', w.level, 'word', game.draw_word(w, l)) order by w.level) from draw_words w where w.id = any(r.offer));
end $$;

create function public.room_pick(p_room uuid, p_word int) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room); other uuid;
begin
  if r.state <> 'pick' or r.drawer <> u then raise exception 'not your turn to draw' using errcode = 'P0001'; end if;
  if r.offer is null or not (p_word = any(r.offer)) then raise exception 'pick one of your words' using errcode = '22023'; end if;
  update draw_rooms set state = 'drawing', word_id = p_word, offer = null, strokes = '[]', solved_ms = null,
    ends_at = now() + interval '80 seconds', updated_at = now() where id = r.id returning * into r;
  return game.room_view(r, u);
end $$;

-- the drawer saves the whole drawing about once a second (the live lines go over Realtime; this is the fallback copy)
create function public.room_strokes(p_room uuid, p_strokes jsonb) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room);
begin
  if r.state <> 'drawing' or r.drawer <> u then return r.state; end if;
  if jsonb_typeof(p_strokes) <> 'array' or jsonb_array_length(p_strokes) > 600 or pg_column_size(p_strokes) > 400000 then
    raise exception 'that drawing is too big' using errcode = '22023';
  end if;
  update draw_rooms set strokes = p_strokes where id = r.id;
  return 'ok';
end $$;

-- a guess, sent like a chat message; the right one ends the round for both
create function public.room_guess(p_room uuid, p_text text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room); w draw_words; ok boolean; t text := left(btrim(coalesce(p_text, '')), 60);
        took int; pts int;
begin
  if r.drawer = u then raise exception 'you are drawing' using errcode = 'P0001'; end if;
  if r.state <> 'drawing' then return game.room_view(r, u); end if;
  if t = '' then raise exception 'type a guess' using errcode = '22023'; end if;
  if (select count(*) from draw_room_chat where room_id = r.id and round = r.round and user_id = u) >= 60 then raise exception 'that''s a lot of guesses' using errcode = 'P0001'; end if;
  select * into w from draw_words where id = r.word_id;
  ok := game.draw_norm(t) <> '' and game.draw_norm(t) in (select game.draw_norm(x) from unnest(string_to_array(w.en || '|' || w.hi || '|' || w.ml, '|')) x);
  insert into draw_room_chat (room_id, round, user_id, body, right_one) values (r.id, r.round, u, t, ok);
  if ok then
    took := greatest(0, (extract(epoch from (now() - (r.ends_at - interval '80 seconds'))) * 1000)::int);
    pts := 10 * w.level + greatest(0, (80000 - took) / 2000);       -- faster = more: up to +40
    update draw_rooms set state = 'reveal', solved_ms = took, updated_at = now(),
      host_pts = host_pts + pts, guest_pts = guest_pts + pts where id = r.id returning * into r;
    update profiles set xp = xp + pts where id in (r.host, r.guest);
  end if;
  return game.room_view(r, u);
end $$;

-- after the word is shown: swap and go again (either phone can press it)
create function public.room_next(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room);
begin
  if r.state = 'reveal' then
    update draw_rooms set state = 'pick', round = round + 1, drawer = case when drawer = host then guest else host end,
      word_id = null, strokes = '[]', ends_at = null, solved_ms = null, updated_at = now() where id = r.id returning * into r;
  end if;
  return game.room_view(r, u);
end $$;

create function public.room_leave(p_room uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare r draw_rooms := game.room_for(p_room);
begin
  update draw_rooms set state = 'over', updated_at = now() where id = r.id;
  return 'ok';
end $$;

revoke execute on function public.room_invite(uuid), public.room_invites(), public.room_join(uuid), public.room_state(uuid), public.room_offer(uuid),
  public.room_pick(uuid, int), public.room_strokes(uuid, jsonb), public.room_guess(uuid, text), public.room_next(uuid), public.room_leave(uuid) from public, anon;
grant execute on function public.room_invite(uuid), public.room_invites(), public.room_join(uuid), public.room_state(uuid), public.room_offer(uuid),
  public.room_pick(uuid, int), public.room_strokes(uuid, jsonb), public.room_guess(uuid, text), public.room_next(uuid), public.room_leave(uuid) to authenticated;
revoke execute on function game.room_for(uuid), game.room_view(public.draw_rooms, uuid) from public, anon, authenticated;
commit;
