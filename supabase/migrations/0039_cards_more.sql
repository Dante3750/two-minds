-- Card games batch 2 and 3: Gin Rummy, Cheat, Go Fish, War, Speed, Hearts, Spades, 29 and Court Piece.
-- Same shared table as 0038 (hidden hands, bots in empty seats). Trick games share one engine.
begin;

-- the list of games now lives in game.card_rules(); this check only listed the first five
alter table public.card_games drop constraint if exists card_games_kind_check;

-- ============================================================ helpers
create function game.c_pts(c text) returns int language sql immutable as $$
  select case when game.c_rank(c) = 14 then 1 when game.c_rank(c) >= 11 then 10 else game.c_rank(c) end
$$;
create function game.c_minus(hand text[], take text[]) returns text[] language plpgsql immutable as $$
declare x text;
begin
  foreach x in array coalesce(take, '{}') loop hand := game.c_remove(hand, x); end loop;
  return hand;
end $$;
create function game.c_deal_all(n int, d text[], per int) returns jsonb language sql immutable as $$
  select jsonb_agg(to_jsonb(game.c_sort(d[i * per + 1:i * per + per])) order by i) from generate_series(0, n - 1) i
$$;

-- ============================================================ Gin Rummy (2 players, 10 cards): knock with 10 or less deadwood, gin with 0
-- the best way to lay out a hand: fewest deadwood points (runs need one suit in a row, ace low; sets 3-4 of a rank)
create function game.gin_best(cards text[]) returns jsonb language plpgsql immutable as $$
declare c text; rest text[]; best jsonb; cand jsonb; m text[]; r int; su text; k int; x text; sub jsonb;
begin
  if coalesce(array_length(cards, 1), 0) = 0 then return jsonb_build_object('dw', 0, 'melds', '[]'::jsonb); end if;
  -- the lowest card: either it's deadwood, or it's in a meld with others
  select y into c from unnest(cards) y order by case when game.c_rank(y) = 14 then 1 else game.c_rank(y) end, y limit 1;
  rest := game.c_remove(cards, c);
  sub := game.gin_best(rest);
  best := jsonb_build_object('dw', (sub->>'dw')::int + game.c_pts(c), 'melds', sub->'melds');
  -- sets with c
  for m in select array[c] || array_agg(y) from (select y from unnest(rest) y where left(y, 1) = left(c, 1) order by y) q having count(*) >= 2 loop
    for k in 3..least(array_length(m, 1), 4) loop
      sub := game.gin_best(game.c_minus(rest, m[2:k]));
      if (sub->>'dw')::int < (best->>'dw')::int then best := jsonb_build_object('dw', sub->'dw', 'melds', (sub->'melds') || jsonb_build_array(to_jsonb(m[1:k]))); end if;
    end loop;
    -- the other 3-card sets that leave one of the four out
    if array_length(m, 1) = 4 then
      for k in 2..3 loop
        sub := game.gin_best(game.c_minus(rest, array[m[k], m[4]]));
        if (sub->>'dw')::int < (best->>'dw')::int then best := jsonb_build_object('dw', sub->'dw', 'melds', (sub->'melds') || jsonb_build_array(to_jsonb(array[c, m[k], m[4]]))); end if;
      end loop;
    end if;
  end loop;
  -- runs starting at c (c is the lowest card, so runs go up from it)
  su := game.c_suit(c); m := array[c]; r := case when game.c_rank(c) = 14 then 1 else game.c_rank(c) end;
  loop
    r := r + 1;
    select y into x from unnest(rest) y where game.c_suit(y) = su and game.c_rank(y) = r and r <= 13 limit 1;
    exit when x is null;
    m := m || x;
    if array_length(m, 1) >= 3 then
      sub := game.gin_best(game.c_minus(rest, m[2:]));
      if (sub->>'dw')::int < (best->>'dw')::int then best := jsonb_build_object('dw', sub->'dw', 'melds', (sub->'melds') || jsonb_build_array(to_jsonb(m))); end if;
    end if;
    x := null;
  end loop;
  return best;
end $$;
create function game.cgr_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck();
begin
  return jsonb_build_object('hands', game.c_deal_all(2, d, 10), 'deck', to_jsonb(d[22:]), 'pile', jsonb_build_array(d[21]), 'drawn', false, 'log', '[]'::jsonb);
end $$;
create function game.cgr_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare h text[] := game.c_hand(g, s); d text[] := game.j_arr(g.state->'deck'); p text[] := game.j_arr(g.state->'pile'); c text; o int := 1 - s; mine jsonb; theirs jsonb; me_dw int; o_dw int;
begin
  if m->>'draw' is not null then
    if (g.state->>'drawn')::boolean then raise exception 'you already drew, now discard one' using errcode = '22023'; end if;
    if m->>'draw' = 'pile' then
      if coalesce(array_length(p, 1), 0) = 0 then raise exception 'the open pile is empty' using errcode = '22023'; end if;
      c := p[array_length(p, 1)]; p := p[1:array_length(p, 1) - 1];
    else
      if coalesce(array_length(d, 1), 2) <= 2 then
        -- deck nearly gone: no one wins this hand
        g.status := 'done'; g.turn := null;
        g.result := jsonb_build_object('winners', '[]'::jsonb, 'text', 'The deck ran out: a draw');
        return g;
      end if;
      c := d[1]; d := d[2:];
    end if;
    g.state := game.c_set_hand(g.state, s, h || c) || jsonb_build_object('deck', to_jsonb(d), 'pile', to_jsonb(coalesce(p, '{}')), 'drawn', true, 'took', c);
    g.state := game.c_log(g.state, g.names[s + 1] || case when m->>'draw' = 'pile' then ' took ' || c else ' drew from the deck' end);
    return g;
  end if;
  if not (g.state->>'drawn')::boolean then raise exception 'draw a card first' using errcode = '22023'; end if;
  c := m->>'discard';
  if c is null or not (c = any(h)) then raise exception 'discard a card from your hand' using errcode = '22023'; end if;
  h := game.c_remove(h, c);
  g.state := game.c_set_hand(g.state, s, h) || jsonb_build_object('pile', (g.state->'pile') || to_jsonb(c), 'drawn', false);
  if (m->>'knock')::boolean then
    mine := game.gin_best(h); me_dw := (mine->>'dw')::int;
    if me_dw > 10 then raise exception 'you can knock with 10 deadwood or less (you have %)', me_dw using errcode = '22023'; end if;
    theirs := game.gin_best(game.c_hand(g, o)); o_dw := (theirs->>'dw')::int;
    g.status := 'done'; g.turn := null;
    if me_dw = 0 then
      g.scores[s + 1] := 1; g.result := jsonb_build_object('winners', jsonb_build_array(s), 'text', g.names[s + 1] || ' went gin!', 'points', o_dw + 25);
    elsif o_dw <= me_dw then
      g.scores[o + 1] := 1; g.result := jsonb_build_object('winners', jsonb_build_array(o), 'text', g.names[o + 1] || ' undercut the knock', 'points', me_dw - o_dw + 25);
    else
      g.scores[s + 1] := 1; g.result := jsonb_build_object('winners', jsonb_build_array(s), 'text', g.names[s + 1] || ' knocked with ' || me_dw, 'points', o_dw - me_dw);
    end if;
    g.result := g.result || jsonb_build_object('hands', jsonb_build_array(case when s = 0 then mine else theirs end || jsonb_build_object('cards', g.state->'hands'->0),
                                                                          case when s = 1 then mine else theirs end || jsonb_build_object('cards', g.state->'hands'->1)));
    return g;
  end if;
  g.state := game.c_log(g.state, g.names[s + 1] || ' threw ' || c);
  g.turn := o;
  return g;
end $$;
create function game.cgr_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); top text := g.state->'pile'->>(jsonb_array_length(g.state->'pile') - 1); now_dw int; x text; best text; bdw int := 999; dw int;
begin
  if not (g.state->>'drawn')::boolean then
    if top is not null and (game.gin_best(h || top)->>'dw')::int < (game.gin_best(h)->>'dw')::int - game.c_pts(top) + 1 then return jsonb_build_object('draw', 'pile'); end if;
    return jsonb_build_object('draw', 'deck');
  end if;
  foreach x in array h loop
    continue when x = g.state->>'took' and g.state->>'took' = top;
    dw := (game.gin_best(game.c_remove(h, x))->>'dw')::int;
    if dw < bdw or (dw = bdw and game.c_pts(x) > game.c_pts(best)) then bdw := dw; best := x; end if;
  end loop;
  return jsonb_build_object('discard', best, 'knock', bdw <= 6);
end $$;
create function game.cgr_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('top', g.state->'pile'->(jsonb_array_length(g.state->'pile') - 1), 'deck', jsonb_array_length(g.state->'deck'), 'drawn', g.state->'drawn',
    'best', game.gin_best(game.c_hand(g, s)))
$$;

-- ============================================================ Cheat: play cards face down as the rank it's up to; the next player believes you or calls "Cheat!"
create function game.cch_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck(); st jsonb := jsonb_build_object('hands', '[]'::jsonb, 'pile', '[]'::jsonb, 'rank', 'A', 'last', null, 'log', '[]'::jsonb); i int;
begin
  for i in 0..n - 1 loop st := jsonb_set(st, '{hands}', (st->'hands') || jsonb_build_array(to_jsonb(game.c_sort(array(select d[j] from generate_series(i + 1, 52, n) j))))); end loop;
  return st;
end $$;
create function game.cch_next_rank(r text) returns text language sql immutable as $$ select substr('A23456789TJQKA', strpos('A23456789TJQK', r) + 1, 1) $$;
create function game.cch_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare h text[] := game.c_hand(g, s); last jsonb := g.state->'last'; cs text[]; liar int; lied boolean; pile text[] := game.j_arr(g.state->'pile'); who int;
begin
  if (m->>'call')::boolean then
    if last is null or last = 'null' then raise exception 'nothing to call yet' using errcode = '22023'; end if;
    liar := (last->>'s')::int;
    lied := exists (select 1 from jsonb_array_elements_text(last->'cards') c where left(c, 1) <> last->>'rank');
    who := case when lied then liar else s end;
    g.state := game.c_set_hand(g.state, who, game.c_sort(game.c_hand(g, who) || pile));
    g.state := g.state || jsonb_build_object('pile', '[]'::jsonb, 'last', null, 'shown', last);
    g.state := game.c_log(g.state, g.names[s + 1] || ' called Cheat! ' || case when lied then g.names[liar + 1] || ' was lying and picks up ' else 'It was true: ' || g.names[s + 1] || ' picks up ' end || coalesce(array_length(pile, 1), 0) || ' cards');
    -- someone who emptied their hand and wasn't caught wins
    if not lied and coalesce(array_length(game.c_hand(g, liar), 1), 0) = 0 then
      g.status := 'done'; g.turn := null; g.scores[liar + 1] := 1; g.result := jsonb_build_object('winners', jsonb_build_array(liar)); return g;
    end if;
    g.turn := s;
    return g;
  end if;
  -- playing means you believed the last play
  if last is not null and last <> 'null' and coalesce(jsonb_array_length(g.state->'hands'->((last->>'s')::int)), 0) = 0 then
    g.status := 'done'; g.turn := null; g.scores[(last->>'s')::int + 1] := 1; g.result := jsonb_build_object('winners', jsonb_build_array((last->>'s')::int)); return g;
  end if;
  cs := game.j_arr(m->'play');
  if coalesce(array_length(cs, 1), 0) not between 1 and 4 then raise exception 'play 1 to 4 cards' using errcode = '22023'; end if;
  if exists (select 1 from unnest(cs) c where not (c = any(h))) or (select count(distinct c) from unnest(cs) c) <> array_length(cs, 1) then raise exception 'play cards from your hand' using errcode = '22023'; end if;
  g.state := game.c_set_hand(g.state, s, game.c_minus(h, cs));
  g.state := g.state || jsonb_build_object('pile', to_jsonb(pile || cs), 'last', jsonb_build_object('s', s, 'cards', to_jsonb(cs), 'rank', g.state->>'rank', 'n', array_length(cs, 1)),
    'rank', game.cch_next_rank(g.state->>'rank'), 'shown', null);
  g.state := game.c_log(g.state, g.names[s + 1] || ' played ' || array_length(cs, 1) || ' × ' || replace(g.state->'last'->>'rank', 'T', '10'));
  g.turn := game.c_next(g, s);
  return g;
end $$;
create function game.cch_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); r text := g.state->>'rank'; last jsonb := g.state->'last'; mine int; cs text[];
begin
  if last is not null and last <> 'null' then
    select count(*) into mine from unnest(h) c where left(c, 1) = last->>'rank';
    if mine + (last->>'n')::int > 4 or coalesce(jsonb_array_length(g.state->'hands'->((last->>'s')::int)), 0) = 0
       or ((last->>'n')::int >= 3 and random() < 0.35) or random() < 0.08 then
      return jsonb_build_object('call', true);
    end if;
  end if;
  select array_agg(c) into cs from unnest(h) c where left(c, 1) = r;
  if cs is null then select array_agg(c) into cs from (select c from unnest(h) c order by random() limit (case when random() < 0.7 then 1 else 2 end)) q; end if;
  return jsonb_build_object('play', to_jsonb(cs[1:4]));
end $$;
create function game.cch_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('rank', g.state->'rank', 'pile', jsonb_array_length(g.state->'pile'),
    'last', case when g.state->'last' is not null and g.state->'last' <> 'null' then (g.state->'last') - 'cards' end, 'shown', g.state->'shown')
$$;

-- ============================================================ Go Fish: ask someone for a rank you hold; collect books of four
create function game.cgf_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck(); per int := case when n <= 2 then 7 else 5 end;
begin
  return jsonb_build_object('hands', game.c_deal_all(n, d, per), 'deck', to_jsonb(d[n * per + 1:]), 'books', (select jsonb_agg('[]'::jsonb) from generate_series(1, n)), 'log', '[]'::jsonb, 'asks', '[]'::jsonb);
end $$;
-- lay down any four of a kind
create function game.cgf_books(g public.card_games, s int) returns public.card_games language plpgsql as $$
declare r text; h text[] := game.c_hand(g, s);
begin
  for r in select left(c, 1) from unnest(h) c group by 1 having count(*) = 4 loop
    h := array(select c from unnest(h) c where left(c, 1) <> r);
    g.state := jsonb_set(g.state, array['books', s::text], (g.state->'books'->s) || to_jsonb(r));
    g.scores[s + 1] := g.scores[s + 1] + 1;
    g.state := game.c_log(g.state, g.names[s + 1] || ' made a book of ' || replace(r, 'T', '10') || 's');
  end loop;
  g.state := game.c_set_hand(g.state, s, h);
  return g;
end $$;
create function game.cgf_draw(g public.card_games, s int) returns public.card_games language plpgsql as $$
declare d text[] := game.j_arr(g.state->'deck');
begin
  if coalesce(array_length(d, 1), 0) = 0 then return g; end if;
  g.state := game.c_set_hand(g.state, s, game.c_sort(game.c_hand(g, s) || d[1])) || jsonb_build_object('deck', to_jsonb(d[2:]), 'fished', d[1]);
  return g;
end $$;
create function game.cgf_finish(g public.card_games, s int, again boolean) returns public.card_games language plpgsql as $$
declare n int := array_length(g.seats, 1); i int; t int;
begin
  g := game.cgf_books(g, s);
  if (select sum(x) from unnest(g.scores) x) >= 13 then
    g.status := 'done'; g.turn := null;
    g.result := jsonb_build_object('winners', (select jsonb_agg(q - 1) from generate_series(1, n) q where g.scores[q] = (select max(x) from unnest(g.scores) x)));
    return g;
  end if;
  t := case when again then s else game.c_next(g, s) end;
  -- anyone with an empty hand draws; if they can't, they're skipped
  for i in 1..n loop
    if coalesce(array_length(game.c_hand(g, t), 1), 0) = 0 then g := game.cgf_draw(g, t); end if;
    exit when coalesce(array_length(game.c_hand(g, t), 1), 0) > 0;
    t := game.c_next(g, t);
  end loop;
  g.turn := t;
  return g;
end $$;
create function game.cgf_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare h text[] := game.c_hand(g, s); r text := m->>'rank'; o int := (m->>'from')::int; theirs text[]; got text[]; drew text;
begin
  if o is null or o = s or o < 0 or o >= array_length(g.seats, 1) then raise exception 'pick who to ask' using errcode = '22023'; end if;
  if r is null or not exists (select 1 from unnest(h) c where left(c, 1) = r) then raise exception 'ask for a rank you hold' using errcode = '22023'; end if;
  theirs := game.c_hand(g, o);
  select coalesce(array_agg(c), '{}') into got from unnest(theirs) c where left(c, 1) = r;
  g.state := jsonb_set(g.state, '{asks}', (select coalesce(jsonb_agg(x), '[]') from (select x from jsonb_array_elements(g.state->'asks') x offset greatest(jsonb_array_length(g.state->'asks') - 11, 0)) y) || jsonb_build_object('s', s, 'r', r));
  if array_length(got, 1) > 0 then
    g.state := game.c_set_hand(g.state, o, game.c_minus(theirs, got));
    g.state := game.c_set_hand(g.state, s, game.c_sort(h || got));
    g.state := game.c_log(g.state, g.names[s + 1] || ' got ' || array_length(got, 1) || ' × ' || replace(r, 'T', '10') || ' from ' || g.names[o + 1]);
    return game.cgf_finish(g, s, true);
  end if;
  g := game.cgf_draw(g, s);
  drew := g.state->>'fished';
  g.state := game.c_log(g.state, g.names[o + 1] || ': "Go fish!"');
  return game.cgf_finish(g, s, drew is not null and left(drew, 1) = r);
end $$;
create function game.cgf_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare h text[] := game.c_hand(g, s); r text; o int;
begin
  select left(c, 1) into r from unnest(h) c group by 1 order by count(*) desc, random() limit 1;
  -- someone who asked for this rank lately has it
  select (x->>'s')::int into o from jsonb_array_elements(g.state->'asks') x where x->>'r' = r and (x->>'s')::int <> s order by random() limit 1;
  if o is null then select i into o from generate_series(0, array_length(g.seats, 1) - 1) i where i <> s and coalesce(jsonb_array_length(g.state->'hands'->i), 0) > 0 order by random() limit 1; end if;
  if o is null then o := game.c_next(g, s); end if;
  return jsonb_build_object('rank', r, 'from', o);
end $$;
create function game.cgf_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('books', g.state->'books', 'deck', jsonb_array_length(g.state->'deck'))
$$;

-- ============================================================ War: both flip; higher card takes both; a tie means war
create function game.cw_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck();
begin
  return jsonb_build_object('hands', jsonb_build_array(to_jsonb(d[1:26]), to_jsonb(d[27:52])), 'flips', 0, 'shown', '[]'::jsonb, 'log', '[]'::jsonb);
end $$;
create function game.cw_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare a text[] := game.c_hand(g, 0); b text[] := game.c_hand(g, 1); pot text[] := '{}'; ca text; cb text; w int; n int := 0; shown jsonb := '[]';
begin
  loop
    if coalesce(array_length(a, 1), 0) = 0 or coalesce(array_length(b, 1), 0) = 0 then exit; end if;
    ca := a[1]; cb := b[1]; a := a[2:]; b := b[2:]; pot := pot || ca || cb;
    shown := shown || jsonb_build_array(jsonb_build_array(ca, cb));
    if game.c_rank(ca) <> game.c_rank(cb) then w := case when game.c_rank(ca) > game.c_rank(cb) then 0 else 1 end; exit; end if;
    -- war: three face down each, then flip again
    pot := pot || a[1:3] || b[1:3]; a := a[4:]; b := b[4:]; n := n + 1;
  end loop;
  if w is null then w := case when coalesce(array_length(a, 1), 0) > 0 then 0 else 1 end; end if;
  select array_agg(c order by random()) into pot from unnest(pot) c;
  if w = 0 then a := a || pot; else b := b || pot; end if;
  g.state := g.state || jsonb_build_object('hands', jsonb_build_array(to_jsonb(coalesce(a, '{}')), to_jsonb(coalesce(b, '{}'))), 'shown', shown, 'won', w, 'flips', (g.state->>'flips')::int + 1);
  g.state := game.c_log(g.state, case when n > 0 then 'WAR! ' else '' end || g.names[w + 1] || ' takes ' || coalesce(array_length(pot, 1), 0));
  g.scores := array[coalesce(array_length(a, 1), 0), coalesce(array_length(b, 1), 0)];
  if g.scores[1] = 0 or g.scores[2] = 0 or (g.state->>'flips')::int >= 80 then
    g.status := 'done'; g.turn := null;
    g.result := jsonb_build_object('winners', case when g.scores[1] = g.scores[2] then '[]'::jsonb when g.scores[1] > g.scores[2] then '[0]'::jsonb else '[1]'::jsonb end,
      'text', case when (g.state->>'flips')::int >= 80 and g.scores[1] > 0 and g.scores[2] > 0 then 'Time''s up: most cards wins' else null end);
    return g;
  end if;
  g.turn := game.c_next(g, s);
  return g;
end $$;
create function game.cw_bot(g public.card_games, s int) returns jsonb language sql as $$ select '{"flip": true}'::jsonb $$;
create function game.cw_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('shown', g.state->'shown', 'won', g.state->'won', 'flips', g.state->'flips')
$$;

-- ============================================================ Speed: both play at once onto two piles, one up or down (A goes with 2 and K)
create function game.csp_deal(n int) returns jsonb language plpgsql volatile as $$
declare d text[] := game.c_deck();
begin
  return jsonb_build_object('hands', jsonb_build_array(to_jsonb(d[1:5]), to_jsonb(d[6:10])), 'stock', jsonb_build_array(to_jsonb(d[11:25]), to_jsonb(d[26:40])),
    'spare', to_jsonb(d[43:52]), 'piles', jsonb_build_array(d[41], d[42]), 'log', '[]'::jsonb, 'moves', 0);
end $$;
create function game.csp_fits(c text, top text) returns boolean language sql immutable as $$
  select abs(game.c_rank(c) - game.c_rank(top)) = 1 or abs(game.c_rank(c) - game.c_rank(top)) = 12
$$;
create function game.csp_can(g public.card_games, s int) returns boolean language sql immutable as $$
  select exists (select 1 from unnest(game.c_hand(g, s)) c, jsonb_array_elements_text(g.state->'piles') t where game.csp_fits(c, t))
$$;
-- nobody can go: flip two new cards from the spare piles (reshuffling the piles' bottoms if needed)
create function game.csp_unstick(g public.card_games) returns public.card_games language plpgsql as $$
declare sp text[] := game.j_arr(g.state->'spare'); i int := 0;
begin
  while not game.csp_can(g, 0) and not game.csp_can(g, 1) and i < 20 loop
    if coalesce(array_length(sp, 1), 0) < 2 then
      select array_agg(c order by random()) into sp from (select unnest(sp) c union all select unnest(game.j_arr(g.state->'under'))) q;
      g.state := g.state || '{"under": []}'::jsonb;
      if coalesce(array_length(sp, 1), 0) < 2 then exit; end if;
    end if;
    g.state := g.state || jsonb_build_object('under', coalesce(g.state->'under', '[]') || (g.state->'piles'), 'piles', jsonb_build_array(sp[1], sp[2]));
    sp := sp[3:]; i := i + 1;
    g.state := game.c_log(g.state, 'Nobody could go: two new cards');
  end loop;
  g.state := jsonb_set(g.state, '{spare}', to_jsonb(coalesce(sp, '{}')));
  return g;
end $$;
create function game.csp_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare c text := m->>'play'; pile int := coalesce((m->>'pile')::int, -1); h text[] := game.c_hand(g, s); st text[] := game.j_arr(g.state->'stock'->s); top text;
begin
  if c is null or not (c = any(h)) then raise exception 'play a card from your hand' using errcode = '22023'; end if;
  if pile < 0 then pile := case when game.csp_fits(c, g.state->'piles'->>0) then 0 else 1 end; end if;
  top := g.state->'piles'->>pile;
  if not game.csp_fits(c, top) then raise exception 'it has to be one up or one down' using errcode = '22023'; end if;
  h := game.c_remove(h, c);
  -- refill to 5 from your own stock
  while coalesce(array_length(h, 1), 0) < 5 and coalesce(array_length(st, 1), 0) > 0 loop h := h || st[1]; st := st[2:]; end loop;
  g.state := game.c_set_hand(g.state, s, h);
  g.state := jsonb_set(g.state, array['stock', s::text], to_jsonb(coalesce(st, '{}')));
  g.state := g.state || jsonb_build_object('under', coalesce(g.state->'under', '[]') || to_jsonb(top), 'moves', (g.state->>'moves')::int + 1, 'last', jsonb_build_object('s', s, 'pile', pile));
  g.state := jsonb_set(g.state, array['piles', pile::text], to_jsonb(c));
  g.scores[s + 1] := g.scores[s + 1] + 1;
  if coalesce(array_length(h, 1), 0) = 0 then
    g.status := 'done'; g.turn := null; g.result := jsonb_build_object('winners', jsonb_build_array(s)); return g;
  end if;
  g := game.csp_unstick(g);
  return g;
end $$;
create function game.csp_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare c text; p int;
begin
  select x, t.i - 1 into c, p from unnest(game.c_hand(g, s)) x, jsonb_array_elements_text(g.state->'piles') with ordinality t(v, i) where game.csp_fits(x, t.v) order by random() limit 1;
  if c is null then return null; end if;
  return jsonb_build_object('play', c, 'pile', p);
end $$;
create function game.csp_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('piles', g.state->'piles', 'stock', (select jsonb_agg(jsonb_array_length(x)) from jsonb_array_elements(g.state->'stock') x), 'last', g.state->'last', 'moves', g.state->'moves',
    'playable', (select coalesce(jsonb_agg(distinct c), '[]') from unnest(game.c_hand(g, s)) c, jsonb_array_elements_text(g.state->'piles') t where game.csp_fits(c, t)))
$$;

-- ============================================================ trick games: Hearts, Spades, 29, Court Piece (4 players, teams for the last three)
-- 29 ranks J 9 A 10 K Q 8 7; the rest the usual order
create function game.tt_rank(kind text, c text) returns int language sql immutable as $$
  select case when kind = 'twentynine' then case left(c, 1) when 'J' then 8 when '9' then 7 when 'A' then 6 when 'T' then 5 when 'K' then 4 when 'Q' then 3 when '8' then 2 else 1 end
         else game.c_rank(c) end
$$;
create function game.tt_points(kind text, c text) returns int language sql immutable as $$
  select case kind
    when 'hearts' then case when game.c_suit(c) = 'H' then 1 when c = 'QS' then 13 else 0 end
    when 'twentynine' then case left(c, 1) when 'J' then 3 when '9' then 2 when 'A' then 1 when 'T' then 1 else 0 end
    else 0 end
$$;
create function game.tt_team(s int) returns int language sql immutable as $$ select s % 2 $$;
create function game.tt_deal(kind text) returns jsonb language plpgsql volatile as $$
declare d text[]; st jsonb;
begin
  if kind = 'twentynine' then
    select array_agg(c order by random()) into d from unnest(game.c_deck()) c where left(c, 1) in ('7', '8', '9', 'T', 'J', 'Q', 'K', 'A');
    -- four cards each first; the other four after the bidding
    st := jsonb_build_object('hands', jsonb_build_array(to_jsonb(game.c_sort(d[1:4])), to_jsonb(game.c_sort(d[5:8])), to_jsonb(game.c_sort(d[9:12])), to_jsonb(game.c_sort(d[13:16]))),
      'rest', to_jsonb(d[17:32]), 'phase', 'bid', 'bid', 15, 'bidder', null, 'passed', '[]'::jsonb);
  elsif kind = 'courtpiece' then
    d := game.c_deck();
    -- the trump caller (seat 0) sees five cards and picks trumps
    st := jsonb_build_object('hands', jsonb_build_array(to_jsonb(game.c_sort(d[1:5])), '[]'::jsonb, '[]'::jsonb, '[]'::jsonb), 'rest', to_jsonb(d[6:52]), 'phase', 'trump');
  else
    d := game.c_deck();
    st := jsonb_build_object('hands', game.c_deal_all(4, d, 13), 'phase', case when kind = 'spades' then 'bid' else 'play' end,
      'bids', '[null, null, null, null]'::jsonb, 'trump', case when kind = 'spades' then 'S' end);
  end if;
  return st || jsonb_build_object('trick', '[]'::jsonb, 'won', '[0, 0, 0, 0]'::jsonb, 'pts', '[0, 0, 0, 0]'::jsonb, 'broken', false, 'log', '[]'::jsonb, 'tricks', 0);
end $$;
-- cards you may play now
create function game.tt_legal(kind text, st jsonb, h text[]) returns text[] language sql immutable as $$
  with led as (select case when jsonb_array_length(st->'trick') > 0 then game.c_suit(st->'trick'->0->>'c') end s)
  select coalesce(case
    when (select s from led) is not null and exists (select 1 from unnest(h) c where game.c_suit(c) = (select s from led))
      then (select array_agg(c) from unnest(h) c where game.c_suit(c) = (select s from led))
    when (select s from led) is null and kind = 'hearts' and (st->>'tricks')::int = 0 and '2C' = any(h) then array['2C']
    when (select s from led) is null and kind in ('hearts', 'spades') and not (st->>'broken')::boolean
         and exists (select 1 from unnest(h) c where game.c_suit(c) <> case when kind = 'hearts' then 'H' else 'S' end)
      then (select array_agg(c) from unnest(h) c where game.c_suit(c) <> case when kind = 'hearts' then 'H' else 'S' end)
    else h end, '{}')
$$;
create function game.tt_finish(g public.card_games) returns public.card_games language plpgsql as $$
declare k text := g.kind; pts int[]; t0 int; t1 int; shoot int; bid int; team int;
begin
  g.status := 'done'; g.turn := null;
  pts := array(select x::int from jsonb_array_elements_text(g.state->'pts') x);
  if k = 'hearts' then
    select i - 1 into shoot from generate_series(1, 4) i where pts[i] = 26;
    if shoot is not null then pts := array(select case when i - 1 = shoot then 0 else 26 end from generate_series(1, 4) i); end if;
    g.scores := pts;
    g.result := jsonb_build_object('winners', (select jsonb_agg(i - 1) from generate_series(1, 4) i where pts[i] = (select min(x) from unnest(pts) x)),
      'text', case when shoot is not null then g.names[shoot + 1] || ' shot the moon!' end);
  elsif k = 'spades' then
    -- each team: made its bid = 10 × bid + extra tricks; missed = −10 × bid
    for team in 0..1 loop
      bid := (g.state->'bids'->>team)::int + (g.state->'bids'->>(team + 2))::int;
      t0 := (g.state->'won'->>team)::int + (g.state->'won'->>(team + 2))::int;
      g.scores[team + 1] := case when t0 >= bid then 10 * bid + (t0 - bid) else -10 * bid end; g.scores[team + 3] := g.scores[team + 1];
    end loop;
    g.result := jsonb_build_object('winners', case when g.scores[1] > g.scores[2] then '[0, 2]'::jsonb when g.scores[2] > g.scores[1] then '[1, 3]'::jsonb else '[]'::jsonb end, 'teams', true);
  elsif k = 'twentynine' then
    team := game.tt_team((g.state->>'bidder')::int);
    t0 := pts[team + 1] + pts[team + 3];
    g.scores := array[pts[1] + pts[3], pts[2] + pts[4], pts[1] + pts[3], pts[2] + pts[4]];
    g.result := jsonb_build_object('winners', case when t0 >= (g.state->>'bid')::int then (case when team = 0 then '[0, 2]' else '[1, 3]' end)::jsonb else (case when team = 0 then '[1, 3]' else '[0, 2]' end)::jsonb end,
      'teams', true, 'text', g.names[(g.state->>'bidder')::int + 1] || '''s team bid ' || (g.state->>'bid') || ' and made ' || t0);
  else -- court piece: 7 hands wins
    t0 := (g.state->'won'->>0)::int + (g.state->'won'->>2)::int; t1 := (g.state->'won'->>1)::int + (g.state->'won'->>3)::int;
    g.scores := array[t0, t1, t0, t1];
    g.result := jsonb_build_object('winners', case when t0 > t1 then '[0, 2]'::jsonb else '[1, 3]'::jsonb end, 'teams', true);
  end if;
  return g;
end $$;
create function game.tt_move(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
declare k text := g.kind; st jsonb := g.state; h text[] := game.c_hand(g, s); c text := m->>'play'; trick jsonb; best jsonb; t jsonb; w int; led text; tr text; rest text[]; i int; b int;
begin
  -- ---- choosing trumps (Court Piece caller, 29 bid winner)
  if st->>'phase' = 'trump' then
    if m->>'trump' not in ('S', 'H', 'D', 'C') then raise exception 'pick a suit' using errcode = '22023'; end if;
    st := st || jsonb_build_object('trump', m->>'trump', 'phase', 'play');
    rest := game.j_arr(st->'rest');
    if k = 'courtpiece' then
      st := jsonb_set(st, '{hands,0}', to_jsonb(game.c_sort(game.c_hand(g, 0) || rest[1:8])));
      for i in 1..3 loop st := jsonb_set(st, array['hands', i::text], to_jsonb(game.c_sort(rest[9 + (i - 1) * 13:8 + i * 13]))); end loop;
    else
      for i in 0..3 loop st := jsonb_set(st, array['hands', i::text], to_jsonb(game.c_sort(game.j_arr(st->'hands'->i) || rest[i * 4 + 1:i * 4 + 4]))); end loop;
    end if;
    st := game.c_log(st - 'rest', g.names[s + 1] || ' picked trumps: ' || (m->>'trump'));
    g.state := st; g.turn := 0;
    return g;
  end if;
  -- ---- bidding
  if st->>'phase' = 'bid' then
    if k = 'spades' then
      b := (m->>'bid')::int;
      if b is null or b < 0 or b > 13 then raise exception 'bid 0 to 13' using errcode = '22023'; end if;
      st := jsonb_set(st, array['bids', s::text], to_jsonb(b));
      st := game.c_log(st, g.names[s + 1] || ' bid ' || b);
      if s = 3 then st := jsonb_set(st, '{phase}', '"play"'); g.turn := 0; else g.turn := s + 1; end if;
    else -- 29: bid higher (16 to 28) or pass; the last one standing picks trumps
      if (m->>'pass')::boolean then
        st := jsonb_set(st, '{passed}', (st->'passed') || to_jsonb(s));
        st := game.c_log(st, g.names[s + 1] || ' passed');
      else
        b := (m->>'bid')::int;
        if b is null or b <= (st->>'bid')::int or b > 28 or b < 16 then raise exception 'bid more than % (16 to 28)', st->>'bid' using errcode = '22023'; end if;
        st := st || jsonb_build_object('bid', b, 'bidder', s);
        st := game.c_log(st, g.names[s + 1] || ' bid ' || b);
      end if;
      if jsonb_array_length(st->'passed') >= 3 and (st->>'bidder' is not null or jsonb_array_length(st->'passed') = 4) then
        if st->>'bidder' is null then st := st || jsonb_build_object('bid', 16, 'bidder', 0); end if;   -- everyone passed: seat 0 must take 16
        st := jsonb_set(st, '{phase}', '"trump"'); g.turn := (st->>'bidder')::int;
      else
        g.turn := (select x from (select (s + j) % 4 x from generate_series(1, 4) j) q where not (st->'passed') @> to_jsonb(x) limit 1);
      end if;
    end if;
    g.state := st;
    return g;
  end if;
  -- ---- playing
  if c is null or not (c = any(game.tt_legal(k, st, h))) then raise exception 'you can''t play that card now' using errcode = '22023'; end if;
  st := game.c_set_hand(st, s, game.c_remove(h, c));
  if (k = 'hearts' and game.c_suit(c) = 'H') or (k = 'spades' and game.c_suit(c) = 'S') then st := jsonb_set(st, '{broken}', 'true'); end if;
  trick := (st->'trick') || jsonb_build_object('s', s, 'c', c);
  if jsonb_array_length(trick) < 4 then st := jsonb_set(st, '{trick}', trick); g.state := st; g.turn := (s + 1) % 4; return g; end if;
  best := trick->0; led := game.c_suit(best->>'c'); tr := st->>'trump';
  for t in select * from jsonb_array_elements(trick) loop
    if (game.c_suit(t->>'c') = game.c_suit(best->>'c') and game.tt_rank(k, t->>'c') > game.tt_rank(k, best->>'c'))
       or (tr is not null and game.c_suit(t->>'c') = tr and game.c_suit(best->>'c') <> tr) then best := t; end if;
  end loop;
  w := (best->>'s')::int;
  st := jsonb_set(st, array['won', w::text], to_jsonb((st->'won'->>w)::int + 1));
  st := jsonb_set(st, array['pts', w::text], to_jsonb((st->'pts'->>w)::int + (select sum(game.tt_points(k, x->>'c')) from jsonb_array_elements(trick) x)));
  st := st || jsonb_build_object('trick', '[]'::jsonb, 'last_trick', trick, 'tricks', (st->>'tricks')::int + 1);
  st := game.c_log(st, g.names[w + 1] || ' wins the hand');
  g.state := st; g.turn := w;
  if coalesce(jsonb_array_length(st->'hands'->w), 0) = 0
     or (k = 'courtpiece' and greatest((st->'won'->>0)::int + (st->'won'->>2)::int, (st->'won'->>1)::int + (st->'won'->>3)::int) >= 7) then
    g := game.tt_finish(g);
  end if;
  return g;
end $$;
create function game.tt_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
declare k text := g.kind; st jsonb := g.state; h text[] := game.c_hand(g, s); legal text[]; trick jsonb := st->'trick'; best jsonb; t jsonb; tr text := st->>'trump'; c text; win boolean; n int; partner_winning boolean := false;
begin
  if st->>'phase' = 'trump' then
    return jsonb_build_object('trump', (select game.c_suit(x) from unnest(h) x group by 1 order by count(*) desc, sum(game.tt_rank(k, x)) desc limit 1));
  end if;
  if st->>'phase' = 'bid' then
    if k = 'spades' then
      select count(*) into n from unnest(h) x where game.c_rank(x) = 14 or (game.c_rank(x) = 13 and game.c_suit(x) <> 'S') or (game.c_suit(x) = 'S' and game.c_rank(x) >= 11);
      return jsonb_build_object('bid', greatest(n, 1));
    end if;
    -- 29: strength = points in the best suit
    select coalesce(max(p), 0) into n from (select sum(game.tt_points(k, x)) + count(*) p from unnest(h) x group by game.c_suit(x)) q;
    if (st->>'bid')::int < 16 + n and (st->>'bid')::int < 19 then return jsonb_build_object('bid', (st->>'bid')::int + 1); end if;
    return jsonb_build_object('pass', true);
  end if;
  legal := game.tt_legal(k, st, h);
  if jsonb_array_length(trick) = 0 then
    -- lead: hearts plays low; the rest lead their best non-trump card
    if k = 'hearts' then select x into c from unnest(legal) x order by game.tt_rank(k, x) limit 1;
    else select x into c from unnest(legal) x order by (game.c_suit(x) = coalesce(tr, '')), game.tt_rank(k, x) desc limit 1; end if;
    return jsonb_build_object('play', c);
  end if;
  best := trick->0;
  for t in select * from jsonb_array_elements(trick) loop
    if (game.c_suit(t->>'c') = game.c_suit(best->>'c') and game.tt_rank(k, t->>'c') > game.tt_rank(k, best->>'c'))
       or (tr is not null and game.c_suit(t->>'c') = tr and game.c_suit(best->>'c') <> tr) then best := t; end if;
  end loop;
  partner_winning := k <> 'hearts' and game.tt_team((best->>'s')::int) = game.tt_team(s);
  -- which of my cards would take the trick
  if k = 'hearts' then
    -- duck: the highest card that still loses, else the lowest; if I can't follow, dump the queen or a high heart
    if game.c_suit(legal[1]) <> game.c_suit(trick->0->>'c') then
      select x into c from unnest(legal) x order by (x = 'QS') desc, (game.c_suit(x) = 'H') desc, game.c_rank(x) desc limit 1;
    else
      select x into c from unnest(legal) x where game.tt_rank(k, x) < game.tt_rank(k, best->>'c') order by game.tt_rank(k, x) desc limit 1;
      if c is null then select x into c from unnest(legal) x order by game.tt_rank(k, x) limit 1; end if;
    end if;
    return jsonb_build_object('play', c);
  end if;
  win := not partner_winning and (k <> 'spades' or (st->'won'->>s)::int + (st->'won'->>((s + 2) % 4))::int < coalesce((st->'bids'->>s)::int, 0) + coalesce((st->'bids'->>((s + 2) % 4))::int, 0) + 1);
  if win then
    select x into c from unnest(legal) x
     where (game.c_suit(x) = game.c_suit(best->>'c') and game.tt_rank(k, x) > game.tt_rank(k, best->>'c')) or (tr is not null and game.c_suit(x) = tr and game.c_suit(best->>'c') <> tr)
     order by (game.c_suit(x) = coalesce(tr, '')), game.tt_rank(k, x) limit 1;
  end if;
  if c is null then select x into c from unnest(legal) x order by (game.c_suit(x) = coalesce(tr, '')), game.tt_points(k, x), game.tt_rank(k, x) limit 1; end if;
  return jsonb_build_object('play', c);
end $$;
create function game.tt_view(g public.card_games, s int) returns jsonb language sql stable as $$
  select jsonb_build_object('phase', g.state->'phase', 'trump', g.state->'trump', 'trick', g.state->'trick', 'last_trick', g.state->'last_trick', 'won', g.state->'won',
    'pts', g.state->'pts', 'bids', g.state->'bids', 'bid', g.state->'bid', 'bidder', g.state->'bidder', 'passed', g.state->'passed', 'tricks', g.state->'tricks', 'teams', g.kind <> 'hearts',
    'playable', case when g.turn = s and g.state->>'phase' = 'play' then to_jsonb(game.tt_legal(g.kind, g.state, game.c_hand(g, s))) else '[]' end)
$$;

-- ============================================================ hook them into the shared table
create or replace function game.card_rules(kind text) returns jsonb language sql immutable as $$
  select case kind
    when 'memory'     then '{"min": 1, "max": 2, "fill": 0}'
    when 'lastcard'   then '{"min": 2, "max": 4, "fill": 2}'
    when 'gadha'      then '{"min": 3, "max": 4, "fill": 4}'
    when 'kachuful'   then '{"min": 3, "max": 4, "fill": 4}'
    when 'rummy'      then '{"min": 2, "max": 2, "fill": 2}'
    when 'gin'        then '{"min": 2, "max": 2, "fill": 2}'
    when 'cheat'      then '{"min": 2, "max": 4, "fill": 3}'
    when 'gofish'     then '{"min": 2, "max": 4, "fill": 3}'
    when 'war'        then '{"min": 2, "max": 2, "fill": 2}'
    when 'speed'      then '{"min": 2, "max": 2, "fill": 2}'
    when 'hearts'     then '{"min": 4, "max": 4, "fill": 4}'
    when 'spades'     then '{"min": 4, "max": 4, "fill": 4}'
    when 'twentynine' then '{"min": 4, "max": 4, "fill": 4}'
    when 'courtpiece' then '{"min": 4, "max": 4, "fill": 4}' end::jsonb
$$;
create or replace function game.card_apply(g public.card_games, s int, m jsonb) returns public.card_games language plpgsql as $$
begin
  return case g.kind when 'memory' then game.cm_move(g, s, m) when 'lastcard' then game.cl_move(g, s, m) when 'gadha' then game.cg_move(g, s, m)
    when 'kachuful' then game.ck_move(g, s, m) when 'rummy' then game.cr_move(g, s, m) when 'gin' then game.cgr_move(g, s, m) when 'cheat' then game.cch_move(g, s, m)
    when 'gofish' then game.cgf_move(g, s, m) when 'war' then game.cw_move(g, s, m) when 'speed' then game.csp_move(g, s, m) else game.tt_move(g, s, m) end;
end $$;
create or replace function game.card_bot(g public.card_games, s int) returns jsonb language plpgsql as $$
begin
  return case g.kind when 'memory' then game.cm_bot(g, s) when 'lastcard' then game.cl_bot(g, s) when 'gadha' then game.cg_bot(g, s)
    when 'kachuful' then game.ck_bot(g, s) when 'rummy' then game.cr_bot(g, s) when 'gin' then game.cgr_bot(g, s) when 'cheat' then game.cch_bot(g, s)
    when 'gofish' then game.cgf_bot(g, s) when 'war' then game.cw_bot(g, s) when 'speed' then game.csp_bot(g, s) else game.tt_bot(g, s) end;
end $$;
create or replace function game.card_run_bots(g public.card_games) returns public.card_games language plpgsql as $$
declare i int := 0;
begin
  if g.kind = 'speed' then return g; end if;   -- Speed bots move on the clock (card_tick), not in turns
  while g.status = 'playing' and g.seats[g.turn + 1] is null and i < 600 loop
    g := game.card_apply(g, g.turn, game.card_bot(g, g.turn)); i := i + 1;
  end loop;
  return g;
end $$;
create or replace function game.card_view(g public.card_games, u uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare s int := array_position(g.seats, u) - 1; n int := array_length(g.seats, 1);
begin
  return jsonb_build_object('id', g.id, 'kind', g.kind, 'status', g.status, 'my_seat', s, 'turn', g.turn,
    'my_turn', g.status = 'playing' and (g.turn = s or g.kind = 'speed'), 'scores', to_jsonb(g.scores), 'result', g.result,
    'players', (select jsonb_agg(jsonb_build_object('name', g.names[i], 'bot', g.seats[i] is null, 'card', case when g.seats[i] is not null then game.player_card(g.seats[i]) end,
                  'count', coalesce(jsonb_array_length(g.state->'hands'->(i - 1)), 0)) order by i) from generate_series(1, n) i),
    'hand', case when g.kind in ('memory', 'war') then '[]'::jsonb else to_jsonb(game.c_hand(g, s)) end,
    'log', g.state->'log', 'updated', g.updated_at,
    'table', case g.kind when 'memory' then game.cm_view(g, s) when 'lastcard' then game.cl_view(g, s) when 'gadha' then game.cg_view(g, s)
      when 'kachuful' then game.ck_view(g, s) when 'rummy' then game.cr_view(g, s) when 'gin' then game.cgr_view(g, s) when 'cheat' then game.cch_view(g, s)
      when 'gofish' then game.cgf_view(g, s) when 'war' then game.cw_view(g, s) when 'speed' then game.csp_view(g, s) else game.tt_view(g, s) end);
end $$;

-- the deals for the new games (card_new calls this for anything it doesn't know itself)
create function game.card_deal(kind text, n int) returns jsonb language plpgsql volatile as $$
begin
  return case kind when 'memory' then game.cm_deal(n) when 'lastcard' then game.cl_deal(n) when 'gadha' then game.cg_deal(n) when 'kachuful' then game.ck_deal(n)
    when 'rummy' then game.cr_deal(n) when 'gin' then game.cgr_deal(n) when 'cheat' then game.cch_deal(n) when 'gofish' then game.cgf_deal(n)
    when 'war' then game.cw_deal(n) when 'speed' then game.csp_deal(n) else game.tt_deal(kind) end;
end $$;
create or replace function public.card_new(p_kind text, p_friends uuid[] default '{}') returns jsonb language plpgsql volatile security definer set search_path = public as $$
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
  -- team games: a friend sits opposite you (your partner)
  if n = 4 and p_kind in ('spades', 'twentynine', 'courtpiece') and array_length(seats, 1) = 2 then
    seats := array[seats[1], null, seats[2], null]; names := array[names[1], bots[1], names[2], bots[2]];
  end if;
  while array_length(seats, 1) < n loop seats := seats || null::uuid; names := names || bots[array_length(names, 1)]; end loop;
  n := array_length(seats, 1);
  st := game.card_deal(p_kind, n);
  insert into card_games (kind, seats, names, turn, state, scores, created_by)
  values (p_kind, seats, names, 0, st, array_fill(0, array[n]), u) returning * into g;
  if p_kind = 'kachuful' then g := game.ck_round_deal(g); end if;
  if p_kind = 'gadha' then g.turn := (select i from generate_series(0, n - 1) i where 'AS' = any(game.c_hand(g, i))); end if;
  if p_kind = 'hearts' then g.turn := (select i from generate_series(0, n - 1) i where '2C' = any(game.c_hand(g, i))); end if;
  g := game.card_run_bots(g);
  g := game.card_save(g, -1);
  foreach f in array p_friends loop
    perform game.notify(f, 'cards_invite', jsonb_build_object('key', 'ci:' || g.id, 'game', p_kind, 'name', names[1]));
  end loop;
  return game.card_view(g, u);
end $$;

-- Speed: anyone can play any time, so card_move skips the turn check; card_tick lets the bot play on a clock
create or replace function public.card_move(p_id uuid, p_move jsonb) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g card_games; s int; t0 int;
begin
  select * into g from card_games where id = p_id and u = any(seats) for update;
  if g.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  if g.status <> 'playing' then raise exception 'the game is over' using errcode = 'P0001'; end if;
  s := array_position(g.seats, u) - 1;
  if g.kind <> 'speed' and g.turn <> s then raise exception 'wait for your turn' using errcode = 'P0001'; end if;
  t0 := g.turn;
  g := game.card_apply(g, s, p_move);
  g := game.card_run_bots(g);
  g := game.card_save(g, t0);
  return game.card_view(g, u);
end $$;
create function public.card_tick(p_id uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g card_games; m jsonb; i int;
begin
  select * into g from card_games where id = p_id and u = any(seats) for update;
  if g.id is null then return null; end if;
  if g.status = 'playing' and g.kind = 'speed' then
    for i in 0..1 loop
      if g.seats[i + 1] is null and g.status = 'playing' and random() < 0.75 then
        m := game.csp_bot(g, i);
        if m is not null then g := game.csp_move(g, i, m); end if;
      end if;
    end loop;
    g := game.csp_unstick(g);
    g := game.card_save(g, g.turn);
  end if;
  return game.card_view(g, u);
end $$;

revoke execute on function public.card_tick(uuid) from public, anon;
grant execute on function public.card_tick(uuid) to authenticated;
commit;
