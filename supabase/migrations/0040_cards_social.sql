-- Card games, more social:
--   * quick emoji reactions at the table (everyone seated sees them float up)
--   * a "nudge" for the player whose turn it is (one push, at most every 2 minutes per game)
--   * card badges: Card shark (first card-game win), High roller (10 wins), Card master (wins in 5 different games)
begin;

create table public.card_reacts (
  id      bigserial primary key,
  game_id uuid not null references public.card_games(id) on delete cascade,
  seat    int not null,
  emoji   text not null,
  at      timestamptz not null default now()
);
create index on public.card_reacts (game_id, id);
alter table public.card_reacts enable row level security;
revoke all on public.card_reacts from anon, authenticated;

create table public.card_nudges (
  game_id uuid primary key references public.card_games(id) on delete cascade,
  at      timestamptz not null default now()
);
alter table public.card_nudges enable row level security;
revoke all on public.card_nudges from anon, authenticated;

create function public.card_react(p_id uuid, p_emoji text) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g card_games;
begin
  select * into g from card_games where id = p_id and u = any(seats);
  if g.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  if p_emoji not in ('😂', '👏', '😮', '😡', '❤️', '🔥') then raise exception 'not an allowed reaction' using errcode = '22023'; end if;
  -- a little rate limit: five a minute is plenty
  if (select count(*) from card_reacts where game_id = p_id and seat = array_position(g.seats, u) - 1 and at > now() - interval '1 minute') >= 5 then return 'slow down'; end if;
  insert into card_reacts (game_id, seat, emoji) values (p_id, array_position(g.seats, u) - 1, p_emoji);
  delete from card_reacts where game_id = p_id and at < now() - interval '10 minutes';
  return 'sent';
end $$;

-- reactions after a given id (the phone remembers the last one it showed)
create function public.card_reacts(p_id uuid, p_after bigint) returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', r.id, 'seat', r.seat, 'emoji', r.emoji) order by r.id), '[]')
  from card_reacts r join card_games g on g.id = r.game_id
  where r.game_id = p_id and auth.uid() = any(g.seats) and r.id > p_after and r.at > now() - interval '1 minute'
$$;

create function public.card_nudge(p_id uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g card_games; who uuid;
begin
  select * into g from card_games where id = p_id and u = any(seats);
  if g.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  if g.status <> 'playing' or g.turn is null then return 'over'; end if;
  who := g.seats[g.turn + 1];
  if who is null or who = u then return 'no one to nudge'; end if;
  if exists (select 1 from card_nudges where game_id = p_id and at > now() - interval '2 minutes') then return 'too soon'; end if;
  insert into card_nudges (game_id, at) values (p_id, now()) on conflict (game_id) do update set at = now();
  perform game.notify(who, 'cards_nudge', jsonb_build_object('key', 'cn:' || p_id || ':' || extract(epoch from now())::bigint, 'game', g.kind,
    'name', (select name from profiles where id = u)));
  return 'nudged';
end $$;

-- card badges, given when a game ends
create function game.card_badges() returns trigger language plpgsql security definer set search_path = public as $$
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
    if wins >= 10 then b := b || 'card_win10'; end if;
    if kinds >= 5 then b := b || 'card_kinds5'; end if;
    update profiles set badges = (select array_agg(distinct x order by x) from unnest(badges || b) x) where id = u and not (badges @> b);
  end loop;
  return new;
end $$;

create trigger card_badges after update of status on public.card_games
  for each row execute function game.card_badges();

revoke execute on function public.card_react(uuid, text), public.card_reacts(uuid, bigint), public.card_nudge(uuid) from public, anon;
grant execute on function public.card_react(uuid, text), public.card_reacts(uuid, bigint), public.card_nudge(uuid) to authenticated;

commit;
