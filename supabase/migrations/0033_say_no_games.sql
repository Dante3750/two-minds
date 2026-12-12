-- Say no to anything in the new games: remove a Mind Match (open ones go for both of you; finished ones just leave
-- your list), skip a hum someone sent you, or take back one you sent before they listen.
begin;

alter table public.mind_games add column hidden_for uuid[] not null default '{}';

create function public.mind_remove(p_game uuid) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g mind_games;
begin
  select * into g from mind_games where id = p_game and u in (user_a, user_b) for update;
  if g.id is null then return 'ok'; end if;
  if g.state = 'open' then delete from mind_games where id = g.id;
  else update mind_games set hidden_for = (select array_agg(distinct x) from unnest(hidden_for || u) x) where id = g.id; end if;
  return 'ok';
end $$;

create or replace function public.mind_list() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(game.mind_view(g, auth.uid()) order by (g.state = 'open') desc, g.created_at desc), '[]')
  from (select * from mind_games where auth.uid() in (user_a, user_b) and not (auth.uid() = any(hidden_for))
          and (state = 'open' or done_at > now() - interval '14 days') order by created_at desc limit 20) g
  where not game.blocked(g.user_a, g.user_b)
$$;

-- a hum someone sent me that I don't want to guess
create function public.hum_skip(p_turn bigint) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  delete from hum_turns where id = p_turn and to_id = auth.uid() and state = 'sent';
  return 'ok';
end $$;

-- take back a hum I sent, before they've listened
create function public.hum_unsend(p_turn bigint) returns text language plpgsql volatile security definer set search_path = public as $$
begin
  delete from hum_turns where id = p_turn and from_id = auth.uid() and state = 'sent';
  return 'ok';
end $$;

revoke execute on function public.mind_remove(uuid), public.hum_skip(bigint), public.hum_unsend(bigint) from public, anon;
grant execute on function public.mind_remove(uuid), public.hum_skip(bigint), public.hum_unsend(bigint) to authenticated;
commit;
