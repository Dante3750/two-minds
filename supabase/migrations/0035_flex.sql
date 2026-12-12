-- Show off: everyone's league and best badge travel with their name and avatar everywhere in the app.
begin;

alter table public.profiles add column league_tier smallint not null default 0, add column best_badge text;

-- rarer badges rank higher (matches Badge.rarity in the app)
create function game.badge_rank(b text) returns int language sql immutable as $$
  select case
    when b in ('streak30', 'festive26') then 4
    when b in ('score140', 'topics12', 'streak7', 'picasso', 'songbird', 'art_duo', 'in_sync') then 3
    when b in ('win10', 'streak3', 'perfect', 'ldw', 'live_win', 'sharp_eye', 'good_ear') then 2
    else 1 end
$$;

-- your best badge: the first one you pinned, otherwise your rarest
create function game.set_best_badge() returns trigger language plpgsql as $$
begin
  new.best_badge := coalesce(new.showcase[1], (select b from unnest(new.badges) b order by game.badge_rank(b) desc, b limit 1));
  return new;
end $$;
create trigger set_best_badge before insert or update of badges, showcase on public.profiles for each row execute function game.set_best_badge();

-- your league follows you: whichever league you were last placed in
create function game.sync_league_tier() returns trigger language plpgsql security definer set search_path = public as $$
begin
  update profiles set league_tier = new.tier where id = new.user_id and league_tier is distinct from new.tier;
  return new;
end $$;
create trigger sync_league_tier after insert or update of tier on public.league_members for each row execute function game.sync_league_tier();

update public.profiles p set league_tier = coalesce((select tier from league_members m where m.user_id = p.id order by week desc limit 1), 0);
update public.profiles set badges = badges;     -- fills best_badge through the trigger

create or replace function game.player_card(u uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', id, 'username', username, 'name', name, 'color', color, 'frame', frame, 'xp', xp,
                            'league', league_tier, 'best', best_badge) from profiles where id = u
$$;
commit;
