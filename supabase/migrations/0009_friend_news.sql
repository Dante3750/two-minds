-- Friend request news: the inbox names who sent a request, and tells the sender when it was accepted.
-- Adds two keys to my_inbox(); older app versions ignore them.
begin;

create or replace function public.my_inbox() returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'requests', (select count(*) from friendships where status = 'pending' and requester <> auth.uid() and auth.uid() in (user_a, user_b)),
    -- who sent me a request (so notifications can name them)
    'request_from', coalesce((select jsonb_agg(game.player_card(f.requester) order by f.created_at desc)
                from (select * from friendships where status = 'pending' and requester <> auth.uid() and auth.uid() in (user_a, user_b)
                      order by created_at desc limit 10) f), '[]'),
    -- my requests that were accepted recently ("Rohan accepted your friend request")
    'accepted', coalesce((select jsonb_agg(game.player_card(case when f.user_a = auth.uid() then f.user_b else f.user_a end) order by f.accepted_at desc)
                from (select * from friendships where status = 'accepted' and requester = auth.uid() and accepted_at > now() - interval '3 days'
                      order by accepted_at desc limit 10) f), '[]'),
    'invites', coalesce((select jsonb_agg(game.match_view(m.id) order by m.created_at desc) from matches m join match_players p on p.match_id = m.id
                where p.user_id = auth.uid() and p.state = 'invited' and m.mode = 'live' and m.status = 'waiting' and m.created_at > now() - interval '15 minutes'), '[]'),
    'challenges', coalesce((select jsonb_agg(game.match_view(m.id) order by m.created_at desc) from matches m join match_players p on p.match_id = m.id
                where p.user_id = auth.uid() and p.state = 'invited' and m.mode = 'challenge' and m.status = 'playing'
                  and exists (select 1 from match_players h where h.match_id = m.id and h.user_id = m.host and h.state = 'done')), '[]'),
    'results', coalesce((select jsonb_agg(jsonb_build_object('match', m.id, 'topic', m.topic_id, 'my_score', mine.score, 'player', game.player_card(o.user_id), 'score', o.score, 'at', o.finished_at) order by o.finished_at desc)
                from matches m join match_players mine on mine.match_id = m.id and mine.user_id = auth.uid()
                join match_players o on o.match_id = m.id and o.user_id <> auth.uid() and o.state = 'done'
                where m.mode = 'challenge' and m.host = auth.uid() and o.finished_at > now() - interval '3 days'), '[]'),
    'notes', coalesce((select jsonb_agg(jsonb_build_object('id', n.id, 'from', game.player_card(n.from_id), 'body', n.body) order by n.created_at desc)
                from (select * from notes where to_id = auth.uid() and read_at is null order by created_at desc limit 10) n), '[]'),
    'partner_waiting', exists (
                select 1 from couple_answers a
                where a.day = game.local_day() and a.user_id = game.partner_of(auth.uid())
                  and a.user_a = least(auth.uid(), a.user_id) and a.user_b = greatest(auth.uid(), a.user_id)
                  and not exists (select 1 from couple_answers b where b.user_a = a.user_a and b.user_b = a.user_b and b.day = a.day and b.user_id = auth.uid())))
$$;

commit;
