-- Delete my account: removes the sign-in and, through the foreign keys, the profile and everything
-- that belongs to it (matches you hosted, answers, friendships, couple data, notes, suggestions).
-- Questions you suggested that were approved stay in the bank, without your name.
create function public.delete_account() returns text language plpgsql volatile security definer set search_path = public, auth as $$
declare u uuid := auth.uid();
begin
  if u is null then raise exception 'sign in first'; end if;
  delete from auth.users where id = u;
  return 'deleted';
end $$;
revoke execute on function public.delete_account() from public, anon;
grant execute on function public.delete_account() to authenticated;
