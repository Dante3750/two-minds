"""Leagues, streak freeze, live reactions, couple recap, invite reward, guests."""
import json, os, psycopg
DSN = f"host={os.environ.get('PGHOST', '/var/tmp/tmpg')} port={os.environ.get('PGPORT', '54329')} user=postgres dbname=twominds_test"
db = psycopg.connect(DSN, autocommit=True)
fails = []
def check(name, ok, extra=''):
    print(('PASS ' if ok else 'FAIL ') + name, extra if not ok else '')
    if not ok: fails.append(name)
def new_user(email, anon=False): return db.execute("insert into auth.users (email, is_anonymous) values (%s, %s) returning id", (email, anon)).fetchone()[0]
def rpc(u, fn, *args):
    ph = ', '.join(['%s'] * len(args))
    with db.transaction():
        db.execute("set local role authenticated"); db.execute("select set_config('request.jwt.claims', %s, true)", (json.dumps({'sub': str(u), 'role': 'authenticated'}),))
        r = db.execute(f"select public.{fn}({ph})", args).fetchone()
    return r[0] if r else None
def err(u, fn, *args):
    try: rpc(u, fn, *args); return None
    except psycopg.Error as e: return str(e).split('\n')[0]
def play_bot(u, topic='gk', right=True):
    m = rpc(u, 'start_match', 'bot', topic, None, 1, 10000, None)
    for r in range(7):
        rpc(u, 'get_round', m['id'], r)
        pos = db.execute("select array_position(orders[%s:%s], 0::smallint) - 1 from matches where id = %s", (r * 4 + 1, r * 4 + 4, m['id'])).fetchone()[0]
        rpc(u, 'submit_answer', m['id'], r, pos if right else (pos + 1) % 4, 2000)
    rpc(u, 'finish_match', m['id'], False)
    return m

# ---- leagues
L1, L2 = new_user('l1@more.dev'), new_user('l2@more.dev')
rpc(L1, 'create_profile', 'lena_more', 'Lena', '#ff6b5a'); rpc(L2, 'create_profile', 'leo_more', 'Leo', '#ff6b5a')
lg = rpc(L1, 'league')
check('not in a league before playing', lg['joined'] is False and lg['tier'] == 0)
play_bot(L1)
lg = rpc(L1, 'league')
check('a match puts you in this week\'s league', lg['joined'] and any(r['me'] and r['points'] > 0 for r in lg['rows']))
play_bot(L2)
lg = rpc(L1, 'league')
check('same group, ranked by XP', len(lg['rows']) >= 2 and lg['rows'][0]['points'] >= lg['rows'][1]['points'])
# next week: the winner goes up
db.execute("update league_members set week = week - 7 where user_id in (%s, %s)", (L1, L2))
db.execute("update league_members set points = 999999 where user_id = %s", (L1,))
db.execute("update league_members set tier = 0, grp = 999 where user_id in (%s, %s)", (L1, L2))
t1 = db.execute("select game.league_tier_for(%s)", (L1,)).fetchone()[0]; t2 = db.execute("select game.league_tier_for(%s)", (L2,)).fetchone()[0]
check('top of the group goes up a league', t1 == 1, t1)
check('the bottom of a small group stays', t2 == (1 if t2 == 1 else 0))
grp = db.execute("select week, tier, grp from league_members where user_id = %s", (L1,)).fetchone()
ids = [new_user(f'g{i}@more.dev') for i in range(20)]
for i, u in enumerate(ids):
    rpc(u, 'create_profile', f'gx{i}_more', f'G{i}', '#ff6b5a')
for u in ids:
    db.execute("select game.league_join(%s)", (u,))
groups = db.execute("select grp, count(*) from league_members where week = game.week_of() and tier = 0 group by grp order by grp").fetchall()
check('groups hold at most 20', all(c <= 20 for _, c in groups) and len(groups) >= 2, groups)

# ---- streak freeze
F = new_user('f@more.dev'); rpc(F, 'create_profile', 'finn_more', 'Finn', '#ff6b5a')
db.execute("update profiles set streak_cur = 5, streak_best = 5, streak_day = (now() at time zone 'utc')::date - 2 where id = %s", (F,))
check('freeze ready', rpc(F, 'my_profile')['freeze_ready'] is True)
play_bot(F)
p = db.execute("select streak_cur, freeze_used is not null from profiles where id = %s", (F,)).fetchone()
check('missing one day keeps the streak (freeze used)', p == (6, True), p)
check('freeze used up for the week', rpc(F, 'my_profile')['freeze_ready'] is False)
db.execute("update profiles set streak_cur = 6, streak_day = (now() at time zone 'utc')::date - 2 where id = %s", (F,))
play_bot(F)
check('a second miss in the same week resets', db.execute("select streak_cur from profiles where id = %s", (F,)).fetchone()[0] == 1)

# ---- reactions
R1, R2, R3 = new_user('r1@more.dev'), new_user('r2@more.dev'), new_user('r3@more.dev')
for u, n in ((R1, 'rina'), (R2, 'ravi'), (R3, 'rex')): rpc(u, 'create_profile', n + '_more', n.title(), '#ff6b5a')
rpc(R1, 'friend_request', 'ravi_more'); rpc(R2, 'friend_respond', R1, True)
m = rpc(R1, 'start_match', 'live', 'gk', R2, 1, 10000, None)
check('react in your match', rpc(R1, 'react', m['id'], '🔥') == 'ok')
check('only known emoji', err(R1, 'react', m['id'], 'x') is not None)
check('not in someone else\'s match', err(R3, 'react', m['id'], '😂') is not None)
rx = rpc(R2, 'reactions', m['id'], 0)
check('the other player sees it', [r['emoji'] for r in rx] == ['🔥'])
check('you don\'t get your own back', rpc(R1, 'reactions', m['id'], 0) == [])
check('only newer ones after a cursor', rpc(R2, 'reactions', m['id'], rx[-1]['id']) == [])
check('outsiders see nothing', rpc(R3, 'reactions', m['id'], 0) == [])

# ---- couple recap
rpc(R1, 'set_partner', R2); rpc(R2, 'set_partner', R1)
rpc(R1, 'send_note', 'hi ❤️', None)
rc = rpc(R1, 'couple_recap', None)
check('recap for a couple', rc and rc['partner']['name'] == 'Ravi' and rc['notes_me'] == 1, rc)
check('no recap without a partner', rpc(R3, 'couple_recap', None) is None)

# ---- invite reward
I1, I2 = new_user('i1@more.dev'), new_user('i2@more.dev')
rpc(I1, 'create_profile', 'ivy_more', 'Ivy', '#ff6b5a'); rpc(I2, 'create_profile', 'ian_more', 'Ian', '#ff6b5a')
code = db.execute("select code from profiles where id = %s", (I1,)).fetchone()[0]
check('wrong code', rpc(I2, 'claim_invite', 'zzzzzz') == 'not_found')
check('not your own', rpc(I1, 'claim_invite', code) == 'self')
check('claim a friend\'s code', rpc(I2, 'claim_invite', code.upper()) == 'ok')
check('now friends', db.execute("select game.are_friends(%s, %s)", (I1, I2)).fetchone()[0])
check('both get the badge', all('squad' in db.execute("select badges from profiles where id = %s", (u,)).fetchone()[0] for u in (I1, I2)))
check('only once', rpc(I2, 'claim_invite', code) == 'already')
check('heart frame allowed', rpc(I2, 'update_profile', None, None, 'heart') is not None)
db.execute("update profiles set created_at = now() - interval '30 days' where id = %s", (I1,))
check('old accounts can\'t claim', rpc(I1, 'claim_invite', db.execute("select code from profiles where id = %s", (I2,)).fetchone()[0]) == 'too_late')

# ---- guests
G = new_user(None, anon=True); rpc(G, 'create_profile', 'guest_more', 'Guest', '#ff6b5a')
check('guest flagged', rpc(G, 'my_profile')['guest'] is True and rpc(I1, 'my_profile')['guest'] is False)
play_bot(G)
check('guests play and level up', db.execute("select xp from profiles where id = %s", (G,)).fetchone()[0] > 0)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
