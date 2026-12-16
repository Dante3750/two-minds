-- Card games: one shared card table, the rules for each game, and bots that fill empty seats.
-- Batch 1: Memory Pairs, Last Card, Gadha (Donkey), Kachuful (Judgement), Rummy (13 cards).
-- Every move goes through the server, which keeps each hand hidden from the others.
-- Cards are two letters: rank 23456789TJQKA + suit S H D C (e.g. "TH" = ten of hearts); "XJ" is a printed joker.
begin;

create table public.card_games (
  id         uuid primary key default gen_random_uuid(),
  kind       text not null check (kind in ('memory', 'lastcard', 'gadha', 'kachuful', 'rummy')),
  seats      uuid[] not null,                 -- null = a bot
  names      text[] not null,                 -- what each seat is called (bots get names)
  turn       int,                             -- seat index (0-based) whose move it is; null when over
  status     text not null default 'playing' check (status in ('playing', 'done')),
  state      jsonb not null,                  -- the whole table, hidden hands included (never sent as is)
  scores     int[] not null,
  result     jsonb,                           -- {"winners": [seat...], "text": "..."}
  created_by uuid not null references public.profiles(id) on delete cascade,
  hidden_for uuid[] not null default '{}',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  done_at    timestamptz
);
create index on public.card_games using gin (seats);
alter table public.card_games enable row level security;
revoke all on public.card_games from anon, authenticated;

-- ============================================================ cards
create function game.c_rank(c text) returns int language sql immutable as $$ select case when c like 'X%' then 0 else strpos('23456789TJQKA', left(c, 1)) + 1 end $$;
create function game.c_suit(c text) returns text language sql immutable as $$ select right(c, 1) $$;
create function game.c_deck(decks int default 1, jokers int default 0) returns text[] language sql volatile as $$
  select array_agg(c order by random()) from (
    select r || s c from unnest(string_to_array('2,3,4,5,6,7,8,9,T,J,Q,K,A', ',')) r, unnest(array['S', 'H', 'D', 'C']) s, generate_series(1, decks)
    union all select 'XJ' from generate_series(1, jokers)) x
$$;
create function game.j_arr(j jsonb) returns text[] language sql immutable as $$ select coalesce(array(select jsonb_array_elements_text(j)), '{}') $$;
create function game.c_remove(hand text[], c text) returns text[] language sql immutable as $$
  select coalesce(hand[1:array_position(hand, c) - 1] || hand[array_position(hand, c) + 1:], hand)
$$;
-- sort a hand for showing: by suit, then rank
create function game.c_sort(hand text[]) returns text[] language sql immutable as $$
  select coalesce(array_agg(c order by strpos('SHCDX', game.c_suit(c)), game.c_rank(c)), '{}') from unnest(hand) c
$$;
create function game.c_hand(g public.card_games, s int) returns text[] language sql immutable as $$ select game.j_arr(g.state->'hands'->s) $$;
create function game.c_set_hand(st jsonb, s int, h text[]) returns jsonb language sql immutable as $$ select jsonb_set(st, array['hands', s::text], to_jsonb(h)) $$;
create function game.c_log(st jsonb, t text) returns jsonb language sql immutable as $$
  select jsonb_set(st, '{log}', coalesce((select jsonb_agg(x) from (select x from jsonb_array_elements(coalesce(st->'log', '[]')) x offset greatest(jsonb_array_length(coalesce(st->'log', '[]')) - 7, 0)) y), '[]') || to_jsonb(t))
$$;
create function game.c_next(g public.card_games, s int) returns int language sql immutable as $$ select (s + 1) % array_length(g.seats, 1) $$;

-- ============================================================ Memory Pairs: 12 pairs face down; find a pair and go again
create function game.cm_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck(); picks text[]; ranks text[];
begin
  select array_agg(r) into ranks from (select r from (select distinct left(c, 1) r from unnest(d) c) y order by random() limit 12) x;
  -- two cards of each picked rank (red pair or black pair), shuffled onto the table
  select array_agg(c order by random()) into picks from (
    select unnest(array[r || 'H', r || 'D']) c from unnest(ranks[1:6]) r
    union all select unnest(array[r || 'S', r || 'C']) from unnest(ranks[7:12]) r) x;
  return jsonb_build_object('board', to_jsonb(picks), 'taken', jsonb_build_object(), 'seen', '{}'::jsonb, 'last', '[]'::jsonb, 'log', '[]'::jsonb, 'tries', 0);
end $$;
create function game.cm_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare a int := (m->>'a')::int; b int := (m->>'b')::int; board jsonb := g.state->'board'; ca text; cb text;
begin
  if a is null or b is null or a = b or a not between 0 and 23 or b not between 0 and 23 then raise exception 'pick two cards' using errcode = '22023'; end if;
  if g.state->'taken' ? a::text or g.state->'taken' ? b::text then raise exception 'that card is already taken' using errcode = '22023'; end if;
  ca := board->>a; cb := board->>b;
  g.state := jsonb_set(jsonb_set(g.state, '{last}', jsonb_build_array(a, b)), '{tries}', to_jsonb(coalesce((g.state->>'tries')::int, 0) + 1));
  -- everyone (bots too) remembers what was shown
  g.state := jsonb_set(g.state, '{seen}', g.state->'seen' || jsonb_build_object(a::text, ca, b::text, cb));
  if left(ca, 1) = left(cb, 1) then
    g.state := jsonb_set(g.state, '{taken}', g.state->'taken' || jsonb_build_object(a::text, s, b::text, s));
    g.scores[s + 1] := g.scores[s + 1] + 1;
    g.state := game.c_log(g.state, g.names[s + 1] || ' found a pair');
    if (select count(*) from jsonb_object_keys(g.state->'taken')) >= 24 then
      g.status := 'done'; g.turn := null;
      g.result := jsonb_build_object('winners', (select jsonb_agg(q - 1) from generate_series(1, array_length(g.scores, 1)) q where g.scores[q] = (select max(x) from unnest(g.scores) x)));
    end if;
  else
    g.turn := game.c_next(g, s);
  end if;
  return g;
end $$;
create function game.cm_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare seen jsonb := g.state->'seen'; free int[]; a int; b int;
begin
  select array_agg(i) into free from generate_series(0, 23) i where not (g.state->'taken' ? i::text);
  -- a pair it has seen? take it (it forgets now and then)
  if random() < 0.8 then
    select x.i, y.i into a, b from unnest(free) x(i), unnest(free) y(i)
    where x.i < y.i and seen ? x.i::text and seen ? y.i::text and left(seen->>x.i::text, 1) = left(seen->>y.i::text, 1) limit 1;
  end if;
  if a is null then
    select i into a from unnest(free) i where not (seen ? i::text) order by random() limit 1;
    if a is null then select i into a from unnest(free) i order by random() limit 1; end if;
    select i into b from unnest(free) i where i <> a and seen ? i::text and left(seen->>i::text, 1) = left(g.state->'board'->>a, 1) limit 1;
    if b is null then select i into b from unnest(free) i where i <> a order by (seen ? i::text), random() limit 1; end if;
  end if;
  return jsonb_build_object('a', a, 'b', b);
end $$;
create function game.cm_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('board', (select jsonb_agg(case when g.state->'taken' ? (i::text) or (g.state->'last') @> to_jsonb(i) then g.state->'board'->i else null end order by i) from generate_series(0, 23) i),
    'taken', g.state->'taken', 'last', g.state->'last', 'tries', g.state->'tries')
$$;

-- ============================================================ Last Card (crazy eights): match suit or rank; 8 = any suit, 2 = +2, J = skip, A = reverse
create function game.cl_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck(); st jsonb := jsonb_build_object('hands', '[]'::jsonb, 'log', '[]'::jsonb, 'dir', 1, 'draw2', 0); i int; top text;
begin
  for i in 0..n - 1 loop st := jsonb_set(st, '{hands}', (st->'hands') || jsonb_build_array(to_jsonb(d[i * 7 + 1:i * 7 + 7]))); end loop;
  d := d[n * 7 + 1:];
  -- the first open card is never a special one
  select c into top from unnest(d) c where left(c, 1) not in ('8', '2', 'J', 'A') limit 1;
  d := game.c_remove(d, top);
  return st || jsonb_build_object('deck', to_jsonb(d), 'pile', jsonb_build_array(top), 'suit', game.c_suit(top));
end $$;
create function game.cl_ok(st jsonb, c text) returns boolean language sql immutable as $$
  select case when (st->>'draw2')::int > 0 then left(c, 1) = '2'
    else left(c, 1) = '8' or game.c_suit(c) = st->>'suit' or left(c, 1) = left(st->'pile'->>(jsonb_array_length(st->'pile') - 1), 1) end
$$;
create function game.cl_draw(g public.card_games, s int, k int) returns public.card_games language plpgsql as $$
declare d text[] := game.j_arr(g.state->'deck'); p text[] := game.j_arr(g.state->'pile'); h text[] := game.c_hand(g, s); i int;
begin
  for i in 1..k loop
    if coalesce(array_length(d, 1), 0) = 0 then   -- reshuffle the pile (keep the top card)
      select array_agg(c order by random()) into d from unnest(p[1:array_length(p, 1) - 1]) c; p := p[array_length(p, 1):];
      if d is null then exit; end if;
    end if;
    h := h || d[1]; d := d[2:];
  end loop;
  g.state := game.c_set_hand(g.state, s, h) || jsonb_build_object('deck', to_jsonb(coalesce(d, '{}')), 'pile', to_jsonb(p));
  return g;
end $$;
create function game.cl_step(g public.card_games, s int, skip boolean) returns int language sql immutable as $$
  select ((s + (g.state->>'dir')::int * (case when skip then 2 else 1 end)) % array_length(g.seats, 1) + array_length(g.seats, 1)) % array_length(g.seats, 1)
$$;
create function game.cl_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare c text := m->>'play'; h text[] := game.c_hand(g, s); n int; skip boolean := false;
begin
  if m->>'draw' is not null then
    n := greatest((g.state->>'draw2')::int, 1);
    g := game.cl_draw(g, s, n);
    g.state := game.c_log(jsonb_set(g.state, '{draw2}', '0'), g.names[s + 1] || case when n > 1 then ' picked up ' || n else ' drew a card' end);
    g.turn := game.cl_step(g, s, false);
    return g;
  end if;
  if c is null or not (c = any(h)) then raise exception 'play a card from your hand' using errcode = '22023'; end if;
  if not game.cl_ok(g.state, c) then raise exception 'that card doesn''t match' using errcode = '22023'; end if;
  h := game.c_remove(h, c);
  g.state := game.c_set_hand(g.state, s, h);
  g.state := jsonb_set(g.state, '{pile}', (g.state->'pile') || to_jsonb(c));
  g.state := jsonb_set(g.state, '{suit}', to_jsonb(case when left(c, 1) = '8' then coalesce(nullif(m->>'suit', ''), game.c_suit(c)) else game.c_suit(c) end));
  case left(c, 1)
    when '2' then g.state := jsonb_set(g.state, '{draw2}', to_jsonb((g.state->>'draw2')::int + 2));
    when 'J' then skip := true;
    when 'A' then if array_length(g.seats, 1) = 2 then skip := true; else g.state := jsonb_set(g.state, '{dir}', to_jsonb(-(g.state->>'dir')::int)); end if;
    else null;
  end case;
  g.state := game.c_log(g.state, g.names[s + 1] || ' played ' || c);
  if coalesce(array_length(h, 1), 0) = 0 then
    g.status := 'done'; g.turn := null; g.scores[s + 1] := g.scores[s + 1] + 1;
    g.result := jsonb_build_object('winners', jsonb_build_array(s));
    return g;
  end if;
  g.turn := game.cl_step(g, s, skip);
  return g;
end $$;
create function game.cl_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); c text;
begin
  select x into c from unnest(h) x where game.cl_ok(g.state, x) order by (left(x, 1) = '8'), (left(x, 1) in ('2', 'J', 'A')) desc, game.c_rank(x) desc limit 1;
  if c is null then return jsonb_build_object('draw', true); end if;
  return jsonb_build_object('play', c, 'suit', (select game.c_suit(x) from unnest(h) x where x <> c group by 1 order by count(*) desc limit 1));
end $$;
create function game.cl_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('top', g.state->'pile'->(jsonb_array_length(g.state->'pile') - 1), 'suit', g.state->'suit', 'draw2', g.state->'draw2',
    'deck', jsonb_array_length(g.state->'deck'), 'dir', g.state->'dir',
    'playable', case when g.turn = s then (select coalesce(jsonb_agg(c), '[]') from unnest(game.c_hand(g, s)) c where game.cl_ok(g.state, c)) else '[]' end)
$$;

-- ============================================================ Gadha (Donkey): follow suit; a "thulla" (can't follow) makes the highest of the led suit pick up the trick
create function game.cg_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck(); st jsonb := jsonb_build_object('hands', '[]'::jsonb, 'log', '[]'::jsonb, 'trick', '[]'::jsonb, 'out', '[]'::jsonb); i int;
begin
  for i in 0..n - 1 loop st := jsonb_set(st, '{hands}', (st->'hands') || jsonb_build_array(to_jsonb(game.c_sort(array(select d[j] from generate_series(i + 1, 52, n) j))))); end loop;
  return st;
end $$;
create function game.cg_alive(g public.card_games) returns int[] language sql immutable as $$
  select coalesce(array_agg(i order by i), '{}') from generate_series(0, array_length(g.seats, 1) - 1) i where coalesce(array_length(game.c_hand(g, i), 1), 0) > 0
$$;
create function game.cg_next_alive(g public.card_games, s int) returns int language sql immutable as $$
  select coalesce((select i from unnest(game.cg_alive(g)) i where i > s order by i limit 1), (select i from unnest(game.cg_alive(g)) i order by i limit 1))
$$;
create function game.cg_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare c text := m->>'play'; h text[] := game.c_hand(g, s); trick jsonb := g.state->'trick'; led text; plays int; winner int; thulla boolean; alive int[]; k int; pick text[];
begin
  if c is null or not (c = any(h)) then raise exception 'play a card from your hand' using errcode = '22023'; end if;
  if jsonb_array_length(trick) > 0 then
    led := game.c_suit(trick->0->>'c');
    if game.c_suit(c) <> led and exists (select 1 from unnest(h) x where game.c_suit(x) = led) then raise exception 'you have to follow suit' using errcode = '22023'; end if;
  end if;
  if jsonb_array_length(trick) = 0 then g.state := jsonb_set(g.state, '{trick_n}', to_jsonb(coalesce(array_length(game.cg_alive(g), 1), 0))); end if;
  h := game.c_remove(h, c);
  g.state := game.c_set_hand(g.state, s, h);
  trick := trick || jsonb_build_object('s', s, 'c', c);
  led := game.c_suit(trick->0->>'c');
  thulla := game.c_suit(c) <> led;
  -- the trick ends on a thulla, or once everyone still playing has played
  plays := jsonb_array_length(trick);
  if thulla or plays >= (g.state->>'trick_n')::int then
    select (t->>'s')::int into winner from jsonb_array_elements(trick) t where game.c_suit(t->>'c') = led order by game.c_rank(t->>'c') desc limit 1;
    if thulla then
      select array_agg(t->>'c') into pick from jsonb_array_elements(trick) t;
      g.state := game.c_set_hand(g.state, winner, game.c_sort(game.c_hand(g, winner) || pick));
      g.state := game.c_log(g.state, g.names[s + 1] || ' couldn''t follow: ' || g.names[winner + 1] || ' picks up ' || jsonb_array_length(trick) || ' cards');
    else
      g.state := game.c_log(g.state, 'Trick cleared · ' || g.names[winner + 1] || ' leads');
    end if;
    g.state := jsonb_set(g.state, '{last_trick}', trick);
    g.state := jsonb_set(g.state, '{trick}', '[]');
    alive := game.cg_alive(g);
    if coalesce(array_length(alive, 1), 0) <= 1 then
      g.status := 'done'; g.turn := null;
      g.result := jsonb_build_object('winners', (select coalesce(jsonb_agg(q), '[]') from generate_series(0, array_length(g.seats, 1) - 1) q where not (q = any(coalesce(alive, '{}')))),
                                     'donkey', alive[1]);
      for k in 0..array_length(g.seats, 1) - 1 loop if not (k = any(coalesce(alive, '{}'))) then g.scores[k + 1] := g.scores[k + 1] + 1; end if; end loop;
      return g;
    end if;
    g.turn := case when winner = any(alive) then winner else game.cg_next_alive(g, winner) end;
  else
    g.state := jsonb_set(g.state, '{trick}', trick);
    g.turn := game.cg_next_alive(g, s);
  end if;
  return g;
end $$;
create function game.cg_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); trick jsonb := g.state->'trick'; led text; c text;
begin
  if jsonb_array_length(trick) = 0 then
    -- lead the suit it has most of, lowest card
    select x into c from unnest(h) x order by (select count(*) from unnest(h) y where game.c_suit(y) = game.c_suit(x)) desc, game.c_rank(x) limit 1;
  else
    led := game.c_suit(trick->0->>'c');
    select x into c from unnest(h) x where game.c_suit(x) = led order by game.c_rank(x) limit 1;          -- follow low
    if c is null then select x into c from unnest(h) x order by game.c_rank(x) desc limit 1; end if;     -- thulla with the highest
  end if;
  return jsonb_build_object('play', c);
end $$;
create function game.cg_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('trick', g.state->'trick', 'last_trick', g.state->'last_trick',
    'playable', case when g.turn = s then (select coalesce(jsonb_agg(c), '[]') from unnest(game.c_hand(g, s)) c
      where jsonb_array_length(g.state->'trick') = 0 or game.c_suit(c) = game.c_suit(g.state->'trick'->0->>'c')
         or not exists (select 1 from unnest(game.c_hand(g, s)) x where game.c_suit(x) = game.c_suit(g.state->'trick'->0->>'c'))) else '[]' end)
$$;

-- ============================================================ Kachuful (Judgement): bid how many hands you'll win, exactly
create function game.ck_round_deal(g public.card_games) returns public.card_games language plpgsql as $$
declare n int := array_length(g.seats, 1); r int := (g.state->>'round')::int; cards int := (g.state->'plan'->>r)::int; d text[] := game.c_deck(); i int;
begin
  for i in 0..n - 1 loop g.state := game.c_set_hand(g.state, i, game.c_sort(d[i * cards + 1:i * cards + cards])); end loop;
  g.state := g.state || jsonb_build_object('trump', (array['S', 'D', 'C', 'H'])[r % 4 + 1], 'bids', (select jsonb_agg(null::int) from generate_series(1, n)),
    'won', (select jsonb_agg(0) from generate_series(1, n)), 'trick', '[]'::jsonb, 'phase', 'bid', 'cards', cards);
  g.turn := (r + (g.state->>'first')::int) % n;
  return g;
end $$;
create function game.ck_deal(n int) returns jsonb language sql volatile as $$
  -- 7, 6, 5 … 1 cards (shorter games with more people)
  select jsonb_build_object('hands', (select jsonb_agg('[]'::jsonb) from generate_series(1, n)), 'log', '[]'::jsonb, 'round', 0, 'first', 0,
    'plan', (select jsonb_agg(c order by c desc) from generate_series(1, case when n >= 4 then 7 else 8 end) c))
$$;
create function game.ck_beats(c text, best text, led text, trump text) returns boolean language sql immutable as $$
  select case when game.c_suit(c) = game.c_suit(best) then game.c_rank(c) > game.c_rank(best)
              when game.c_suit(c) = trump then true else false end
$$;
create function game.ck_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare n int := array_length(g.seats, 1); h text[] := game.c_hand(g, s); c text := m->>'play'; bid int := (m->>'bid')::int; trick jsonb; led text; best jsonb; t jsonb; i int; total int; cards int := (g.state->>'cards')::int; bids jsonb;
begin
  if g.state->>'phase' = 'bid' then
    if bid is null or bid < 0 or bid > cards then raise exception 'bid between 0 and %', cards using errcode = '22023'; end if;
    bids := g.state->'bids';
    -- the last to bid can't make the total come out exact (someone has to miss)
    if (select count(*) from jsonb_array_elements(bids) b where b <> 'null') = n - 1
       and (select coalesce(sum(b::text::int), 0) from jsonb_array_elements(bids) b where b <> 'null') + bid = cards then
      raise exception 'you''re last to bid, so it can''t add up to %: pick another number', cards using errcode = '22023';
    end if;
    g.state := jsonb_set(g.state, array['bids', s::text], to_jsonb(bid));
    g.state := game.c_log(g.state, g.names[s + 1] || ' bid ' || bid);
    if (select count(*) from jsonb_array_elements(g.state->'bids') b where b <> 'null') = n then
      g.state := jsonb_set(g.state, '{phase}', '"play"');
      g.turn := ((g.state->>'round')::int + (g.state->>'first')::int) % n;
    else g.turn := game.c_next(g, s); end if;
    return g;
  end if;
  if c is null or not (c = any(h)) then raise exception 'play a card from your hand' using errcode = '22023'; end if;
  trick := g.state->'trick';
  if jsonb_array_length(trick) > 0 then
    led := game.c_suit(trick->0->>'c');
    if game.c_suit(c) <> led and exists (select 1 from unnest(h) x where game.c_suit(x) = led) then raise exception 'you have to follow suit' using errcode = '22023'; end if;
  end if;
  g.state := game.c_set_hand(g.state, s, game.c_remove(h, c));
  trick := trick || jsonb_build_object('s', s, 'c', c);
  if jsonb_array_length(trick) < n then g.state := jsonb_set(g.state, '{trick}', trick); g.turn := game.c_next(g, s); return g; end if;
  -- everyone played: who takes it
  best := trick->0; led := game.c_suit(best->>'c');
  for t in select * from jsonb_array_elements(trick) loop
    if game.ck_beats(t->>'c', best->>'c', led, g.state->>'trump') then best := t; end if;
  end loop;
  i := (best->>'s')::int;
  g.state := jsonb_set(g.state, array['won', i::text], to_jsonb((g.state->'won'->>i)::int + 1));
  g.state := jsonb_set(jsonb_set(g.state, '{last_trick}', trick), '{trick}', '[]');
  g.state := game.c_log(g.state, g.names[i + 1] || ' wins the hand');
  g.turn := i;
  if coalesce(array_length(game.c_hand(g, i), 1), 0) = 0 then
    -- round over: exact bid = 10 + bid
    for i in 0..n - 1 loop
      if (g.state->'won'->>i)::int = (g.state->'bids'->>i)::int then g.scores[i + 1] := g.scores[i + 1] + 10 + (g.state->'bids'->>i)::int; end if;
    end loop;
    g.state := game.c_log(g.state, 'Round ' || ((g.state->>'round')::int + 1) || ' done');
    g.state := jsonb_set(g.state, '{last_round}', jsonb_build_object('bids', g.state->'bids', 'won', g.state->'won'));
    if (g.state->>'round')::int + 1 >= jsonb_array_length(g.state->'plan') then
      g.status := 'done'; g.turn := null;
      g.result := jsonb_build_object('winners', (select jsonb_agg(q - 1) from generate_series(1, n) q where g.scores[q] = (select max(x) from unnest(g.scores) x)));
      return g;
    end if;
    g.state := jsonb_set(g.state, '{round}', to_jsonb((g.state->>'round')::int + 1));
    g := game.ck_round_deal(g);
  end if;
  return g;
end $$;
create function game.ck_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); tr text := g.state->>'trump'; want int; c text; trick jsonb := g.state->'trick'; led text; bid int; n int := array_length(g.seats, 1); cards int := (g.state->>'cards')::int; total int; placed int;
begin
  if g.state->>'phase' = 'bid' then
    select count(*) into bid from unnest(h) x where game.c_rank(x) >= 13 or (game.c_suit(x) = tr and game.c_rank(x) >= 11);
    bid := least(bid, cards);
    select coalesce(sum(b::text::int), 0), count(*) into total, placed from jsonb_array_elements(g.state->'bids') b where b <> 'null';
    if placed = n - 1 and total + bid = cards then bid := case when bid > 0 then bid - 1 else bid + 1 end; end if;
    return jsonb_build_object('bid', bid);
  end if;
  want := (g.state->'bids'->>s)::int - (g.state->'won'->>s)::int;
  if jsonb_array_length(trick) > 0 then
    led := game.c_suit(trick->0->>'c');
    if want > 0 then select x into c from unnest(h) x where game.c_suit(x) = led order by game.c_rank(x) desc limit 1;
    else select x into c from unnest(h) x where game.c_suit(x) = led order by game.c_rank(x) limit 1; end if;
    if c is null then
      if want > 0 then select x into c from unnest(h) x where game.c_suit(x) = tr order by game.c_rank(x) limit 1; end if;
      if c is null then select x into c from unnest(h) x where game.c_suit(x) <> tr order by game.c_rank(x) limit 1; end if;
      if c is null then select x into c from unnest(h) x order by game.c_rank(x) limit 1; end if;
    end if;
  else
    if want > 0 then select x into c from unnest(h) x order by game.c_rank(x) desc limit 1;
    else select x into c from unnest(h) x where game.c_suit(x) <> tr order by game.c_rank(x) limit 1; end if;
    if c is null then select x into c from unnest(h) x order by game.c_rank(x) limit 1; end if;
  end if;
  return jsonb_build_object('play', c);
end $$;
create function game.ck_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('phase', g.state->'phase', 'trump', g.state->'trump', 'bids', g.state->'bids', 'won', g.state->'won', 'trick', g.state->'trick',
    'last_trick', g.state->'last_trick', 'round', (g.state->>'round')::int + 1, 'rounds', jsonb_array_length(g.state->'plan'), 'cards', g.state->'cards', 'last_round', g.state->'last_round',
    'banned_bid', case when g.turn = s and g.state->>'phase' = 'bid' and (select count(*) from jsonb_array_elements(g.state->'bids') b where b <> 'null') = array_length(g.seats, 1) - 1
      then to_jsonb((g.state->>'cards')::int - (select coalesce(sum(b::text::int), 0) from jsonb_array_elements(g.state->'bids') b where b <> 'null')) end,
    'playable', case when g.turn = s and g.state->>'phase' = 'play' then (select coalesce(jsonb_agg(c), '[]') from unnest(game.c_hand(g, s)) c
      where jsonb_array_length(g.state->'trick') = 0 or game.c_suit(c) = game.c_suit(g.state->'trick'->0->>'c')
         or not exists (select 1 from unnest(game.c_hand(g, s)) x where game.c_suit(x) = game.c_suit(g.state->'trick'->0->>'c'))) else '[]' end)
$$;

-- ============================================================ Rummy (13 cards, 2 players): draw, discard; declare with 2+ sequences (1 pure) and the rest in sets
create function game.cr_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck(1, 2); st jsonb := jsonb_build_object('hands', '[]'::jsonb, 'log', '[]'::jsonb, 'drawn', false); i int; wild text;
begin
  for i in 0..n - 1 loop st := jsonb_set(st, '{hands}', (st->'hands') || jsonb_build_array(to_jsonb(game.c_sort(d[i * 13 + 1:i * 13 + 13])))); end loop;
  d := d[n * 13 + 1:];
  -- the cut joker: every card of this rank is a joker too
  select c into wild from unnest(d) c where c <> 'XJ' limit 1; d := game.c_remove(d, wild);
  return st || jsonb_build_object('deck', to_jsonb(d[2:]), 'pile', jsonb_build_array(d[1]), 'wild', left(wild, 1), 'wild_card', wild);
end $$;
create function game.cr_joker(c text, wild text) returns boolean language sql immutable as $$ select c = 'XJ' or left(c, 1) = wild $$;
-- a run of one suit, jokers filling gaps; A can be low (A-2-3) or high (Q-K-A)
create function game.cr_seq(cs text[], wild text, pure boolean) returns boolean language plpgsql immutable as $$
declare real text[]; jk int; suit text; rs int[]; lo int; hi int; ace_low int[];
begin
  if coalesce(array_length(cs, 1), 0) < 3 then return false; end if;
  if pure then real := cs; jk := 0;
  else select coalesce(array_agg(c), '{}') into real from unnest(cs) c where not game.cr_joker(c, wild); jk := array_length(cs, 1) - coalesce(array_length(real, 1), 0); end if;
  if coalesce(array_length(real, 1), 0) = 0 then return not pure; end if;
  if exists (select 1 from unnest(real) c where c = 'XJ') then return false; end if;
  if (select count(distinct game.c_suit(c)) from unnest(real) c) <> 1 then return false; end if;
  select array_agg(game.c_rank(c) order by game.c_rank(c)) into rs from unnest(real) c;
  if (select count(distinct x) from unnest(rs) x) <> array_length(rs, 1) then return false; end if;
  -- gaps (high ace) or with ace as 1
  if rs[array_length(rs, 1)] - rs[1] + 1 - array_length(rs, 1) <= jk then return true; end if;
  if 14 = any(rs) then
    select array_agg(case when x = 14 then 1 else x end order by case when x = 14 then 1 else x end) into ace_low from unnest(rs) x;
    if ace_low[array_length(ace_low, 1)] - ace_low[1] + 1 - array_length(ace_low, 1) <= jk then return true; end if;
  end if;
  return false;
end $$;
create function game.cr_set(cs text[], wild text) returns boolean language sql immutable as $$
  with r as (select c from unnest(cs) c where not game.cr_joker(c, wild))
  select coalesce(array_length(cs, 1), 0) between 3 and 4 and (select count(distinct left(c, 1)) from r) <= 1
     and (select count(*) from r) = (select count(distinct game.c_suit(c)) from r)
$$;
create function game.cr_points(cs text[], wild text) returns int language sql immutable as $$
  select coalesce(sum(case when game.cr_joker(c, wild) then 0 when game.c_rank(c) >= 11 then 10 else game.c_rank(c) end), 0)::int from unnest(cs) c
$$;
-- is this split into groups a valid declaration?
create function game.cr_valid(groups jsonb, hand text[], wild text) returns text language plpgsql immutable as $$
declare gr jsonb; cs text[]; all_cards text[] := '{}'; pure int := 0; seqs int := 0;
begin
  for gr in select * from jsonb_array_elements(groups) loop
    cs := game.j_arr(gr); all_cards := all_cards || cs;
    if game.cr_seq(cs, wild, true) then pure := pure + 1; seqs := seqs + 1;
    elsif game.cr_seq(cs, wild, false) then seqs := seqs + 1;
    elsif not game.cr_set(cs, wild) then return 'not a sequence or a set: ' || array_to_string(cs, ' '); end if;
  end loop;
  if (select array_agg(c order by c) from unnest(all_cards) c) is distinct from (select array_agg(c order by c) from unnest(hand) c) then return 'use all 13 cards, each once'; end if;
  if pure < 1 then return 'you need at least one pure sequence (no jokers)'; end if;
  if seqs < 2 then return 'you need at least two sequences'; end if;
  return null;
end $$;
create function game.cr_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare h text[] := game.c_hand(g, s); d text[] := game.j_arr(g.state->'deck'); p text[] := game.j_arr(g.state->'pile'); c text; why text; o int := 1 - s; pts int;
begin
  if m->>'draw' is not null then
    if (g.state->>'drawn')::boolean then raise exception 'you already drew, now discard one' using errcode = '22023'; end if;
    if m->>'draw' = 'pile' then
      if coalesce(array_length(p, 1), 0) = 0 then raise exception 'the open pile is empty' using errcode = '22023'; end if;
      if game.cr_joker(p[array_length(p, 1)], g.state->>'wild') and coalesce(array_length(d, 1), 0) > 0 then raise exception 'you can''t pick a joker from the open pile' using errcode = '22023'; end if;
      c := p[array_length(p, 1)]; p := p[1:array_length(p, 1) - 1];
    else
      if coalesce(array_length(d, 1), 0) = 0 then select array_agg(x order by random()) into d from unnest(p[1:array_length(p, 1) - 1]) x; p := p[array_length(p, 1):]; end if;
      c := d[1]; d := d[2:];
    end if;
    g.state := game.c_set_hand(g.state, s, h || c) || jsonb_build_object('deck', to_jsonb(coalesce(d, '{}')), 'pile', to_jsonb(coalesce(p, '{}')), 'drawn', true, 'took', c);
    g.state := game.c_log(g.state, g.names[s + 1] || case when m->>'draw' = 'pile' then ' took ' || c || ' from the open pile' else ' drew from the deck' end);
    return g;
  end if;
  if not (g.state->>'drawn')::boolean then raise exception 'draw a card first' using errcode = '22023'; end if;
  c := m->>'discard';
  if c is null or not (c = any(h)) then raise exception 'discard a card from your hand' using errcode = '22023'; end if;
  h := game.c_remove(h, c);
  if m ? 'declare' then
    why := game.cr_valid(m->'declare', h, g.state->>'wild');
    if why is not null then
      -- a wrong show: 80 points and the game goes to the other player
      g.status := 'done'; g.turn := null; g.scores[o + 1] := g.scores[o + 1] + 1;
      g.result := jsonb_build_object('winners', jsonb_build_array(o), 'text', g.names[s + 1] || ' declared wrong (' || why || ')', 'points', 80, 'groups', m->'declare');
      g.state := game.c_set_hand(g.state, s, h);
      return g;
    end if;
    pts := least(80, game.cr_points(game.c_hand(g, o), g.state->>'wild'));
    g.status := 'done'; g.turn := null; g.scores[s + 1] := g.scores[s + 1] + 1;
    g.result := jsonb_build_object('winners', jsonb_build_array(s), 'text', g.names[s + 1] || ' declared!', 'points', pts, 'groups', m->'declare', 'their_hand', to_jsonb(game.c_hand(g, o)));
    g.state := game.c_set_hand(g.state, s, h);
    return g;
  end if;
  g.state := game.c_set_hand(g.state, s, h) || jsonb_build_object('pile', (g.state->'pile') || to_jsonb(c), 'drawn', false);
  g.state := game.c_log(g.state, g.names[s + 1] || ' threw ' || c);
  g.turn := o;
  return g;
end $$;
-- the bot: takes the open card if it fits something, throws its most useless high card, and declares when it can
create function game.cr_useful(c text, h text[], wild text) returns int language sql immutable as $$
  select case when game.cr_joker(c, wild) then 10 else
    (select count(*) from unnest(h) x where x <> c and (left(x, 1) = left(c, 1) or (game.c_suit(x) = game.c_suit(c) and abs(game.c_rank(x) - game.c_rank(c)) <= 2)))::int end
$$;
create function game.cr_bot_groups(h text[], wild text) returns jsonb language plpgsql immutable as $$
-- greedy: longest runs of one suit, then sets, then jokers fill near-groups; returns the groups only if they make a valid hand
declare cards text[]; jk text[]; groups jsonb := '[]'; su text; rs int[]; i int; st int; best_s int; best_l int; run text[]; x text; r text; k int;
begin
  select coalesce(array_agg(c), '{}') into jk from unnest(h) c where game.cr_joker(c, wild);
  select coalesce(array_agg(c), '{}') into cards from unnest(h) c where not game.cr_joker(c, wild);
  foreach su in array array['S', 'H', 'D', 'C'] loop
    loop
      select coalesce(array_agg(distinct game.c_rank(c) order by game.c_rank(c)), '{}') into rs from unnest(cards) c where game.c_suit(c) = su;
      if 14 = any(rs) then rs := array[1] || rs; end if;
      best_l := 0; i := 1;
      while i <= coalesce(array_length(rs, 1), 0) loop
        st := i;
        while i < array_length(rs, 1) and rs[i + 1] = rs[i] + 1 loop i := i + 1; end loop;
        if i - st + 1 > best_l then best_l := i - st + 1; best_s := st; end if;
        i := i + 1;
      end loop;
      exit when best_l < 3;
      run := '{}';
      for i in best_s..best_s + best_l - 1 loop
        select c into x from unnest(cards) c where game.c_suit(c) = su and game.c_rank(c) = case when rs[i] = 1 then 14 else rs[i] end limit 1;
        run := run || x; cards := game.c_remove(cards, x);
      end loop;
      groups := groups || jsonb_build_array(to_jsonb(run));
    end loop;
  end loop;
  for r in select left(c, 1) from unnest(cards) c group by 1 having count(distinct game.c_suit(c)) >= 3 loop
    select array_agg(c) into run from (select distinct on (game.c_suit(c)) c from unnest(cards) c where left(c, 1) = r) q;
    run := run[1:4];
    groups := groups || jsonb_build_array(to_jsonb(run));
    foreach x in array run loop cards := game.c_remove(cards, x); end loop;
  end loop;
  -- jokers turn pairs and near-runs into groups
  while coalesce(array_length(cards, 1), 0) > 0 and coalesce(array_length(jk, 1), 0) > 0 loop
    x := cards[1];
    select coalesce(array_agg(c), '{}') into run from unnest(cards) c where c <> x and (left(c, 1) = left(x, 1) or (game.c_suit(c) = game.c_suit(x) and abs(game.c_rank(c) - game.c_rank(x)) <= 2));
    k := least(coalesce(array_length(run, 1), 0), 1);
    if k + 1 + array_length(jk, 1) < 3 then exit; end if;
    run := array[x] || run[1:k] || jk[1:3 - 1 - k];
    if not (game.cr_seq(run, wild, false) or game.cr_set(run, wild)) then exit; end if;
    groups := groups || jsonb_build_array(to_jsonb(run));
    foreach r in array run loop cards := game.c_remove(cards, r); jk := game.c_remove(jk, r); end loop;
  end loop;
  if coalesce(array_length(jk, 1), 0) > 0 and jsonb_array_length(groups) > 0 and coalesce(array_length(cards, 1), 0) = 0 then
    groups := jsonb_set(groups, array[(jsonb_array_length(groups) - 1)::text], (groups->(jsonb_array_length(groups) - 1)) || to_jsonb(jk));
    jk := '{}';
  end if;
  if coalesce(array_length(cards, 1), 0) > 0 or coalesce(array_length(jk, 1), 0) > 0 then return null; end if;
  if game.cr_valid(groups, h, wild) is not null then return null; end if;
  return groups;
end $$;
create function game.cr_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); wild text := g.state->>'wild'; top text := g.state->'pile'->>(jsonb_array_length(g.state->'pile') - 1); c text; x text; gr jsonb;
begin
  if not (g.state->>'drawn')::boolean then
    if top is not null and not game.cr_joker(top, wild) and game.cr_useful(top, h, wild) >= 2 then return jsonb_build_object('draw', 'pile'); end if;
    return jsonb_build_object('draw', 'deck');
  end if;
  -- try every discard: declare if one leaves a winning hand
  foreach x in array h loop
    gr := game.cr_bot_groups(game.c_remove(h, x), wild);
    if gr is not null then return jsonb_build_object('discard', x, 'declare', gr); end if;
  end loop;
  select y into c from unnest(h) y where not game.cr_joker(y, wild) and y <> coalesce(g.state->>'took', '')
    order by game.cr_useful(y, h, wild), game.c_rank(y) desc limit 1;
  return jsonb_build_object('discard', coalesce(c, h[1]));
end $$;
create function game.cr_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('top', g.state->'pile'->(jsonb_array_length(g.state->'pile') - 1), 'deck', jsonb_array_length(g.state->'deck'),
    'wild', g.state->'wild', 'wild_card', g.state->'wild_card', 'drawn', g.state->'drawn')
$$;

-- ============================================================ the shared table
create function game.card_rules(kind text) returns jsonb language sql immutable as $$
  select case kind
    when 'memory'   then '{"min": 1, "max": 2, "fill": 0}'
    when 'lastcard' then '{"min": 2, "max": 4, "fill": 2}'
    when 'gadha'    then '{"min": 3, "max": 4, "fill": 4}'
    when 'kachuful' then '{"min": 3, "max": 4, "fill": 4}'
    when 'rummy'    then '{"min": 2, "max": 2, "fill": 2}' end::jsonb
$$;
create function game.card_apply(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
begin
  return case g.kind when 'memory' then game.cm_move(g, s, m) when 'lastcard' then game.cl_move(g, s, m) when 'gadha' then game.cg_move(g, s, m)
                     when 'kachuful' then game.ck_move(g, s, m) else game.cr_move(g, s, m) end;
end $$;
create function game.card_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
begin
  return case g.kind when 'memory' then game.cm_bot(g, s) when 'lastcard' then game.cl_bot(g, s) when 'gadha' then game.cg_bot(g, s)
                     when 'kachuful' then game.ck_bot(g, s) else game.cr_bot(g, s) end;
end $$;
-- bots play until it's a person's turn (or the game ends)
create function game.card_run_bots(g public.card_games) returns public.card_games language plpgsql as $$
declare i int := 0;
begin
  while g.status = 'playing' and g.seats[g.turn + 1] is null and i < 400 loop
    g := game.card_apply(g, g.turn, game.card_bot(g, g.turn)); i := i + 1;
  end loop;
  return g;
end $$;
create function game.card_save(g public.card_games, before_turn int) returns public.card_games language plpgsql as $$
declare who uuid;
begin
  update card_games set state = g.state, turn = g.turn, status = g.status, scores = g.scores, result = g.result, updated_at = now(),
    done_at = case when g.status = 'done' then now() end where id = g.id;
  if g.status = 'done' then
    -- XP: 10 for taking part, 20 more for winning
    update profiles p set xp = xp + 10 + case when (g.result->'winners') @> to_jsonb(array_position(g.seats, p.id) - 1) then 20 else 0 end where p.id = any(g.seats);
    foreach who in array array(select x from unnest(g.seats) x where x is not null and x <> auth.uid()) loop
      perform game.notify(who, 'cards_done', jsonb_build_object('key', 'cd:' || g.id, 'game', g.kind, 'name', (select name from profiles where id = auth.uid())));
    end loop;
  elsif g.turn is distinct from before_turn and g.seats[g.turn + 1] is not null and g.seats[g.turn + 1] <> auth.uid() then
    perform game.notify(g.seats[g.turn + 1], 'cards_turn', jsonb_build_object('key', 'ct:' || g.id || ':' || md5(g.state::text), 'game', g.kind, 'name', (select name from profiles where id = auth.uid())));
  end if;
  return g;
end $$;

create function game.card_view(g public.card_games, u uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare s int := array_position(g.seats, u) - 1; n int := array_length(g.seats, 1);
begin
  return jsonb_build_object('id', g.id, 'kind', g.kind, 'status', g.status, 'my_seat', s, 'turn', g.turn, 'my_turn', g.turn = s, 'scores', to_jsonb(g.scores), 'result', g.result,
    'players', (select jsonb_agg(jsonb_build_object('name', g.names[i], 'bot', g.seats[i] is null, 'card', case when g.seats[i] is not null then game.player_card(g.seats[i]) end,
                  'count', coalesce(jsonb_array_length(g.state->'hands'->(i - 1)), 0)) order by i) from generate_series(1, n) i),
    'hand', case when g.kind = 'memory' then '[]'::jsonb else to_jsonb(game.c_hand(g, s)) end,
    'log', g.state->'log', 'updated', g.updated_at,
    'table', case g.kind when 'memory' then game.cm_view(g, s) when 'lastcard' then game.cl_view(g, s) when 'gadha' then game.cg_view(g, s)
                         when 'kachuful' then game.ck_view(g, s) else game.cr_view(g, s) end);
end $$;

-- ============================================================ what the app calls
-- start a game: you, the friends you picked, and bots for the empty seats
create function public.card_new(p_kind text, p_friends uuid[] default '{}') returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r jsonb := game.card_rules(p_kind); f uuid; seats uuid[]; names text[]; n int; bots text[] := array['Asha (bot)', 'Ravi (bot)', 'Meera (bot)', 'Kabir (bot)']; g card_games; st jsonb;
begin
  if r is null then raise exception 'unknown game' using errcode = '22023'; end if;
  if game.is_off('cards') then raise exception 'Card games are resting for a bit' using errcode = 'P0001'; end if;
  p_friends := coalesce(p_friends, '{}');
  if coalesce(array_length(p_friends, 1), 0) + 1 > (r->>'max')::int then raise exception 'up to % players', (r->>'max') using errcode = '22023'; end if;
  foreach f in array p_friends loop
    if not game.are_friends(u, f) or game.blocked(u, f) then raise exception 'you can only play with friends' using errcode = 'P0001'; end if;
  end loop;
  seats := array[u] || p_friends;
  names := array[(select name from profiles where id = u)] || array(select (select name from profiles where id = x) from unnest(p_friends) x);
  n := greatest(array_length(seats, 1), (r->>'min')::int, case when array_length(seats, 1) = 1 then (r->>'fill')::int else (r->>'min')::int end);
  while array_length(seats, 1) < n loop seats := seats || null::uuid; names := names || bots[array_length(names, 1)]; end loop;
  n := array_length(seats, 1);
  st := case p_kind when 'memory' then game.cm_deal(n) when 'lastcard' then game.cl_deal(n) when 'gadha' then game.cg_deal(n)
                    when 'kachuful' then game.ck_deal(n) else game.cr_deal(n) end;
  insert into card_games (kind, seats, names, turn, state, scores, created_by)
  values (p_kind, seats, names, 0, st, array_fill(0, array[n]), u) returning * into g;
  if p_kind = 'kachuful' then g := game.ck_round_deal(g); end if;
  if p_kind = 'gadha' then  -- whoever holds the ace of spades starts
    g.turn := (select i from generate_series(0, n - 1) i where 'AS' = any(game.c_hand(g, i)));
  end if;
  g := game.card_run_bots(g);
  g := game.card_save(g, -1);
  foreach f in array p_friends loop
    perform game.notify(f, 'cards_invite', jsonb_build_object('key', 'ci:' || g.id, 'game', p_kind, 'name', names[1]));
  end loop;
  return game.card_view(g, u);
end $$;

create function public.card_state(p_id uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select game.card_view(g, auth.uid()) from card_games g where g.id = p_id and auth.uid() = any(g.seats)
$$;

create function public.card_move(p_id uuid, p_move jsonb) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g card_games; s int; t0 int;
begin
  select * into g from card_games where id = p_id and u = any(seats) for update;
  if g.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  if g.status <> 'playing' then raise exception 'the game is over' using errcode = 'P0001'; end if;
  s := array_position(g.seats, u) - 1;
  if g.turn <> s then raise exception 'wait for your turn' using errcode = 'P0001'; end if;
  t0 := g.turn;
  g := game.card_apply(g, s, p_move);
  g := game.card_run_bots(g);
  g := game.card_save(g, t0);
  return game.card_view(g, u);
end $$;

-- leave: a bot takes your seat (the game carries on for the others), and it leaves your list
create function public.card_leave(p_id uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g card_games; s int;
begin
  select * into g from card_games where id = p_id and u = any(seats) for update;
  if g.id is null then return 'ok'; end if;
  s := array_position(g.seats, u) - 1;
  g.seats[s + 1] := null; g.names[s + 1] := g.names[s + 1] || ' (bot)';
  update card_games set seats = g.seats, names = g.names, hidden_for = array_append(hidden_for, u) where id = g.id;
  if g.status = 'playing' then
    if not exists (select 1 from unnest(g.seats) x where x is not null) then
      update card_games set status = 'done', turn = null, done_at = now() where id = g.id;
    else
      g := game.card_run_bots(g); g := game.card_save(g, s);
    end if;
  end if;
  return 'ok';
end $$;

create function public.card_list() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', g.id, 'kind', g.kind, 'status', g.status, 'my_turn', g.turn = array_position(g.seats, auth.uid()) - 1,
      'players', to_jsonb(g.names), 'won', (g.result->'winners') @> to_jsonb(array_position(g.seats, auth.uid()) - 1), 'updated', g.updated_at)
      order by (g.status = 'playing' and g.turn = array_position(g.seats, auth.uid()) - 1) desc, g.updated_at desc), '[]')
  from (select * from card_games where auth.uid() = any(seats) and not (auth.uid() = any(hidden_for)) and (status = 'playing' or done_at > now() - interval '7 days')
        order by updated_at desc limit 30) g
$$;

-- the daily goal counts card games (one per game you moved in today)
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
  + (select count(*) from card_games where u = any(seats) and status = 'done' and (done_at at time zone 'Asia/Kolkata')::date = d)
  )::int
$$;

revoke execute on function public.card_new(text, uuid[]), public.card_state(uuid), public.card_move(uuid, jsonb), public.card_leave(uuid), public.card_list() from public, anon;
grant execute on function public.card_new(text, uuid[]), public.card_state(uuid), public.card_move(uuid, jsonb), public.card_leave(uuid), public.card_list() to authenticated;
commit;
