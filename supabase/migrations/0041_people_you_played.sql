-- "People you've played": real players you met in matches or card games who aren't your friends yet
-- (no bots, no one blocked either way, no pending requests), newest first.
begin;

create function public.suggested_friends() returns jsonb language sql stable security definer set search_path = public as $$
  with me as (select auth.uid() id),
  met as (
    select o.user_id id, max(m.created_at) at
      from match_players mine join match_players o on o.match_id = mine.match_id and o.user_id <> mine.user_id
      join matches m on m.id = mine.match_id, me
      where mine.user_id = me.id and m.created_at > now() - interval '60 days'
      group by o.user_id
    union all
    select s.pid, max(c.created_at)
      from card_games c, unnest(c.seats) s(pid), me
      where me.id = any(c.seats) and s.pid is not null and s.pid <> me.id and c.created_at > now() - interval '60 days'
      group by s.pid)
  select coalesce(jsonb_agg(game.player_card(x.id) order by x.at desc), '[]')
  from (select id, max(at) at from met group by id order by 2 desc limit 8) x, me
  where not exists (select 1 from friendships f where (f.user_a, f.user_b) in ((me.id, x.id), (x.id, me.id)))
    and not exists (select 1 from blocks b where (b.user_id, b.blocked_id) in ((me.id, x.id), (x.id, me.id)))
$$;

revoke execute on function public.suggested_friends() from public, anon;
grant execute on function public.suggested_friends() to authenticated;

commit;
