-- Batch B: your rank in today's Daily Duel, and a thank-you when a question you reported is taken out.
begin;

-- where my Daily Duel score ranks today among everyone who played it (practice replays don't count)
create function public.daily_rank(p_match uuid) returns jsonb language plpgsql stable security definer set search_path = public as $$
declare u uuid := game.need_profile(); x matches; me match_players; better int; total int;
begin
  select * into x from matches where id = p_match;
  select * into me from match_players where match_id = p_match and user_id = u;
  if x.id is null or me.user_id is null or x.mode <> 'daily' or x.practice or me.state <> 'done' then return null; end if;
  select count(*) filter (where p.score > me.score), count(*) into better, total
  from matches m join match_players p on p.match_id = m.id
  where m.mode = 'daily' and m.day = x.day and not m.practice and p.state = 'done';
  return jsonb_build_object('rank', better + 1, 'of', total);
end $$;

-- when a reported question is taken out of the game, tell the people who reported it
create function game.question_fixed() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if new.status = 'hidden' and old.status is distinct from 'hidden' then
    perform game.notify(r.user_id, 'fixed', jsonb_build_object('key', 'f:' || new.id, 'q', left(new.q, 80)))
    from reports r where r.question_id = new.id;
  end if;
  return new;
end $$;
create trigger question_fixed after update of status on public.questions for each row execute function game.question_fixed();

revoke execute on function public.daily_rank(uuid) from public, anon;
grant execute on function public.daily_rank(uuid) to authenticated;
commit;
