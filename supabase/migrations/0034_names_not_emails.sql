-- A display name is a name, not an email address: "babydantecoc@gmail.com" becomes "babydantecoc" (they can change it any time).
begin;
create function game.no_email_name() returns trigger language plpgsql as $$
begin
  if new.name ~ '@' then new.name := coalesce(nullif(btrim(split_part(new.name, '@', 1)), ''), 'Player'); end if;
  return new;
end $$;
create trigger no_email_name before insert or update of name on public.profiles for each row execute function game.no_email_name();
update public.profiles set name = name where name ~ '@';
commit;
