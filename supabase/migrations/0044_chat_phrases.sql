-- Chat is quick phrases only: no free text, so nobody can send anything hurtful.
-- The phone shows each phrase in the reader's own language.
begin;

create or replace function public.msg_send(p_to uuid, p_body text) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); b text := btrim(coalesce(p_body, '')); m messages;
begin
  if b not in (
    'Hi! 👋', 'Good game!', 'Your turn! ⏰', 'Rematch?', 'Well played 👏', 'Ha ha 😂', 'Wow! 😮', 'Thank you!',
    'Good luck! 🍀', 'One more game?', 'Busy now, later!', 'Miss you ❤️', 'Good morning ☀️', 'Good night 🌙',
    'Ready to play?', 'You are too good! 🔥', 'Oops! 🙈', 'See you soon!'
  ) then raise exception 'Pick one of the messages' using errcode = '22023'; end if;
  if not game.are_friends(u, p_to) then raise exception 'You can only message friends' using errcode = '42501'; end if;
  if exists (select 1 from blocks where (user_id, blocked_id) in ((u, p_to), (p_to, u))) then raise exception 'You can only message friends' using errcode = '42501'; end if;
  if (select count(*) from messages where sender = u and at > now() - interval '1 minute') >= 15 then raise exception 'Slow down a little' using errcode = '54000'; end if;
  insert into messages (sender, to_user, body) values (u, p_to, b) returning * into m;
  perform game.notify(p_to, 'msg', jsonb_build_object('key', 'm:' || m.id, 'name', (select name from profiles where id = u), 'from', u, 'text', b));
  return jsonb_build_object('id', m.id, 'mine', true, 'body', m.body, 'at', m.at);
end $$;

commit;
