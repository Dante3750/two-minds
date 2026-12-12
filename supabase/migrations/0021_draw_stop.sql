-- Saying no in Draw & Guess: decline a live invite, end a turn-based game (it's gone for both), and room invites from
-- someone you've blocked never show.
begin;

create function public.room_decline(p_room uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  update draw_rooms set state = 'over', updated_at = now() where id = p_room and guest = u and state = 'lobby';
  return 'ok';
end $$;

create function public.draw_end(p_game uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  delete from draw_games where id = p_game and u in (user_a, user_b);
  return 'ok';
end $$;

-- invites only from friends you haven't blocked
create or replace function public.room_invites() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', r.id, 'from', game.player_card(r.host)) order by r.created_at desc), '[]')
  from draw_rooms r where r.guest = auth.uid() and r.state = 'lobby' and r.created_at > now() - interval '10 minutes'
    and not game.blocked(r.host, r.guest) and game.are_friends(r.host, r.guest)
$$;

revoke execute on function public.room_decline(uuid), public.draw_end(uuid) from public, anon;
grant execute on function public.room_decline(uuid), public.draw_end(uuid) to authenticated;
commit;
