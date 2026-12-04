-- Current Affairs: a topic whose questions come from the news.
-- Every week a fresh batch is written from that week's news and committed to the repo as data/news.json
-- (see .github/NEWS.md). The database pulls that file every day and adds any new questions,
-- and hides news questions once they are more than six months old.

insert into public.topics (id, name, icon, color, category, position)
values ('news', 'Current Affairs', 'news', '#ef4444', 'world', -1)
on conflict (id) do update set name = excluded.name, icon = excluded.icon, color = excluded.color, position = excluded.position;

create table game.news_pulls (
  id        bigserial primary key,
  req       bigint,                       -- pg_net request id
  started   timestamptz not null default now(),
  finished  timestamptz,
  added     int,
  note      text
);

create function game.news_url() returns text language sql immutable as $$
  select 'https://raw.githubusercontent.com/Dante3750/two-minds/native-app/data/news.json'
$$;

-- start a download (pg_net answers asynchronously; news_tick picks the answer up)
create function game.news_start() returns bigint language plpgsql volatile security definer set search_path = public, game as $$
declare r bigint;
begin
  begin
    r := net.http_get(game.news_url() || '?t=' || extract(epoch from now())::bigint, timeout_milliseconds := 20000);
  exception when others then
    insert into game.news_pulls (finished, note) values (now(), 'pg_net unavailable: ' || sqlerrm); return null;
  end;
  insert into game.news_pulls (req) values (r);
  return r;
end $$;

-- add the questions from one downloaded file; returns how many were new
create function game.news_rows(p_rows jsonb) returns int language plpgsql volatile security definer set search_path = public, game as $$
declare r jsonb; q text; a text; w text[]; d int; n int := 0;
begin
  for r in select * from jsonb_array_elements(p_rows) loop
    q := btrim(r->>'q'); a := btrim(r->>'a');
    w := array(select btrim(x) from jsonb_array_elements_text(coalesce(r->'w', '[]')) x);
    d := coalesce((r->>'d')::int, 2);
    if q is null or a is null or char_length(q) not between 8 and 300 or char_length(a) not between 1 and 120
       or coalesce(array_length(w, 1), 0) <> 3 or exists (select 1 from unnest(w) x where char_length(x) not between 1 and 120)
       or (select count(distinct lower(x)) from unnest(w || a) x) <> 4 or d not between 1 and 3 then continue; end if;
    insert into questions (topic_id, q, a, w, difficulty, source, source_id, license, norm)
    values ('news', q, a, w, d, 'news', left(r->>'week', 10), 'Two Minds · from the news, week of ' || coalesce(r->>'week', '?'), game.norm(q))
    on conflict (norm) do nothing;
    if found then n := n + 1; end if;
  end loop;
  return n;
end $$;

create function game.news_tick() returns void language plpgsql volatile security definer set search_path = public, game as $$
declare p game.news_pulls; v_body text; v_status int; got int;
begin
  for p in select * from game.news_pulls where finished is null and req is not null order by id loop
    begin
      execute 'select status_code, content from net._http_response where id = $1' into v_status, v_body using p.req;
    exception when others then v_status := null; v_body := null;
    end;
    if v_status is null then
      if p.started < now() - interval '10 minutes' then update game.news_pulls set finished = now(), note = 'no answer' where id = p.id; end if;
      continue;
    end if;
    if v_status <> 200 then update game.news_pulls set finished = now(), note = 'http ' || v_status where id = p.id; continue; end if;
    begin
      got := game.news_rows(v_body::jsonb);
      update game.news_pulls set finished = now(), added = got where id = p.id;
    exception when others then
      update game.news_pulls set finished = now(), note = 'bad file: ' || sqlerrm where id = p.id;
    end;
  end loop;
  -- news goes stale: hide it after six months
  update questions set status = 'hidden' where topic_id = 'news' and status = 'live' and added_at < now() - interval '183 days';
end $$;

revoke all on function game.news_start(), game.news_rows(jsonb), game.news_tick(), game.news_url() from public, anon, authenticated;

do $$ begin
  perform cron.schedule('twominds-news', '30 23 * * *', 'select game.news_start()');        -- 05:00 IST every day
  perform cron.schedule('twominds-news-tick', '*/5 * * * *', 'select game.news_tick()');
  perform game.news_start();
exception when others then raise notice 'cron/pg_net not available here: %', sqlerrm;
end $$;
