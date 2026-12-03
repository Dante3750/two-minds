"""Couple features: partners, 'Us today', streaks, notes, inbox. Run after test_game.py (same database)."""
import json, os, psycopg
import importlib.util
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
        db.execute("set local role authenticated")
        db.execute("select set_config('request.jwt.claims', %s, true)", (json.dumps({'sub': str(u), 'role': 'authenticated'}),))
        cur = db.execute(f"select public.{fn}({ph})", args); r = cur.fetchone()
    return r[0] if r else None
def err(u, fn, *args):
    try: rpc(u, fn, *args); return None
    except psycopg.Error as e: return str(e).split('\n')[0]

X, Y, Z = (new_user(f'{n}@couple.dev') for n in ('x', 'y', 'z'))
px = rpc(X, 'create_profile', 'xavi', 'Xavi', '#ff6b5a'); rpc(Y, 'create_profile', 'yara', 'Yara', '#c77dff'); rpc(Z, 'create_profile', 'zoe', 'Zoe', '#38d6ff')
check('prompts loaded', db.execute("select count(*) from couple_prompts").fetchone()[0] >= 30)
check('partner must be a friend', 'friend' in (err(X, 'set_partner', Y) or ''))
rpc(X, 'friend_request', '@yara'); rpc(Y, 'friend_respond', X, True)
c = rpc(X, 'set_partner', Y)
check('one-sided pick waits', c['partner'] is None and c['picked']['name'] == 'Yara' and c['today'] is None)
cy = rpc(Y, 'my_couple')
check('they see who picked them', [p['name'] for p in cy['picked_me']] == ['Xavi'])
cy = rpc(Y, 'set_partner', X)
check('mutual pick makes partners', cy['partner']['name'] == 'Xavi' and len(cy['today']['prompts']) == 3)
cx = rpc(X, 'my_couple')
check('same three prompts for both', [p['q'] for p in cx['today']['prompts']] == [p['q'] for p in cy['today']['prompts']])
check('notes need a partner', 'partner' in (err(Z, 'send_note', 'hi', None) or ''))
check('answers must be complete', 'three' in (err(X, 'couple_answer', [0, 1], [0, 1, 2]) or ''))
cx = rpc(X, 'couple_answer', [0, 1, 2], [3, 3, 3])
check('no reveal until both answer', cx['today']['answered'] and cx['today']['reveal'] is None and not cx['today']['partner_answered'])
ib = rpc(Y, 'my_inbox')
check('partner sees "your turn" in inbox', ib['partner_waiting'] is True)
check('cannot answer twice', 'already' in (err(X, 'couple_answer', [0, 0, 0], [0, 0, 0]) or ''))
cy = rpc(Y, 'couple_answer', [3, 0, 0], [0, 1, 1])   # guesses X: 2 right; X guessed Y (3,3,3): 1 right
r = cy['today']['reveal']
check('reveal shows both sides', r['their_self'] == [0, 1, 2] and r['my_guess'] == [0, 1, 1])
check('streak and score counted', cy['streak'] == 1 and cy['days'] == 1 and cy['matched'] == 3 and cy['asked'] == 6, cy)
check('inbox clears after answering', rpc(Y, 'my_inbox')['partner_waiting'] is False)
# yesterday's streak carries on
db.execute("update couple_stats set last_day = last_day - 1, streak_cur = 4, streak_best = 4")
db.execute("delete from couple_days")
rpc(X, 'my_couple'); rpc(X, 'couple_answer', [0, 0, 0], [0, 0, 0]); c = rpc(Y, 'couple_answer', [0, 0, 0], [0, 0, 0])
check('streak continues from yesterday', c['streak'] == 5 and c['best'] == 5 and c['days'] == 2, c)
db.execute("update couple_stats set last_day = last_day - 3")
check('a missed day shows streak 0', rpc(X, 'my_couple')['streak'] == 0)
# notes
c = rpc(X, 'send_note', '  Good game ❤️ ', None)
check('note sent', c['notes'][0]['body'] == 'Good game ❤️' and c['notes'][0]['mine'])
ib = rpc(Y, 'my_inbox')
check('note shows in inbox', len(ib['notes']) == 1 and ib['notes'][0]['from']['name'] == 'Xavi')
rpc(Y, 'read_notes')
check('read notes leave the inbox', rpc(Y, 'my_inbox')['notes'] == [])
check('empty note refused', '280' in (err(X, 'send_note', '   ', None) or ''))
check('strangers cannot read notes', rpc(Z, 'my_couple')['notes'] == [])
try:
    with db.transaction():
        db.execute("set local role authenticated"); db.execute("select * from notes"); ok = False
except psycopg.Error: ok = True
check('notes table is private', ok)
# un-pairing
c = rpc(Y, 'set_partner', None)
check('un-pairing ends the couple', c['partner'] is None and rpc(X, 'my_couple')['partner'] is None)
print('FAILED:', fails or 'none')
if fails: raise SystemExit(1)
