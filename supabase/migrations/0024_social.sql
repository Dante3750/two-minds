-- Batch C: friends' activity, change your username, download your data, and a couple anniversary.
begin;

-- ============================================================ what my friends did lately
-- Notable finished matches by friends in the last 7 days: wins against people, perfect games, big scores.
create function public.friend_feed() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(e order by (e->>'at') desc), '[]') from (
    select jsonb_build_object('who', game.player_card(p.user_id), 'topic', m.topic_id, 'mode', m.mode, 'score', p.score,
             'kind', case when right_n = 7 then 'perfect' when p.result = 'w' and m.mode in ('live','quick','challenge') then 'win' else 'score' end,
             'at', p.finished_at) e
    from match_players p join matches m on m.id = p.match_id
    cross join lateral (select count(*) filter (where a.choice = 0) right_n from answers a where a.match_id = p.match_id and a.user_id = p.user_id) r
    where p.state = 'done' and p.finished_at > now() - interval '7 days' and not m.practice and p.user_id <> auth.uid()
      and game.are_friends(auth.uid(), p.user_id) and not game.blocked(auth.uid(), p.user_id)
      and (r.right_n = 7 or (p.result = 'w' and m.mode in ('live','quick','challenge')) or p.score >= 120)
    order by p.finished_at desc limit 30
  ) x
$$;

-- ============================================================ change my username (once every 30 days)
alter table public.profiles add column username_changed_at timestamptz;
create function public.change_username(p_username text) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); n text := lower(btrim(coalesce(p_username, ''))); last timestamptz;
begin
  if n !~ '^[a-z0-9_]{3,16}$' then return 'invalid'; end if;
  select username_changed_at into last from profiles where id = u;
  if last is not null and last > now() - interval '30 days' then return 'too_soon'; end if;
  if exists (select 1 from profiles where username = n and id <> u) then return 'taken'; end if;
  update profiles set username = n, username_changed_at = now() where id = u;   -- the name filter trigger still applies
  return 'ok';
end $$;

-- ============================================================ download my data
create function public.export_my_data() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'exported_at', now(),
    'profile', (select to_jsonb(p) - 'is_admin' from profiles p where p.id = auth.uid()),
    'email', (select email from auth.users where id = auth.uid()),
    'topics', coalesce((select jsonb_agg(to_jsonb(t) - 'user_id') from topic_stats t where t.user_id = auth.uid()), '[]'),
    'friends', coalesce((select jsonb_agg(jsonb_build_object('username', o.username, 'status', f.status, 'since', coalesce(f.accepted_at, f.created_at)))
                 from friendships f join profiles o on o.id = case when f.user_a = auth.uid() then f.user_b else f.user_a end
                 where auth.uid() in (f.user_a, f.user_b)), '[]'),
    'matches', coalesce((select jsonb_agg(jsonb_build_object('at', m.created_at, 'mode', m.mode, 'topic', m.topic_id, 'score', p.score, 'result', p.result) order by m.created_at desc)
                 from match_players p join matches m on m.id = p.match_id where p.user_id = auth.uid() and p.state = 'done'), '[]'),
    'notes_sent', coalesce((select jsonb_agg(jsonb_build_object('at', created_at, 'body', body)) from notes where from_id = auth.uid()), '[]'),
    'weekly', coalesce((select jsonb_agg(to_jsonb(w) - 'user_id') from weekly w where w.user_id = auth.uid()), '[]'))
$$;

-- ============================================================ couple anniversary
alter table public.couple_stats add column anniversary date;
create function public.set_anniversary(p_day date) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); pt uuid := game.partner_of(u);
begin
  if pt is null then raise exception 'pick your partner first' using errcode = 'P0001'; end if;
  insert into couple_stats (user_a, user_b, anniversary) values (least(u, pt), greatest(u, pt), p_day)
  on conflict (user_a, user_b) do update set anniversary = excluded.anniversary;
  return 'ok';
end $$;
create function public.my_anniversary() returns date language sql stable security definer set search_path = public as $$
  select s.anniversary from couple_stats s, lateral (select game.partner_of(auth.uid()) pt) x
  where x.pt is not null and s.user_a = least(auth.uid(), x.pt) and s.user_b = greatest(auth.uid(), x.pt)
$$;

revoke execute on function public.friend_feed(), public.change_username(text), public.export_my_data(), public.set_anniversary(date), public.my_anniversary() from public, anon;
grant execute on function public.friend_feed(), public.change_username(text), public.export_my_data(), public.set_anniversary(date), public.my_anniversary() to authenticated;
commit;
