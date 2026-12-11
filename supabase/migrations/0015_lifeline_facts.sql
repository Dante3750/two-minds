-- One 50-50 per match, and a one-line fact after each answer.
--   use_fifty: hides two wrong answers in the round you're playing; once per match; the server picks which, so it can't be gamed
--   round_fact: after you've answered a round, a short "did you know" in your language (when we have one)
begin;

alter table public.questions add column fact text;                 -- English; Hindi/Malayalam live in tr->'hi'->>'f', tr->'ml'->>'f'
alter table public.match_players add column fifty smallint;        -- the round the 50-50 was used in

create function public.use_fifty(p_match uuid, p_round int) returns jsonb
language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); x matches; p match_players; hide int[];
begin
  select * into x from matches where id = p_match;
  select * into p from match_players where match_id = p_match and user_id = u;
  if x.id is null or p.user_id is null then raise exception 'match not found' using errcode = 'P0002'; end if;
  if x.status <> 'playing' or p.state <> 'playing' then raise exception 'match is not in play' using errcode = 'P0001'; end if;
  if p.fifty is not null then raise exception 'you already used your 50-50' using errcode = 'P0001'; end if;
  -- only in the round on screen: served, not answered yet
  if not exists (select 1 from answers where match_id = p_match and user_id = u and round = p_round and choice is null) then
    raise exception 'not in this round' using errcode = 'P0001';
  end if;
  -- two of the three wrong positions (0..3), picked at random
  select array_agg(i order by random()) into hide
  from generate_series(0, 3) i where x.orders[p_round * 4 + i + 1] <> 0;
  hide := hide[1:2];
  update match_players set fifty = p_round where match_id = p_match and user_id = u;
  return jsonb_build_object('hide', to_jsonb(hide));
end $$;

create function public.round_fact(p_match uuid, p_round int) returns text
language sql stable security definer set search_path = public as $$
  select case when coalesce(pr.lang, 'en') = 'en' then q.fact else q.tr->pr.lang->>'f' end
  from matches x
  join answers a on a.match_id = x.id and a.user_id = auth.uid() and a.round = p_round and a.choice is not null
  join questions q on q.id = x.qids[p_round + 1]
  join profiles pr on pr.id = auth.uid()
  where x.id = p_match
$$;

revoke execute on function public.use_fifty(uuid, int), public.round_fact(uuid, int) from public, anon;
grant execute on function public.use_fifty(uuid, int), public.round_fact(uuid, int) to authenticated;
commit;
