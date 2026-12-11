-- Draw & Guess: turn-based, with friends only. You pick one of three words and draw it; your friend watches the drawing
-- replay and guesses by tapping tiles, in their own language. Get it right and you swap: they draw next, and the streak grows.
begin;

create table public.draw_words (
  id     serial primary key,
  level  smallint not null check (level between 1 and 3),
  en     text not null unique,          -- "a|b": the first is shown, the others also count as right
  hi     text not null,
  ml     text not null,
  parts  jsonb not null                 -- {"en": [...], "hi": [...], "ml": [...]}: the tiles of the shown word
);

create table public.draw_games (
  id         uuid primary key default gen_random_uuid(),
  user_a     uuid not null references public.profiles(id) on delete cascade,
  user_b     uuid not null references public.profiles(id) on delete cascade,
  drawer     uuid not null references public.profiles(id) on delete cascade,     -- whose turn it is to draw
  state      text not null default 'pick' check (state in ('pick', 'guess')),
  offer      int[],                                                              -- the three words on offer to the drawer
  streak     int not null default 0,
  best       int not null default 0,
  turns      int not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (user_a < user_b),
  unique (user_a, user_b)
);
create index on public.draw_games (user_b);

create table public.draw_turns (
  id         bigserial primary key,
  game_id    uuid not null references public.draw_games(id) on delete cascade,
  drawer     uuid not null references public.profiles(id) on delete cascade,
  guesser    uuid not null references public.profiles(id) on delete cascade,
  word_id    int not null references public.draw_words(id),
  lang       text not null default 'en',                 -- the drawer's language, for "they drew: ..."
  strokes    jsonb not null,
  tries      int not null default 0,
  result     text check (result in ('solved', 'passed', 'reported')),
  created_at timestamptz not null default now(),
  done_at    timestamptz
);
create index on public.draw_turns (game_id, id desc);

alter table public.draw_words enable row level security;
alter table public.draw_games enable row level security;
alter table public.draw_turns enable row level security;
-- no direct access at all: everything goes through the functions below (the word must stay secret from the guesser)
revoke all on public.draw_words, public.draw_games, public.draw_turns from anon, authenticated;

create function game.draw_word(w public.draw_words, l text) returns text language sql immutable as $$
  select split_part(case l when 'hi' then w.hi when 'ml' then w.ml else w.en end, '|', 1)
$$;
create function game.draw_norm(s text) returns text language sql immutable as $$
  select regexp_replace(lower(coalesce(s, '')), '[\s[:punct:]]+', '', 'g')
$$;
create function game.draw_lang(u uuid) returns text language sql stable security definer set search_path = public as $$
  select case when lang in ('hi', 'ml') then lang else 'en' end from profiles where id = u
$$;

create function game.draw_game_for(p_game uuid) returns public.draw_games language plpgsql stable security definer set search_path = public as $$
declare g draw_games; u uuid := game.need_profile();
begin
  select * into g from draw_games where id = p_game and u in (user_a, user_b);
  if g.id is null then raise exception 'game not found' using errcode = 'P0002'; end if;
  return g;
end $$;

-- what one player sees of a game (never the word, unless they drew it)
create function game.draw_card(g public.draw_games, u uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare other uuid := case when g.user_a = u then g.user_b else g.user_a end; t draw_turns; w draw_words;
begin
  select * into t from draw_turns where game_id = g.id order by id desc limit 1;
  if t.id is not null then select * into w from draw_words where id = t.word_id; end if;
  return jsonb_build_object('id', g.id, 'friend', game.player_card(other), 'state', g.state, 'streak', g.streak, 'best', g.best, 'turns', g.turns,
    'my_turn', (g.state = 'pick' and g.drawer = u) or (g.state = 'guess' and g.drawer <> u),
    'i_draw', g.drawer = u, 'updated', g.updated_at,
    -- the last finished turn, so both of you see how it went
    'last', case when t.id is not null and t.result is not null then jsonb_build_object('result', t.result, 'by_me', t.drawer = u,
              'word', game.draw_word(w, game.draw_lang(u)), 'tries', t.tries) end);
end $$;

-- start (or open) a game with a friend
create function public.draw_open(p_friend uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games;
begin
  if p_friend is null or p_friend = u then raise exception 'pick a friend' using errcode = '22023'; end if;
  if game.blocked(u, p_friend) or not game.are_friends(u, p_friend) then raise exception 'you can only draw with friends' using errcode = '42501'; end if;
  insert into draw_games (user_a, user_b, drawer) values (least(u, p_friend), greatest(u, p_friend), u)
  on conflict (user_a, user_b) do nothing;
  select * into g from draw_games where user_a = least(u, p_friend) and user_b = greatest(u, p_friend);
  return game.draw_card(g, u);
end $$;

-- my games, the ones waiting on me first
create function public.draw_list() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(c order by (c->>'my_turn')::boolean desc, c->>'updated' desc), '[]')
  from (select game.draw_card(g, auth.uid()) c from draw_games g
        where auth.uid() in (g.user_a, g.user_b) and game.are_friends(g.user_a, g.user_b)) x
$$;

-- the three words on offer (easy, medium, hard): fixed until you draw one, so no re-rolling
create function public.draw_offer(p_game uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); l text := game.draw_lang(u);
begin
  if g.state <> 'pick' or g.drawer <> u then raise exception 'not your turn to draw' using errcode = 'P0001'; end if;
  if g.offer is null then
    select array_agg(id order by level) into g.offer from (
      select distinct on (level) id, level from draw_words
      where id not in (select word_id from draw_turns where game_id = g.id order by id desc limit 45)
      order by level, random()) x;
    update draw_games set offer = g.offer where id = g.id;
  end if;
  return (select jsonb_agg(jsonb_build_object('id', w.id, 'level', w.level, 'word', game.draw_word(w, l)) order by w.level)
          from draw_words w where w.id = any(g.offer));
end $$;

-- send my drawing: strokes are [{"c": "#rrggbb", "w": width, "p": [x, y, x, y, ...]}] on a 1000 x 1000 board
create function public.draw_send(p_game uuid, p_word int, p_strokes jsonb) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); other uuid; tid bigint;
begin
  if g.state <> 'pick' or g.drawer <> u then raise exception 'not your turn to draw' using errcode = 'P0001'; end if;
  if g.offer is null or not (p_word = any(g.offer)) then raise exception 'pick one of your words' using errcode = '22023'; end if;
  if jsonb_typeof(p_strokes) <> 'array' or jsonb_array_length(p_strokes) = 0 then raise exception 'draw something first' using errcode = '22023'; end if;
  if jsonb_array_length(p_strokes) > 600 or pg_column_size(p_strokes) > 400000 then raise exception 'that drawing is too big' using errcode = '22023'; end if;
  other := case when g.user_a = u then g.user_b else g.user_a end;
  if game.blocked(u, other) then raise exception 'you can only draw with friends' using errcode = '42501'; end if;
  insert into draw_turns (game_id, drawer, guesser, word_id, lang, strokes) values (g.id, u, other, p_word, game.draw_lang(u), p_strokes) returning id into tid;
  update draw_games set state = 'guess', offer = null, updated_at = now() where id = g.id returning * into g;
  perform game.notify(other, 'drawing', jsonb_build_object('key', 'd:' || tid, 'game', g.id, 'name', (select name from profiles where id = u)));
  return game.draw_card(g, u);
end $$;

-- the drawing to guess: strokes, and tiles (the word's letters or syllables, shuffled with a few extra)
create function public.draw_turn(p_game uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); t draw_turns; w draw_words; l text := game.draw_lang(u);
        mine jsonb; extra int; tiles jsonb;
begin
  if g.state <> 'guess' or g.drawer = u then raise exception 'nothing to guess right now' using errcode = 'P0001'; end if;
  select * into t from draw_turns where game_id = g.id and result is null order by id desc limit 1;
  select * into w from draw_words where id = t.word_id;
  mine := w.parts->l;
  extra := greatest(4, 12 - jsonb_array_length(mine));
  -- the same tiles every time you open it (seeded by the turn), so re-opening doesn't hand out new hints
  perform setseed(((t.id * 7919) % 100000) / 100000.0);
  select jsonb_agg(x order by random()) into tiles from (
    select x from jsonb_array_elements_text(mine) x
    union all
    select x from (select x from draw_words d, jsonb_array_elements_text(d.parts->l) x where d.id <> w.id order by random() limit extra) f) all_tiles;
  return jsonb_build_object('turn', t.id, 'strokes', t.strokes, 'tiles', tiles, 'size', jsonb_array_length(mine), 'level', w.level,
    'tries', t.tries, 'from', game.player_card(t.drawer), 'game', game.draw_card(g, u));
end $$;

create function game.draw_swap(g public.draw_games, t public.draw_turns, p_result text) returns public.draw_games
language plpgsql volatile security definer set search_path = public as $$
begin
  update draw_turns set result = p_result, done_at = now() where id = t.id;
  update draw_games set state = 'pick', drawer = t.guesser, offer = null, turns = turns + 1, updated_at = now(),
    streak = case when p_result = 'solved' then streak + 1 when p_result = 'reported' then streak else 0 end,
    best = greatest(best, case when p_result = 'solved' then streak + 1 else 0 end)
  where id = g.id returning * into g;
  return g;
end $$;

-- guess: right → you both get XP, the streak grows, and it's your turn to draw
create function public.draw_guess(p_game uuid, p_guess text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); t draw_turns; w draw_words; ok boolean; v_xp int;
begin
  if g.state <> 'guess' or g.drawer = u then raise exception 'nothing to guess right now' using errcode = 'P0001'; end if;
  select * into t from draw_turns where game_id = g.id and result is null order by id desc limit 1 for update;
  select * into w from draw_words where id = t.word_id;
  -- any of the word's names counts, in any of the three languages: you're guessing the thing, not the spelling
  ok := game.draw_norm(p_guess) <> '' and game.draw_norm(p_guess) in (
    select game.draw_norm(x) from unnest(string_to_array(w.en || '|' || w.hi || '|' || w.ml, '|')) x);
  if not ok then
    update draw_turns set tries = tries + 1 where id = t.id;
    return jsonb_build_object('right', false, 'tries', t.tries + 1);
  end if;
  update draw_turns set tries = tries + 1 where id = t.id;
  g := game.draw_swap(g, t, 'solved');
  v_xp := 10 * w.level;
  update profiles set xp = profiles.xp + v_xp where id in (t.drawer, t.guesser);
  perform game.notify(t.drawer, 'guessed', jsonb_build_object('key', 'g:' || t.id, 'game', g.id, 'name', (select name from profiles where id = u),
    'word', game.draw_word(w, game.draw_lang(t.drawer))));
  return jsonb_build_object('right', true, 'word', game.draw_word(w, game.draw_lang(u)), 'xp', v_xp, 'game', game.draw_card(g, u));
end $$;

-- give up: see the word, the streak resets, and you draw next
create function public.draw_pass(p_game uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); t draw_turns; w draw_words;
begin
  if g.state <> 'guess' or g.drawer = u then raise exception 'nothing to guess right now' using errcode = 'P0001'; end if;
  select * into t from draw_turns where game_id = g.id and result is null order by id desc limit 1 for update;
  select * into w from draw_words where id = t.word_id;
  g := game.draw_swap(g, t, 'passed');
  return jsonb_build_object('word', game.draw_word(w, game.draw_lang(u)), 'game', game.draw_card(g, u));
end $$;

-- report a drawing: it goes to the admin inbox, you skip it without losing the streak, and you can block them too
create function public.draw_report(p_game uuid, p_block boolean default false) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g draw_games := game.draw_game_for(p_game); t draw_turns;
begin
  if g.state <> 'guess' or g.drawer = u then raise exception 'nothing to report' using errcode = 'P0001'; end if;
  select * into t from draw_turns where game_id = g.id and result is null order by id desc limit 1 for update;
  g := game.draw_swap(g, t, 'reported');
  perform public.report_player(t.drawer, 'rude', 'drawing #' || t.id, null, p_block);
  return game.draw_card(g, u);
end $$;

revoke execute on function public.draw_open(uuid), public.draw_list(), public.draw_offer(uuid), public.draw_send(uuid, int, jsonb),
  public.draw_turn(uuid), public.draw_guess(uuid, text), public.draw_pass(uuid), public.draw_report(uuid, boolean) from public, anon;
grant execute on function public.draw_open(uuid), public.draw_list(), public.draw_offer(uuid), public.draw_send(uuid, int, jsonb),
  public.draw_turn(uuid), public.draw_guess(uuid, text), public.draw_pass(uuid), public.draw_report(uuid, boolean) to authenticated;
revoke execute on function game.draw_word(public.draw_words, text), game.draw_norm(text), game.draw_lang(uuid), game.draw_game_for(uuid),
  game.draw_card(public.draw_games, uuid), game.draw_swap(public.draw_games, public.draw_turns, text) from public, anon, authenticated;
commit;
