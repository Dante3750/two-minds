-- Mind Match: you both answer the same five prompts in secret, then see how many you matched.
begin;

create table public.mind_prompts (id int primary key, en text not null, hi text not null, ml text not null);
create table public.mind_games (
  id         uuid primary key default gen_random_uuid(),
  user_a     uuid not null references public.profiles(id) on delete cascade,
  user_b     uuid not null references public.profiles(id) on delete cascade,
  started_by uuid not null references public.profiles(id) on delete cascade,
  prompts    int[] not null,
  ans_a      text[],
  ans_b      text[],
  hits       int[] not null default '{}',          -- which prompts (0..4) count as a match
  matched    int not null default 0,
  state      text not null default 'open' check (state in ('open', 'done')),
  created_at timestamptz not null default now(),
  done_at    timestamptz,
  check (user_a < user_b)
);
create index on public.mind_games (user_a, state);
create index on public.mind_games (user_b, state);
alter table public.mind_prompts enable row level security;
alter table public.mind_games enable row level security;
revoke all on public.mind_prompts, public.mind_games from anon, authenticated;

-- "Mango", "mango!" and " MANGO " are the same answer
create function game.mind_norm(s text) returns text language sql immutable as $$
  select regexp_replace(lower(coalesce(s, '')), '[^[:alnum:]ऀ-ॿഀ-ൿ]+', '', 'g')
$$;

create function game.mind_view(g public.mind_games, u uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select jsonb_build_object('id', g.id, 'state', g.state, 'friend', game.player_card(case when g.user_a = u then g.user_b else g.user_a end),
    'matched', g.matched, 'hits', to_jsonb(g.hits), 'at', g.created_at,
    'answered', (case when g.user_a = u then g.ans_a else g.ans_b end) is not null,
    'they_answered', (case when g.user_a = u then g.ans_b else g.ans_a end) is not null,
    'prompts', (select jsonb_agg(case game.draw_lang(u) when 'hi' then p.hi when 'ml' then p.ml else p.en end order by array_position(g.prompts, p.id)) from mind_prompts p where p.id = any(g.prompts)),
    'mine', to_jsonb(case when g.user_a = u then g.ans_a else g.ans_b end),
    'theirs', case when g.state = 'done' then to_jsonb(case when g.user_a = u then g.ans_b else g.ans_a end) end)
$$;

create function public.mind_start(p_friend uuid) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g mind_games;
begin
  if p_friend is null or p_friend = u or game.blocked(u, p_friend) or not game.are_friends(u, p_friend) then raise exception 'you can only play this with friends' using errcode = '42501'; end if;
  select * into g from mind_games where user_a = least(u, p_friend) and user_b = greatest(u, p_friend) and state = 'open' order by created_at desc limit 1;
  if g.id is null then
    insert into mind_games (user_a, user_b, started_by, prompts)
    values (least(u, p_friend), greatest(u, p_friend), u,
            -- five prompts this pair hasn't had lately
            (select array_agg(id) from (select id from mind_prompts p where not exists (
                select 1 from (select * from mind_games where user_a = least(u, p_friend) and user_b = greatest(u, p_friend) order by created_at desc limit 8) h where p.id = any(h.prompts))
              order by random() limit 5) x))
    returning * into g;
    if coalesce(array_length(g.prompts, 1), 0) < 5 then
      update mind_games set prompts = (select array_agg(id) from (select id from mind_prompts order by random() limit 5) x) where id = g.id returning * into g;
    end if;
  end if;
  return game.mind_view(g, u);
end $$;

create function public.mind_list() returns jsonb language sql stable security definer set search_path = public as $$
  select coalesce(jsonb_agg(game.mind_view(g, auth.uid()) order by (g.state = 'open') desc, g.created_at desc), '[]')
  from (select * from mind_games where auth.uid() in (user_a, user_b) and (state = 'open' or done_at > now() - interval '14 days') order by created_at desc limit 20) g
  where not game.blocked(g.user_a, g.user_b)
$$;

create function public.mind_open(p_game uuid) returns jsonb language sql stable security definer set search_path = public as $$
  select game.mind_view(g, auth.uid()) from mind_games g where g.id = p_game and auth.uid() in (g.user_a, g.user_b)
$$;

create function public.mind_answer(p_game uuid, p_answers text[]) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g mind_games; a text[]; other uuid; h int[] := '{}';
begin
  select * into g from mind_games where id = p_game and u in (user_a, user_b) for update;
  if g.id is null then raise exception 'that game is gone' using errcode = 'P0002'; end if;
  if g.state <> 'open' or (case when g.user_a = u then g.ans_a else g.ans_b end) is not null then raise exception 'you already answered' using errcode = 'P0001'; end if;
  select array_agg(left(btrim(x), 40) order by i) into a from unnest(p_answers) with ordinality t(x, i);
  if coalesce(array_length(a, 1), 0) <> 5 or exists (select 1 from unnest(a) x where char_length(x) < 1) then raise exception 'answer all five' using errcode = '22023'; end if;
  if g.user_a = u then g.ans_a := a; else g.ans_b := a; end if;
  other := case when g.user_a = u then g.user_b else g.user_a end;
  if g.ans_a is not null and g.ans_b is not null then
    select coalesce(array_agg(i - 1), '{}') into h from generate_series(1, 5) i where game.mind_norm(g.ans_a[i]) = game.mind_norm(g.ans_b[i]);
    update mind_games set ans_a = g.ans_a, ans_b = g.ans_b, hits = h, matched = coalesce(array_length(h, 1), 0), state = 'done', done_at = now() where id = g.id returning * into g;
    update profiles set xp = xp + 5 * g.matched where id in (g.user_a, g.user_b);
    perform game.notify(other, 'mind_done', jsonb_build_object('key', 'md:' || g.id, 'name', (select name from profiles where id = u), 'matched', g.matched));
  else
    update mind_games set ans_a = g.ans_a, ans_b = g.ans_b where id = g.id returning * into g;
    perform game.notify(other, 'mind', jsonb_build_object('key', 'm:' || g.id, 'name', (select name from profiles where id = u)));
  end if;
  return game.mind_view(g, u);
end $$;

-- "that counts!": "Mango" and "आम" are the same answer, so either of you can count a round as a match
create function public.mind_claim(p_game uuid, p_index int) returns jsonb language plpgsql volatile security definer set search_path = public as $$
declare u uuid := game.need_profile(); g mind_games;
begin
  select * into g from mind_games where id = p_game and u in (user_a, user_b) for update;
  if g.id is null or g.state <> 'done' or p_index not between 0 and 4 then raise exception 'nothing to count' using errcode = 'P0001'; end if;
  if not (p_index = any(g.hits)) then
    update mind_games set hits = hits || p_index, matched = matched + 1 where id = g.id returning * into g;
    update profiles set xp = xp + 5 where id in (g.user_a, g.user_b);
  end if;
  return game.mind_view(g, u);
end $$;

insert into public.mind_prompts (id, en, hi, ml) values
(1, 'Name a fruit', 'कोई फल बताओ', 'ഒരു പഴം പറയൂ'),
(2, 'A colour', 'कोई रंग', 'ഒരു നിറം'),
(3, 'An animal you''d keep as a pet', 'पालतू रखने के लिए कोई जानवर', 'വളർത്താൻ ഇഷ്ടമുള്ള ഒരു മൃഗം'),
(4, 'A city to visit together', 'साथ घूमने के लिए कोई शहर', 'ഒരുമിച്ച് പോകാൻ ഒരു നഗരം'),
(5, 'Best Shah Rukh Khan film', 'शाहरुख़ ख़ान की सबसे अच्छी फ़िल्म', 'ഷാരൂഖ് ഖാന്റെ മികച്ച സിനിമ'),
(6, 'A Mohanlal film', 'मोहनलाल की कोई फ़िल्म', 'ഒരു മോഹൻലാൽ സിനിമ'),
(7, 'Best street food', 'सबसे अच्छा स्ट्रीट फ़ूड', 'മികച്ച തെരുവ് ഭക്ഷണം'),
(8, 'A dessert', 'कोई मिठाई', 'ഒരു മധുരപലഹാരം'),
(9, 'Something you take to the beach', 'बीच पर ले जाने वाली कोई चीज़', 'ബീച്ചിൽ കൊണ്ടുപോകുന്ന ഒരു സാധനം'),
(10, 'A cricketer', 'कोई क्रिकेटर', 'ഒരു ക്രിക്കറ്റ് താരം'),
(11, 'A superhero', 'कोई सुपरहीरो', 'ഒരു സൂപ്പർഹീറോ'),
(12, 'A drink for a rainy day', 'बारिश के दिन का कोई पेय', 'മഴയുള്ള ദിവസം കുടിക്കാൻ ഒന്ന്'),
(13, 'One word for Mondays', 'सोमवार के लिए एक शब्द', 'തിങ്കളാഴ്ചയ്ക്ക് ഒരു വാക്ക്'),
(14, 'A festival', 'कोई त्योहार', 'ഒരു ആഘോഷം'),
(15, 'A vegetable', 'कोई सब्ज़ी', 'ഒരു പച്ചക്കറി'),
(16, 'A country', 'कोई देश', 'ഒരു രാജ്യം'),
(17, 'A breakfast dish', 'नाश्ते की कोई डिश', 'ഒരു പ്രഭാതഭക്ഷണം'),
(18, 'An app you use every day', 'रोज़ इस्तेमाल होने वाला कोई ऐप', 'ദിവസവും ഉപയോഗിക്കുന്ന ഒരു ആപ്പ്'),
(19, 'A singer', 'कोई गायक या गायिका', 'ഒരു ഗായകൻ അല്ലെങ്കിൽ ഗായിക'),
(20, 'Something in the kitchen', 'रसोई की कोई चीज़', 'അടുക്കളയിലെ ഒരു സാധനം'),
(21, 'A sport', 'कोई खेल', 'ഒരു കായിക വിനോദം'),
(22, 'A pizza topping', 'कोई पिज़्ज़ा टॉपिंग', 'ഒരു പിസ്സ ടോപ്പിങ്'),
(23, 'A flower', 'कोई फूल', 'ഒരു പൂവ്'),
(24, 'A cartoon from childhood', 'बचपन का कोई कार्टून', 'കുട്ടിക്കാലത്തെ ഒരു കാർട്ടൂൺ'),
(25, 'A hill station', 'कोई हिल स्टेशन', 'ഒരു ഹിൽ സ്റ്റേഷൻ'),
(26, 'Something yellow', 'कोई पीली चीज़', 'മഞ്ഞ നിറമുള്ള ഒരു സാധനം'),
(27, 'A board or card game', 'कोई बोर्ड या ताश का खेल', 'ഒരു ബോർഡ് ഗെയിം അല്ലെങ്കിൽ ചീട്ടുകളി'),
(28, 'An ice cream flavour', 'आइसक्रीम का कोई फ़्लेवर', 'ഒരു ഐസ്ക്രീം ഫ്ലേവർ'),
(29, 'A month', 'कोई महीना', 'ഒരു മാസം'),
(30, 'A planet', 'कोई ग्रह', 'ഒരു ഗ്രഹം'),
(31, 'A school subject', 'स्कूल का कोई विषय', 'ഒരു സ്കൂൾ വിഷയം'),
(32, 'A musical instrument', 'कोई वाद्य यंत्र', 'ഒരു സംഗീതോപകരണം'),
(33, 'Something you''d find in a bag', 'बैग में मिलने वाली कोई चीज़', 'ബാഗിൽ കാണുന്ന ഒരു സാധനം'),
(34, 'A bird', 'कोई पक्षी', 'ഒരു പക്ഷി'),
(35, 'A car brand', 'कोई कार ब्रांड', 'ഒരു കാർ ബ്രാൻഡ്'),
(36, 'A snack with tea', 'चाय के साथ कोई नाश्ता', 'ചായയുടെ കൂടെ ഒരു പലഹാരം'),
(37, 'A Bollywood actress', 'बॉलीवुड की कोई अभिनेत्री', 'ഒരു ബോളിവുഡ് നടി'),
(38, 'Something cold', 'कोई ठंडी चीज़', 'തണുപ്പുള്ള ഒരു സാധനം'),
(39, 'A room in a house', 'घर का कोई कमरा', 'വീട്ടിലെ ഒരു മുറി'),
(40, 'A word that means happy', 'ख़ुशी के लिए कोई शब्द', 'സന്തോഷം എന്നർത്ഥമുള്ള ഒരു വാക്ക്'),
(41, 'A weekend plan', 'वीकेंड का कोई प्लान', 'ഒരു വാരാന്ത്യ പ്ലാൻ'),
(42, 'Something that''s round', 'कोई गोल चीज़', 'ഉരുണ്ട ഒരു സാധനം'),
(43, 'A thing you''d save in a fire', 'आग लगने पर बचाने वाली कोई चीज़', 'തീപിടിത്തത്തിൽ രക്ഷിക്കുന്ന ഒരു സാധനം'),
(44, 'A gift idea', 'कोई तोहफ़ा', 'ഒരു സമ്മാനം'),
(45, 'A rainy day film', 'बारिश के दिन देखने वाली कोई फ़िल्म', 'മഴയുള്ള ദിവസം കാണാൻ ഒരു സിനിമ'),
(46, 'A type of shoe', 'किसी जूते का प्रकार', 'ഒരു തരം ചെരിപ്പ് അല്ലെങ്കിൽ ഷൂ'),
(47, 'A sweet you''d have at a wedding', 'शादी में खाई जाने वाली कोई मिठाई', 'കല്യാണത്തിന് കഴിക്കുന്ന ഒരു മധുരം'),
(48, 'Something you do when bored', 'बोर होने पर क्या करते हो', 'ബോറടിക്കുമ്പോൾ ചെയ്യുന്ന ഒരു കാര്യം');

revoke execute on function public.mind_start(uuid), public.mind_list(), public.mind_open(uuid), public.mind_answer(uuid, text[]), public.mind_claim(uuid, int) from public, anon;
grant execute on function public.mind_start(uuid), public.mind_list(), public.mind_open(uuid), public.mind_answer(uuid, text[]), public.mind_claim(uuid, int) to authenticated;
commit;
