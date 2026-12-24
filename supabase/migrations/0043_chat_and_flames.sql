-- Chat with friends, and streak flames on avatars.
begin;

-- a player's card now says how long their daily streak is (only while it's alive: played today or yesterday)
create or replace function game.player_card(u uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', id, 'username', username, 'name', name, 'color', color, 'frame', frame, 'xp', xp,
                            'league', league_tier, 'best', best_badge,
                            'streak', case when streak_day >= (now() at time zone 'utc')::date - 1 then streak_cur else 0 end)
  from profiles where id = u
$$;

-- ============================================================ messages between friends
create table public.messages (
  id      bigserial primary key,
  sender  uuid not null references public.profiles(id) on delete cascade,
  to_user uuid not null references public.profiles(id) on delete cascade,
  body    text not null check (char_length(body) between 1 and 500),
  at      timestamptz not null default now(),
  seen    boolean not null default false
);
create index on public.messages (to_user, seen);
create index on public.messages (least(sender, to_user), greatest(sender, to_user), id);
alter table public.messages enable row level security;
revoke all on public.messages from anon, authenticated;

create function public.msg_send(p_to uuid, p_body text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); b text := btrim(coalesce(p_body, '')); m messages;
begin
  if b = '' then raise exception 'Say something first' using errcode = '22023'; end if;
  if char_length(b) > 500 then raise exception 'That message is too long' using errcode = '22023'; end if;
  if not game.are_friends(u, p_to) then raise exception 'You can only message friends' using errcode = '42501'; end if;
  if exists (select 1 from blocks where (user_id, blocked_id) in ((u, p_to), (p_to, u))) then raise exception 'You can only message friends' using errcode = '42501'; end if;
  if (select count(*) from messages where sender = u and at > now() - interval '1 minute') >= 30 then raise exception 'Slow down a little' using errcode = '54000'; end if;
  insert into messages (sender, to_user, body) values (u, p_to, b) returning * into m;
  perform game.notify(p_to, 'msg', jsonb_build_object('key', 'm:' || m.id, 'name', (select name from profiles where id = u), 'from', u, 'text', left(b, 120)));
  return jsonb_build_object('id', m.id, 'mine', true, 'body', m.body, 'at', m.at);
end $$;

-- the conversation with one friend: the newest 60 messages, oldest first; also marks theirs as seen
create function public.msg_thread(p_other uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); r jsonb;
begin
  update messages set seen = true where to_user = u and sender = p_other and not seen;
  select coalesce(jsonb_agg(jsonb_build_object('id', id, 'mine', sender = u, 'body', body, 'at', at, 'seen', seen) order by id), '[]') into r
  from (select * from messages where (sender, to_user) in ((u, p_other), (p_other, u)) order by id desc limit 60) x;
  return r;
end $$;

-- unread messages per friend, for the badges in Friends
create function public.msg_unread() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_object_agg(sender, n), '{}') from (select sender, count(*) n from messages where to_user = auth.uid() and not seen group by sender) x
$$;

revoke execute on function public.msg_send(uuid, text), public.msg_thread(uuid), public.msg_unread() from public, anon;
grant execute on function public.msg_send(uuid, text), public.msg_thread(uuid), public.msg_unread() to authenticated;

commit;
