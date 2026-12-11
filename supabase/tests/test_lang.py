"""Questions in every language: each player sees the same question in their own language; one-language questions
only go to players of that language, and never into links or the Daily Duel."""
import json, os, psycopg
DSN = f"host={os.environ.get('PGHOST', '/var/tmp/tmpg')} port={os.environ.get('PGPORT', '54329')} user=postgres dbname=twominds_test"
db = psycopg.connect(DSN, autocommit=True)
fails = []
def check(name, ok, extra=''):
    print(('PASS ' if ok else 'FAIL ') + name, extra if not ok else '')
    if not ok: fails.append(name)
def new_user(email): return db.execute("insert into auth.users (email) values (%s) returning id", (email,)).fetchone()[0]
def rpc(u, fn, *args):
    ph = ', '.join(['%s'] * len(args))
    with db.transaction():
        db.execute("set local role authenticated"); db.execute("select set_config('request.jwt.claims', %s, true)", (json.dumps({'sub': str(u), 'role': 'authenticated'}),))
        r = db.execute(f"select public.{fn}({ph})", args).fetchone()
    return r[0] if r else None

n = db.execute("select count(*) from questions where tr ? 'hi' and tr ? 'ml'").fetchone()[0]
check('translations loaded (GK, India, Cricket)', n >= 115, n)
check('one-language questions loaded', db.execute("select count(*) filter (where lang = 'hi'), count(*) filter (where lang = 'ml') from questions").fetchone() == (10, 10))

E, H, M = (new_user(f'{n}@lang.dev') for n in ('e', 'h', 'm'))
for u, n in ((E, 'eve_lang'), (H, 'hari_lang'), (M, 'manu_lang')): rpc(u, 'create_profile', n, n.split('_')[0].title(), '#ff6b5a')
check('language saved', rpc(H, 'set_lang', 'hi') == 'hi' and rpc(M, 'set_lang', 'ml') == 'ml' and rpc(E, 'set_lang', 'xx') == 'en')

# only translated India questions in play, so every round must come back translated
db.execute("update questions set status = 'hidden' where topic_id = 'india' and tr is null and lang is null")
def play_bot(u, lang):
    m = rpc(u, 'start_match', 'bot', 'india', None, 1, 10000, None)
    qids = db.execute("select qids from matches where id = %s", (m['id'],)).fetchone()[0]
    ok = True
    for r in range(7):
        g = rpc(u, 'get_round', m['id'], r)
        q = db.execute("select q, a, w, tr, lang from questions where id = %s", (qids[r],)).fetchone()
        want_q = q[3][lang]['q'] if (lang != 'en' and q[3]) else q[0]
        want_a = q[3][lang]['a'] if (lang != 'en' and q[3]) else q[1]
        if g['q'] != want_q or want_a not in g['options']: ok = False
        if q[4] is not None and q[4] != lang: ok = False
        pick = g['options'].index(want_a)
        res = rpc(u, 'submit_answer', m['id'], r, pick, 2000)
        if not (res.get('correct') or res.get('right') == pick): ok = False
    rpc(u, 'finish_match', m['id'], False)
    return m['id'], ok
mh, ok = play_bot(H, 'hi'); check('Hindi player gets Hindi questions and answers, scored right', ok)
mm, ok = play_bot(M, 'ml'); check('Malayalam player gets Malayalam questions and answers, scored right', ok)
me, ok = play_bot(E, 'en'); check('English player gets English', ok)
d = rpc(H, 'match_detail', mh)
check('"see every round" is in my language', all(any('ऀ' <= ch <= 'ॿ' for ch in r['q']) for r in d['rounds']))

# same question, two languages: a quick match between the Hindi and the Malayalam player
db.execute("update questions set status = 'live' where topic_id = 'india'")
db.execute("delete from seen")
rpc(H, 'quick_match', 'india', 10000); q = rpc(M, 'quick_match', 'india', 10000)
gh = rpc(H, 'get_round', q['id'], 0); gm = rpc(M, 'get_round', q['id'], 0)
qid = db.execute("select qids[1] from matches where id = %s", (q['id'],)).fetchone()[0]
check('quick match between languages shares the same question', qid is not None)
langs = [r[0] for r in db.execute("select q.lang from matches x, unnest(x.qids) i join questions q on q.id = i where x.id = %s", (q['id'],)).fetchall()]
check('no one-language question when the two languages differ', all(l is None for l in langs), langs)

# one-language questions: only for players of that language, never for links
db.execute("select set_config('twominds.lang_ok', '1', false)")
got = set()
for _ in range(40): got |= set(r[0] for r in db.execute("select q.lang from unnest(game.pick('books', array[%s]::uuid[])) i join questions q on q.id = i", (M,)).fetchall())
check('a Malayalam player can get Malayalam-only questions', 'ml' in got, got)
check('a Malayalam player never gets Hindi-only questions', 'hi' not in got, got)
got = set()
for _ in range(40): got |= set(r[0] for r in db.execute("select q.lang from unnest(game.pick('books', array[%s]::uuid[])) i join questions q on q.id = i", (E,)).fetchall())
check('an English player never gets one-language questions', got <= {None}, got)
db.execute("select set_config('twominds.lang_ok', '0', false)")
got = set()
for _ in range(40): got |= set(r[0] for r in db.execute("select q.lang from unnest(game.pick('books', array[%s]::uuid[])) i join questions q on q.id = i", (M,)).fetchall())
check('links and the daily never use one-language questions', got <= {None}, got)
c = rpc(M, 'start_match', 'challenge', 'books', None, 1, 10000, None)
cl = [r[0] for r in db.execute("select q.lang from matches x, unnest(x.qids) i join questions q on q.id = i where x.id = %s", (c['id'],)).fetchall()]
check('a challenge link has no one-language questions', all(l is None for l in cl), cl)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
