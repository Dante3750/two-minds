-- Instant notifications.
-- Each phone saves its Firebase address (push_tokens). When something happens that someone should hear about,
-- a trigger writes a row to push_outbox and pokes the "push" edge function, which sends it through Firebase
-- (supabase/functions/push). Only what happened is sent (kind, name, ids); the phone writes the words in its own language.
begin;

create table public.push_tokens (
  token      text primary key,
  user_id    uuid not null references public.profiles(id) on delete cascade,
  updated_at timestamptz not null default now()
);
create index on public.push_tokens (user_id);

create table public.push_outbox (
  id         bigserial primary key,
  user_id    uuid not null references public.profiles(id) on delete cascade,
  kind       text not null,
  data       jsonb not null default '{}',
  created_at timestamptz not null default now(),
  sent_at    timestamptz
);
create index on public.push_outbox (created_at) where sent_at is null;

alter table public.push_tokens enable row level security;
alter table public.push_outbox enable row level security;
revoke all on public.push_tokens, public.push_outbox from anon, authenticated;

-- where the edge function lives (pg_net calls it; no secret needed: it only sends what's waiting in the outbox)
insert into public.app_config (key, value, note) values
  ('push_url', '"https://wftjfdmwhradqxrbuxfx.supabase.co/functions/v1/push"', 'The edge function that sends instant notifications')
on conflict (key) do nothing;

-- ---------------------------------------------------------------- phones
create function public.save_push_token(p_token text) returns text language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile();
begin
  if coalesce(char_length(p_token), 0) not between 20 and 4096 then raise exception 'bad token' using errcode = '22023'; end if;
  insert into push_tokens (token, user_id) values (p_token, u)
  on conflict (token) do update set user_id = excluded.user_id, updated_at = now();     -- a phone that changed accounts moves over
  delete from push_tokens where user_id = u and token <> p_token and updated_at < now() - interval '60 days';
  return 'saved';
end $$;

create function public.drop_my_push_token(p_token text) returns text language sql volatile security definer set search_path = public as $$
  delete from push_tokens where token = p_token and user_id = auth.uid(); select 'dropped'
$$;

-- ---------------------------------------------------------------- queueing a notification
create function game.notify(p_user uuid, p_kind text, p_data jsonb) returns void language plpgsql volatile security definer set search_path = public as $$
begin
  if p_user is null or not exists (select 1 from push_tokens where user_id = p_user) then return; end if;
  insert into push_outbox (user_id, kind, data) values (p_user, p_kind, p_data);
end $$;

-- after rows land in the outbox, poke the sender once per statement (pg_net is async: the game never waits on it)
create function game.poke_push() returns trigger language plpgsql security definer set search_path = public as $$
declare url text := (select value #>> '{}' from app_config where key = 'push_url');
begin
  if url is not null and exists (select 1 from pg_extension where extname = 'pg_net') then
    execute 'select net.http_post(url := $1, body := ''{}''::jsonb, headers := ''{"Content-Type":"application/json"}''::jsonb, timeout_milliseconds := 5000)' using url;
  end if;
  return null;
end $$;
create trigger push_poke after insert on public.push_outbox for each statement execute function game.poke_push();

-- ---------------------------------------------------------------- what people hear about
create function game.push_friendship() returns trigger language plpgsql security definer set search_path = public as $$
declare other uuid;
begin
  other := case when new.requester = new.user_a then new.user_b else new.user_a end;
  if tg_op = 'INSERT' and new.status = 'pending' then
    perform game.notify(other, 'friend_request', jsonb_build_object('name', (select name from profiles where id = new.requester), 'key', 'q:' || new.requester));
  elsif tg_op = 'UPDATE' and new.status = 'accepted' and old.status = 'pending' then
    perform game.notify(new.requester, 'friend_accepted', jsonb_build_object('name', (select name from profiles where id = other), 'key', 'a:' || other));
  end if;
  return null;
end $$;
create trigger push_friendship after insert or update of status on public.friendships for each row execute function game.push_friendship();

create function game.push_match_player() returns trigger language plpgsql security definer set search_path = public as $$
declare m matches; host_name text;
begin
  select * into m from matches where id = new.match_id;
  if m.id is null then return null; end if;
  host_name := (select name from profiles where id = m.host);
  -- invited to a live match
  if tg_op = 'INSERT' and new.state = 'invited' and m.mode = 'live' then
    perform game.notify(new.user_id, 'live_invite', jsonb_build_object('name', host_name, 'topic', m.topic_id, 'match', m.id, 'key', 'l:' || m.id));
  end if;
  if tg_op = 'UPDATE' and new.state = 'done' and old.state is distinct from 'done' and m.mode = 'challenge' then
    if new.user_id = m.host then
      -- the challenger finished: the friends they challenged can play now
      perform game.notify(p.user_id, 'challenge', jsonb_build_object('name', host_name, 'topic', m.topic_id, 'match', m.id, 'key', 'c:' || m.id))
      from match_players p where p.match_id = m.id and p.state = 'invited';
    else
      -- someone played my challenge: tell me how it went
      perform game.notify(m.host, 'result', jsonb_build_object('name', (select name from profiles where id = new.user_id), 'topic', m.topic_id, 'match', m.id,
        'score', new.score::text, 'my', coalesce((select score from match_players where match_id = m.id and user_id = m.host), 0)::text, 'key', 'r:' || m.id));
    end if;
  end if;
  return null;
end $$;
create trigger push_match_player after insert or update of state on public.match_players for each row execute function game.push_match_player();

create function game.push_note() returns trigger language plpgsql security definer set search_path = public as $$
begin
  perform game.notify(new.to_id, 'note', jsonb_build_object('name', (select name from profiles where id = new.from_id), 'body', left(new.body, 200), 'key', 'n:' || new.id));
  return null;
end $$;
create trigger push_note after insert on public.notes for each row execute function game.push_note();

create function game.push_couple_answer() returns trigger language plpgsql security definer set search_path = public as $$
declare partner uuid := case when new.user_id = new.user_a then new.user_b else new.user_a end;
begin
  -- only when my partner hasn't answered today yet (otherwise they're the one finishing the pair)
  if not exists (select 1 from couple_answers where user_a = new.user_a and user_b = new.user_b and day = new.day and user_id = partner) then
    perform game.notify(partner, 'partner_answered', jsonb_build_object('key', 'w:' || new.day));
  end if;
  return null;
end $$;
create trigger push_couple_answer after insert on public.couple_answers for each row execute function game.push_couple_answer();

-- ---------------------------------------------------------------- for the sender (service role only)
-- claims what's waiting (each row once, even if two senders run at the same time) and says where to send it
create function public.claim_push() returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare out jsonb;
begin
  with c as (
    update push_outbox set sent_at = now()
    where id in (select id from push_outbox where sent_at is null and created_at > now() - interval '1 hour' order by id limit 200 for update skip locked)
    returning id, user_id, kind, data)
  select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'kind', c.kind, 'data', c.data,
           'tokens', (select coalesce(jsonb_agg(t.token), '[]') from push_tokens t where t.user_id = c.user_id))), '[]')
  into out from c;
  delete from push_outbox where created_at < now() - interval '7 days';
  return out;
end $$;

create function public.drop_push_token(p_token text) returns void language sql volatile security definer set search_path = public as $$
  delete from push_tokens where token = p_token
$$;

revoke execute on function public.save_push_token(text), public.drop_my_push_token(text) from public, anon;
grant execute on function public.save_push_token(text), public.drop_my_push_token(text) to authenticated;
revoke execute on function public.claim_push(), public.drop_push_token(text) from public, anon, authenticated;
do $$ begin
  if exists (select 1 from pg_roles where rolname = 'service_role') then
    grant execute on function public.claim_push(), public.drop_push_token(text) to service_role;
  end if;
end $$;
revoke execute on function game.notify(uuid, text, jsonb) from public, anon, authenticated;

-- deleting an account: its phones and waiting notifications go with it (cascade from profiles)
commit;
