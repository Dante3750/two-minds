-- Batch D: word packs for Draw & Guess, letter hints in live drawing, and Hum & Guess.
begin;

-- ============================================================ word packs
alter table public.draw_words add column pack text not null default 'everyday';
alter table public.profiles add column draw_pack text check (draw_pack in ('everyday', 'food', 'animals', 'india', 'fun'));
create function public.set_draw_pack(p_pack text) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  update profiles set draw_pack = nullif(p_pack, '') where id = game.need_profile();
  return 'ok';
end $$;

-- three words (easy, medium, hard) from the drawer's pack, falling back to every word if a level runs dry
create function game.draw_pick3(u uuid, avoid int[]) returns int[] language plpgsql volatile security definer set search_path = public as $$
declare pk text := (select draw_pack from profiles where id = u); r int[];
begin
  select array_agg(id order by level) into r from (
    select distinct on (level) id, level from draw_words
    where (pk is null or pack = pk) and not (id = any(coalesce(avoid, '{}'))) order by level, random()) x;
  if coalesce(array_length(r, 1), 0) < 3 then
    select array_agg(id order by level) into r from (
      select distinct on (level) id, level from draw_words where not (id = any(coalesce(avoid, '{}'))) order by level, random()) x;
  end if;
  return r;
end $$;

create or replace function public.draw_offer(p_game uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); l text := game.draw_lang(u);
begin
  if g.state <> 'pick' or g.drawer <> u then raise exception 'not your turn to draw' using errcode = 'P0001'; end if;
  if g.offer is null then
    g.offer := game.draw_pick3(u, (select array_agg(word_id) from (select word_id from draw_turns where game_id = g.id order by id desc limit 45) t));
    update draw_games set offer = g.offer where id = g.id;
  end if;
  return (select jsonb_agg(jsonb_build_object('id', w.id, 'level', w.level, 'word', game.draw_word(w, l)) order by w.level)
          from draw_words w where w.id = any(g.offer));
end $$;

create or replace function public.room_offer(p_room uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r draw_rooms := game.room_for(p_room); l text := game.draw_lang(u);
begin
  if r.state <> 'pick' or r.drawer <> u then raise exception 'not your turn to draw' using errcode = 'P0001'; end if;
  if r.offer is null then
    r.offer := game.draw_pick3(u, null);
    update draw_rooms set offer = r.offer where id = r.id;
  end if;
  return (select jsonb_agg(jsonb_build_object('id', w.id, 'level', w.level, 'word', game.draw_word(w, l)) order by w.level) from draw_words w where w.id = any(r.offer));
end $$;

-- ============================================================ live hints: the first letter after 30s, the last one too after 55s
create or replace function game.room_view(r public.draw_rooms, u uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare other uuid := case when r.host = u then r.guest else r.host end; w draw_words; l text := game.draw_lang(u);
        left_ms int; shown int := 0; parts jsonb; hint jsonb;
begin
  if r.word_id is not null then select * into w from draw_words where id = r.word_id; end if;
  if r.state = 'drawing' then left_ms := greatest(0, (extract(epoch from (r.ends_at - now())) * 1000)::int); end if;
  if w.id is not null and r.state = 'drawing' and r.drawer <> u then
    parts := w.parts->l;
    shown := case when left_ms <= 25000 then 2 when left_ms <= 50000 then 1 else 0 end;
    select jsonb_agg(case when (shown >= 1 and i = 1) or (shown >= 2 and i = n and n > 2) then e else to_jsonb(''::text) end order by i)
      into hint from jsonb_array_elements(parts) with ordinality as x(e, i), lateral (select jsonb_array_length(parts) n) y;
  end if;
  return jsonb_build_object('id', r.id, 'state', r.state, 'round', r.round, 'i_draw', r.drawer = u, 'friend', game.player_card(other),
    'me_pts', case when r.host = u then r.host_pts else r.guest_pts end, 'friend_pts', case when r.host = u then r.guest_pts else r.host_pts end,
    'left_ms', left_ms,
    'word', case when w.id is not null and (r.drawer = u or r.state in ('reveal', 'over')) then game.draw_word(w, l) end,
    'size', case when w.id is not null then jsonb_array_length(w.parts->l) end,
    'hint', hint,
    'level', w.level, 'solved_ms', r.solved_ms,
    'friend_here', coalesce(case when r.host = u then r.seen_guest else r.seen_host end > now() - interval '20 seconds', false),
    'chat', coalesce((select jsonb_agg(jsonb_build_object('id', c.id, 'mine', c.user_id = u, 'body', case when c.right_one then null else c.body end, 'right', c.right_one) order by c.id)
                      from (select * from draw_room_chat where room_id = r.id and round = r.round order by id desc limit 40) c), '[]'));
end $$;

-- ============================================================ Hum & Guess
-- One friend hums a song (up to 15 seconds, recorded on the phone), the other hears it and picks the song from four.
create table public.hum_songs (
  id     serial primary key,
  title  text not null unique,
  film   text,                                   -- the film or the artist, shown under the title
  lang   text not null check (lang in ('en', 'hi', 'ml')),
  level  smallint not null default 1 check (level between 1 and 3)
);
create table public.hum_turns (
  id         bigserial primary key,
  from_id    uuid not null references public.profiles(id) on delete cascade,
  to_id      uuid not null references public.profiles(id) on delete cascade,
  song_id    int not null references public.hum_songs(id),
  choices    int[] not null,                      -- four songs, the right one among them
  audio      text,                                -- base64 AAC; cleared once guessed
  ms         int not null check (ms between 500 and 15500),
  picked     int,
  state      text not null default 'sent' check (state in ('sent', 'right', 'wrong')),
  created_at timestamptz not null default now(),
  guessed_at timestamptz
);
create index on public.hum_turns (to_id, state);
create index on public.hum_turns (from_id, created_at desc);
alter table public.hum_songs enable row level security;
alter table public.hum_turns enable row level security;
revoke all on public.hum_songs, public.hum_turns from anon, authenticated;

-- three songs to choose from to hum (one per level), in my language plus English
create function public.hum_offer() returns jsonb language sql volatile security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'title', title, 'film', film, 'level', level) order by level), '[]') from (
    select distinct on (level) * from hum_songs where lang in ('en', game.draw_lang(game.need_profile())) order by level, random()) x
$$;

create function public.hum_send(p_friend uuid, p_song int, p_audio text, p_ms int) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); s hum_songs; ch int[]; tid bigint;
begin
  if not game.are_friends(u, p_friend) or game.blocked(u, p_friend) then raise exception 'you can only hum for friends' using errcode = 'P0001'; end if;
  select * into s from hum_songs where id = p_song;
  if s.id is null then raise exception 'pick a song' using errcode = '22023'; end if;
  if p_audio is null or length(p_audio) < 200 or length(p_audio) > 300000 then raise exception 'that recording didn''t work, try again' using errcode = '22023'; end if;
  if (select count(*) from hum_turns where from_id = u and to_id = p_friend and state = 'sent') >= 5 then raise exception 'wait for them to guess the ones you sent' using errcode = 'P0001'; end if;
  -- three others from the same language, shuffled in with the right one
  select array_agg(id order by random()) into ch from (
    (select id from hum_songs where lang = s.lang and id <> s.id order by random() limit 3) union all select s.id) x;
  insert into hum_turns (from_id, to_id, song_id, choices, audio, ms) values (u, p_friend, s.id, ch, p_audio, p_ms) returning id into tid;
  perform game.notify(p_friend, 'hum', jsonb_build_object('key', 'h:' || tid, 'name', (select name from profiles where id = u)));
  return 'ok';
end $$;

-- hums waiting for me, plus the last few results both ways
create function public.hum_list() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'waiting', coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'from', game.player_card(t.from_id), 'ms', t.ms, 'at', t.created_at) order by t.id)
                  from hum_turns t where t.to_id = auth.uid() and t.state = 'sent' and not game.blocked(t.to_id, t.from_id)), '[]'),
    'sent', coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'to', game.player_card(t.to_id), 'title', s.title, 'state', t.state, 'at', t.created_at) order by t.id desc)
                  from (select * from hum_turns where from_id = auth.uid() order by id desc limit 10) t join hum_songs s on s.id = t.song_id), '[]'),
    'score', coalesce((select jsonb_agg(jsonb_build_object('friend', game.player_card(f), 'mine', mine, 'theirs', theirs))
                  from (select case when from_id = auth.uid() then to_id else from_id end f,
                               count(*) filter (where state = 'right' and to_id = auth.uid()) mine,
                               count(*) filter (where state = 'right' and from_id = auth.uid()) theirs
                        from hum_turns where auth.uid() in (from_id, to_id) group by 1) x), '[]'))
$$;

-- open one: the recording and the four choices
create function public.hum_open(p_turn bigint) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', t.id, 'from', game.player_card(t.from_id), 'audio', t.audio, 'ms', t.ms, 'state', t.state,
    'choices', (select jsonb_agg(jsonb_build_object('id', s.id, 'title', s.title, 'film', s.film) order by array_position(t.choices, s.id)) from hum_songs s where s.id = any(t.choices)))
  from hum_turns t where t.id = p_turn and t.to_id = auth.uid()
$$;

create function public.hum_guess(p_turn bigint, p_song int) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); t hum_turns; s hum_songs; ok boolean;
begin
  select * into t from hum_turns where id = p_turn and to_id = u for update;
  if t.id is null then raise exception 'that hum is gone' using errcode = 'P0002'; end if;
  if t.state <> 'sent' then raise exception 'you already guessed this one' using errcode = 'P0001'; end if;
  ok := p_song = t.song_id;
  update hum_turns set picked = p_song, state = case when ok then 'right' else 'wrong' end, audio = null, guessed_at = now() where id = t.id;
  if ok then update profiles set xp = xp + 15 where id in (t.from_id, t.to_id); end if;
  select * into s from hum_songs where id = t.song_id;
  perform game.notify(t.from_id, 'hum_result', jsonb_build_object('key', 'hr:' || t.id, 'name', (select name from profiles where id = u), 'right', ok));
  return jsonb_build_object('right', ok, 'title', s.title, 'film', s.film);
end $$;

insert into public.hum_songs (title, film, lang, level) values
  ('Happy Birthday to You', 'Traditional', 'en', 1), ('Twinkle Twinkle Little Star', 'Nursery rhyme', 'en', 1), ('Jingle Bells', 'Christmas song', 'en', 1),
  ('Baby Shark', 'Pinkfong', 'en', 1), ('We Will Rock You', 'Queen', 'en', 2), ('Let It Go', 'Frozen', 'en', 2), ('Shape of You', 'Ed Sheeran', 'en', 2),
  ('Despacito', 'Luis Fonsi', 'en', 2), ('Believer', 'Imagine Dragons', 'en', 3), ('Perfect', 'Ed Sheeran', 'en', 3), ('Someone Like You', 'Adele', 'en', 3),
  ('Tujhe Dekha To', 'Dilwale Dulhania Le Jayenge', 'hi', 1), ('Chaiyya Chaiyya', 'Dil Se', 'hi', 1), ('Jai Ho', 'Slumdog Millionaire', 'hi', 1),
  ('Kal Ho Naa Ho', 'Kal Ho Naa Ho', 'hi', 1), ('Tum Hi Ho', 'Aashiqui 2', 'hi', 2), ('Kesariya', 'Brahmastra', 'hi', 2), ('Lungi Dance', 'Chennai Express', 'hi', 2),
  ('Sheila Ki Jawani', 'Tees Maar Khan', 'hi', 2), ('Kajra Re', 'Bunty Aur Babli', 'hi', 2), ('Channa Mereya', 'Ae Dil Hai Mushkil', 'hi', 3),
  ('Kun Faya Kun', 'Rockstar', 'hi', 3), ('Gerua', 'Dilwale', 'hi', 3), ('Malhari', 'Bajirao Mastani', 'hi', 3), ('Apna Time Aayega', 'Gully Boy', 'hi', 3),
  ('Jimikki Kammal', 'Velipadinte Pusthakam', 'ml', 1), ('Manikya Malaraya Poovi', 'Oru Adaar Love', 'ml', 1), ('Malare', 'Premam', 'ml', 1),
  ('Kudukku', 'Love Action Drama', 'ml', 2), ('Illuminati', 'Aavesham', 'ml', 2), ('Darshana', 'Hridayam', 'ml', 2), ('Appangal Embadum', 'Ustad Hotel', 'ml', 3),
  ('Aluva Puzhayude Theerathu', 'Premam', 'ml', 3), ('Pavizha Mazha', 'Athiran', 'ml', 3);

revoke execute on function public.set_draw_pack(text), public.hum_offer(), public.hum_send(uuid, int, text, int), public.hum_list(), public.hum_open(bigint), public.hum_guess(bigint, int) from public, anon;
grant execute on function public.set_draw_pack(text), public.hum_offer(), public.hum_send(uuid, int, text, int), public.hum_list(), public.hum_open(bigint), public.hum_guess(bigint, int) to authenticated;
commit;
