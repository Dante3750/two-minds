-- fix: appending a badge name to the badge list needs the name typed as text
begin;

create or replace function game.card_badges() returns trigger language plpgsql security definer set search_path = public as $$
declare w int; u uuid; wins int; kinds int; b text[];
begin
  if new.status <> 'done' or old.status = 'done' or new.result is null then return new; end if;
  for w in select (jsonb_array_elements_text(coalesce(new.result->'winners', '[]')))::int loop
    u := new.seats[w + 1];
    continue when u is null;
    select count(*), count(distinct c.kind) into wins, kinds
      from card_games c, unnest(c.seats) with ordinality s(pid, i)
      where c.status = 'done' and s.pid = u and c.result->'winners' @> to_jsonb((s.i - 1)::int);
    b := array['card_win'];
    if wins >= 10 then b := b || 'card_win10'::text; end if;
    if kinds >= 5 then b := b || 'card_kinds5'::text; end if;
    update profiles set badges = (select array_agg(distinct x order by x) from unnest(badges || b) x) where id = u and not (badges @> b);
  end loop;
  return new;
end $$;

commit;
