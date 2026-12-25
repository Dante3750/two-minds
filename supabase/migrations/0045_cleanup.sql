-- Clean-up so the server matches the app:
--   * friend suggestions also include people you played cards with (one list, not two)
--   * remove functions the app no longer calls: suggested_friends() (folded into friend_suggestions) and the old hum_offer() without a language
--   * chat is phrases only: remove any typed message left from before
begin;

create or replace function public.friend_suggestions() returns jsonb language sql stable security definer set search_path = public as $$
  with me as (select auth.uid() id),
  fr as (select case when f.user_a = me.id then f.user_b else f.user_a end id from friendships f, me where me.id in (f.user_a, f.user_b)),
  fof as (select case when f.user_a = fr.id then f.user_b else f.user_a end id, count(*) n from friendships f join fr on fr.id in (f.user_a, f.user_b)
          where f.status = 'accepted' group by 1),
  rec as (select distinct p2.user_id id from match_players p1 join match_players p2 on p2.match_id = p1.match_id and p2.user_id <> p1.user_id, me
          where p1.user_id = me.id and p1.finished_at > now() - interval '30 days'
          union
          -- people you sat with at a card table count as "played recently" too
          select distinct s.pid from card_games c, unnest(c.seats) s(pid), me
          where me.id = any(c.seats) and s.pid is not null and s.pid <> me.id and c.created_at > now() - interval '30 days'),
  pool as (select id, max(n) mutual, bool_or(recent) recent from (select id, n, false recent from fof union all select id, 0, true from rec) x group by id)
  select coalesce(jsonb_agg(jsonb_build_object('card', game.player_card(pool.id), 'mutual', pool.mutual, 'recent', pool.recent) order by pool.recent desc, pool.mutual desc), '[]')
  from (select pool.* from pool, me where pool.id <> me.id and pool.id not in (select id from fr) and not game.blocked(me.id, pool.id)
        and exists (select 1 from profiles p where p.id = pool.id and p.username is not null) order by recent desc, mutual desc limit 8) pool
$$;

drop function if exists public.suggested_friends();
drop function if exists public.hum_offer();

delete from public.messages where body not in (
  'Hi! 👋', 'Good game!', 'Your turn! ⏰', 'Rematch?', 'Well played 👏', 'Ha ha 😂', 'Wow! 😮', 'Thank you!',
  'Good luck! 🍀', 'One more game?', 'Busy now, later!', 'Miss you ❤️', 'Good morning ☀️', 'Good night 🌙',
  'Ready to play?', 'You are too good! 🔥', 'Oops! 🙈', 'See you soon!');

commit;
