-- 2.4 profile: showcase, play calendar, drawing gallery, stats for every game, you-vs-them, and badges for the new games.
begin;

alter table public.profiles add column showcase text[] not null default '{}' check (coalesce(array_length(showcase, 1), 0) <= 3);

-- pin up to three badges you've earned to the top of your profile
create function public.set_showcase(p_badges text[]) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  update profiles set showcase = (select coalesce(array_agg(b), '{}') from (select distinct b from unnest(coalesce(p_badges, '{}')) b where b = any(badges) limit 3) x)
  where id = u;
  return 'ok';
end $$;

-- the new badges, worked out from what's already stored (cheap, run when a profile is opened)
create function game.extra_badges(u uuid) returns void language plpgsql volatile security definer set search_path = public as $$
declare b text[] := '{}';
begin
  if (select count(*) from draw_turns where drawer = u and result = 'solved') >= 10 then b := b || 'picasso'::text; end if;
  if (select count(*) from draw_turns where guesser = u and result = 'solved') >= 10 then b := b || 'sharp_eye'::text; end if;
  if (select count(*) from hum_turns where from_id = u and state = 'right') >= 10 then b := b || 'songbird'::text; end if;
  if (select count(*) from hum_turns where to_id = u and state = 'right') >= 10 then b := b || 'good_ear'::text; end if;
  if exists (select 1 from couple_stats where u in (user_a, user_b) and streak_best >= 7) then b := b || 'in_sync'::text; end if;
  if exists (select 1 from draw_games where u in (user_a, user_b) and best >= 5) then b := b || 'art_duo'::text; end if;
  if array_length(b, 1) > 0 then
    update profiles set badges = (select array_agg(distinct e order by e) from unnest(badges || b) e) where id = u and not (badges @> b);
  end if;
end $$;

-- everything the profile tabs show. Strangers get the public bits; friends (and you) also get the calendar and drawings.
create function public.profile_games(p_user uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare me uuid := auth.uid(); close_ boolean; l text := game.draw_lang(auth.uid()); r jsonb; partner uuid;
begin
  if p_user is null or not exists (select 1 from profiles where id = p_user) then return null; end if;
  if game.blocked(me, p_user) then return null; end if;
  close_ := p_user = me or game.are_friends(me, p_user);
  perform game.extra_badges(p_user);
  partner := game.partner_of(p_user);
  r := jsonb_build_object(
    'showcase', (select to_jsonb(showcase) from profiles where id = p_user),
    'draw', jsonb_build_object(
      'made', (select count(*) from draw_turns where drawer = p_user),
      'guessed', (select count(*) from draw_turns where drawer = p_user and result = 'solved'),
      'solved', (select count(*) from draw_turns where guesser = p_user and result = 'solved'),
      'best', (select coalesce(max(best), 0) from draw_games where p_user in (user_a, user_b))),
    'hum', jsonb_build_object(
      'hummed', (select count(*) from hum_turns where from_id = p_user),
      'named_by_them', (select count(*) from hum_turns where from_id = p_user and state = 'right'),
      'named', (select count(*) from hum_turns where to_id = p_user and state = 'right')),
    'mind', jsonb_build_object(
      'games', (select count(*) from mind_games where p_user in (user_a, user_b) and state = 'done'),
      'matches', (select coalesce(sum(matched), 0) from mind_games where p_user in (user_a, user_b) and state = 'done')),
    'chain', jsonb_build_object(
      'games', (select count(*) from play_rooms where kind = 'chain' and state = 'over' and p_user in (host, guest)),
      'wins', (select count(*) from play_rooms where kind = 'chain' and state = 'over' and winner = p_user)),
    'couple', case when partner is null then null else (
      select jsonb_build_object('partner', game.player_card(partner), 'streak', s.streak_cur, 'best', s.streak_best, 'days', s.days,
                                'sync', case when s.asked > 0 then (s.matched * 100 / s.asked) else 0 end)
      from couple_stats s where s.user_a = least(p_user, partner) and s.user_b = greatest(p_user, partner)) end);
  if close_ then
    r := r || jsonb_build_object(
      -- how much they played each day, last 26 weeks (quiz matches, drawings, hums)
      'calendar', coalesce((select jsonb_object_agg(d, n) from (
          select d::text, count(*) n from (
            select (p.finished_at at time zone 'Asia/Kolkata')::date d from match_players p where p.user_id = p_user and p.state = 'done' and p.finished_at > now() - interval '183 days'
            union all select (created_at at time zone 'Asia/Kolkata')::date from draw_turns where drawer = p_user and created_at > now() - interval '183 days'
            union all select (created_at at time zone 'Asia/Kolkata')::date from hum_turns where from_id = p_user and created_at > now() - interval '183 days') x
          group by d) y), '{}'),
      -- their last nine drawings, to replay
      'drawings', coalesce((select jsonb_agg(jsonb_build_object('id', t.id, 'strokes', t.strokes, 'word', game.draw_word(w, l), 'result', t.result,
                                                                'for', game.player_card(t.guesser), 'at', t.created_at) order by t.id desc)
          from (select * from draw_turns where drawer = p_user and result is not null and result <> 'reported' order by id desc limit 9) t join draw_words w on w.id = t.word_id), '[]'));
  end if;
  if p_user <> me and me is not null then
    r := r || jsonb_build_object('vs', jsonb_build_object(
      'draw', (select jsonb_build_object('streak', g.streak, 'best', g.best, 'turns', g.turns) from draw_games g where g.user_a = least(me, p_user) and g.user_b = greatest(me, p_user)),
      'hum_me', (select count(*) from hum_turns where to_id = me and from_id = p_user and state = 'right'),
      'hum_them', (select count(*) from hum_turns where to_id = p_user and from_id = me and state = 'right'),
      'chain_me', (select count(*) from play_rooms where kind = 'chain' and state = 'over' and winner = me and p_user in (host, guest)),
      'chain_them', (select count(*) from play_rooms where kind = 'chain' and state = 'over' and winner = p_user and me in (host, guest)),
      'mind', (select coalesce(sum(matched), 0) from mind_games where state = 'done' and user_a = least(me, p_user) and user_b = greatest(me, p_user))));
  end if;
  return r;
end $$;

revoke execute on function public.set_showcase(text[]), public.profile_games(uuid) from public, anon;
grant execute on function public.set_showcase(text[]), public.profile_games(uuid) to authenticated;
commit;
