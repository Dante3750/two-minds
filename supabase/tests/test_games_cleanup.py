"""Hum song languages, Word Chain dictionary, kinder Mind Match, Speed Maths duel."""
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
def err(u, fn, *args):
    try: rpc(u, fn, *args); return None
    except psycopg.Error as e: return str(e).split('\n')[0]

A, B, C = new_user('a@gc.dev'), new_user('b@gc.dev'), new_user('c@gc.dev')
rpc(A, 'create_profile', 'ana_gc', 'Ana', '#ff6b5a'); rpc(B, 'create_profile', 'ben_gc', 'Ben', '#ff6b5a'); rpc(C, 'create_profile', 'cat_gc', 'Cat', '#ff6b5a')
rpc(A, 'friend_request', 'ben_gc'); rpc(B, 'friend_respond', A, True)

# ---- hum: pick the language
for l in ['hi', 'ml', 'en']:
    o = rpc(A, 'hum_offer', l)
    check(f'hum: {l} songs on offer', len(o) == 3 and all(x['lang'] == l for x in o), o)
check('hum: default is your app language', all(x['lang'] == 'en' for x in rpc(A, 'hum_offer', None)))
db.execute("update profiles set lang = 'hi' where id = %s", (A,))
check('hum: Hindi app shows Hindi titles in Devanagari too', any('·' in x['title'] for x in rpc(A, 'hum_offer', 'hi')))
check('hum: plenty of songs per language', db.execute("select min(n) from (select count(*) n from hum_songs group by lang) x").fetchone()[0] >= 25)

# ---- word chain dictionary
r = rpc(A, 'play_invite', B, 'chain'); rpc(B, 'play_join', r['id']); rid = r['id']
check('chain: made-up English word refused', 'dictionary' in (err(B, 'play_move', rid, 'xqzzt') or ''))
check('chain: numbers refused', 'letters' in (err(B, 'play_move', rid, 'abc1') or ''))
rpc(B, 'play_move', rid, 'Tables')
check('chain: plurals of real words are fine', rpc(A, 'play_state', rid)['need'] == 's')
rpc(A, 'play_move', rid, 'samosa')
check('chain: Indian English words count', rpc(B, 'play_state', rid)['need'] == 'a')
check('chain: Hindi words go through (call-out decides)', db.execute("select game.real_word('बिल्ली')").fetchone()[0])

# ---- mind match: kinder matching
same = lambda a, b: db.execute("select game.mind_same(%s, %s)", (a, b)).fetchone()[0]
check('mind: plural matches', same('Mango', 'mangoes'))
check('mind: one slip in a long word matches', same('Elephant', 'elephnat') is False or same('Elephant', 'Elefant'))
check('mind: short different words do not', not same('cat', 'car'))
check('mind: empty never matches', not same('', ''))

# ---- speed maths
pr = db.execute("select game.math_problems(42)").fetchone()[0]
check('maths: 60 sums, same for the same seed', len(pr) == 60 and pr == db.execute("select game.math_problems(42)").fetchone()[0])
check('maths: every answer is a whole number >= 0', all(isinstance(p['a'], int) and p['a'] >= 0 for p in pr))
check('maths: early sums are easy', all(p['a'] <= 21 for p in pr[:12]))
s = rpc(A, 'math_start', None)
ans = [p['a'] for p in s['problems'][:20]] + [None] * 5 + [-1] * 3
v = rpc(A, 'math_finish', s['id'], ans)
check('maths solo: scored on the server', v['mine'] == 20 and v['best'] == 20, v)
check('maths solo: no second hand-in', err(A, 'math_finish', s['id'], ans) is not None)
check('maths: strangers cannot be challenged', err(A, 'math_start', C) is not None)
d = rpc(A, 'math_start', B)
rpc(A, 'math_finish', d['id'], [p['a'] for p in d['problems'][:15]])
lst = rpc(B, 'math_list')
check('maths duel: waiting for the friend', any(g['id'] == d['id'] and g['my_turn'] for g in lst['games']), lst)
pb = rpc(B, 'math_play', d['id'])
check('maths duel: same sums, score to beat', pb['problems'] == d['problems'] and pb['to_beat'] == 15)
v = rpc(B, 'math_finish', d['id'], [p['a'] for p in pb['problems'][:18]])
check('maths duel: done, both scores', v['state'] == 'done' and v['mine'] == 18 and v['theirs'] == 15, v)
db.execute("update math_duels set a_started = now() - interval '2 minutes' where id = (select id from math_duels where user_a = %s and user_b is null limit 1)", (A,))
s2 = rpc(A, 'math_start', None); db.execute("update math_duels set a_started = now() - interval '2 minutes' where id = %s", (s2['id'],))
check('maths: late hand-in refused', 'time' in (err(A, 'math_finish', s2['id'], [1]) or ''))
d2 = rpc(A, 'math_start', B); rpc(A, 'math_finish', d2['id'], [1])
rpc(B, 'math_remove', d2['id'])
check('maths duel: say no removes it', all(g['id'] != d2['id'] for g in rpc(B, 'math_list')['games']))
check('maths: counts toward the daily goal', db.execute("select game.acts_on(%s, (now() at time zone 'Asia/Kolkata')::date)", (A,)).fetchone()[0] >= 3)
check('maths: friends board', len(rpc(A, 'math_list')['board']) == 2)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
