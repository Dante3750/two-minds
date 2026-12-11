-- Name filter: rude display names and usernames are refused (English, Hindi, Malayalam; Latin, Devanagari and Malayalam script).
-- Text is normalised first: lower case, look-alike digits/symbols to letters (sh1t, f*ck, @ss), repeated letters squeezed
-- (fuuuck), spaces and punctuation removed. The list holds only unambiguous words, so ordinary names don't trip it
-- (no "randi", "kutti", "poori", "patti"; no "porn" (Poornima), "shit" (Ashita), "rapist" (therapist), "lauda" (laudable),
-- "fuk" (Fukrey); no short words like "ass" or "cock" that hide inside normal words).
-- Existing names aren't touched; only new names and changes are checked.
begin;

create table public.bad_words (word text primary key, lang text not null);
alter table public.bad_words enable row level security;
revoke all on public.bad_words from anon, authenticated;

insert into public.bad_words (word, lang) values
  -- English
  ('fuck','en'),('fck','en'),('bullshit','en'),('shithead','en'),('bitch','en'),('cunt','en'),('whore','en'),('slut','en'),('bastard','en'),
  ('asshole','en'),('nigger','en'),('nigga','en'),('faggot','en'),('retard','en'),('pussy','en'),('pornstar','en'),
  ('boobs','en'),('wank','en'),('twat','en'),('dildo','en'),('blowjob','en'),('jizz','en'),
  -- Hindi (Latin)
  ('chutiya','hi'),('chutia','hi'),('chootiya','hi'),('madarchod','hi'),('maderchod','hi'),('behenchod','hi'),('bhenchod','hi'),
  ('bhosdi','hi'),('bhosda','hi'),('bhosadi','hi'),('gandu','hi'),('lavda','hi'),('lodu','hi'),('chodu','hi'),
  ('harami','hi'),('randwa','hi'),('jhatu','hi'),('chinal','hi'),
  -- Hindi (Devanagari)
  ('चूतिया','hi'),('चुतिया','hi'),('मादरचोद','hi'),('बहनचोद','hi'),('भोसड़ी','hi'),('भोसडी','hi'),('गांडू','hi'),('गाण्डू','hi'),
  ('लौड़ा','hi'),('लौडा','hi'),('रंडी','hi'),('हरामी','hi'),('चोदू','hi'),
  -- Malayalam (Latin)
  ('myre','ml'),('myran','ml'),('mairan','ml'),('thayoli','ml'),('thayolli','ml'),('poorimon','ml'),('koothichi','ml'),
  ('pooranda','ml'),('kunnayi','ml'),
  -- Malayalam (script)
  ('മൈര്','ml'),('മൈരൻ','ml'),('മൈരേ','ml'),('തായോളി','ml'),('പൂറിമോൻ','ml'),('കുണ്ണ','ml'),('കൂതിച്ചി','ml'),('പൂറ്','ml');

-- lower case, with digits/symbols that stand in for letters turned into letters
create function game.unleet(t text) returns text language sql immutable as $$
  select translate(lower(coalesce(t, '')), '013457@$!|*+', 'oieastasiiuu')
$$;
-- ...then everything that isn't a letter dropped and repeated letters squeezed ("f.u.u.c.k" -> "fuck")
create function game.squash(t text) returns text language sql immutable as $$
  select regexp_replace(regexp_replace(game.unleet(t), '[^[:alpha:]\u0900-\u097F\u0D00-\u0D7F]', '', 'g'), '(.)\1+', '\1', 'g')
$$;

-- long words (6+ letters) count anywhere, even split up with dots or spaces; short ones only at the start of a word,
-- so "amy_replay" isn't read as "myre"
create function game.is_rude(t text) returns boolean language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from bad_words w
    where position(w.word in lower(coalesce(t, ''))) > 0
       or (char_length(w.word) >= 6 and position(game.squash(w.word) in game.squash(t)) > 0)
       or (char_length(w.word) < 6 and exists (
             select 1 from regexp_split_to_table(game.unleet(t), '[^[:alpha:]\u0900-\u097F\u0D00-\u0D7F]+') tok
             where tok <> '' and game.squash(tok) like game.squash(w.word) || '%')))
$$;

create function game.check_names() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if (tg_op = 'INSERT' or new.name is distinct from old.name) and game.is_rude(new.name) then
    raise exception 'Please pick a different name' using errcode = '22023';
  end if;
  if (tg_op = 'INSERT' or new.username is distinct from old.username) and game.is_rude(new.username) then
    raise exception 'Please pick a different username' using errcode = '22023';
  end if;
  return new;
end $$;
create trigger check_names before insert or update of name, username on public.profiles for each row execute function game.check_names();

revoke execute on function game.is_rude(text), game.squash(text), game.unleet(text) from public, anon, authenticated;
commit;
