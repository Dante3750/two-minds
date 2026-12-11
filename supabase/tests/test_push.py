"""Instant notifications: phone addresses, and what lands in the outbox for each event."""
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
def claim(): return db.execute("select public.claim_push()").fetchone()[0]
def kinds(rows, who_tokens=None): return sorted(r['kind'] for r in rows)

A, B, C = (new_user(f'{n}@push.dev') for n in ('a', 'b', 'c'))
for u, n in ((A, 'ann_push'), (B, 'bob_push'), (C, 'cat_push')): rpc(u, 'create_profile', n, n.split('_')[0].title(), '#ff6b5a')
TA, TB = 'tok-ann-' + 'x' * 30, 'tok-bob-' + 'y' * 30

check('short token refused', err(A, 'save_push_token', 'abc') is not None)
def anon_err(fn, *args):
    try:
        with db.transaction():
            db.execute("set local role anon"); db.execute(f"select public.{fn}({', '.join(['%s'] * len(args))})", args)
        return None
    except psycopg.Error as e: return str(e)
check('anon cannot save a token', 'permission' in (anon_err('save_push_token', TA) or ''))
rpc(A, 'save_push_token', TA); rpc(B, 'save_push_token', TB)
check('tokens saved', db.execute("select count(*) from push_tokens").fetchone()[0] == 2)
check('tokens table not readable by players', 'permission' in (err(A, 'claim_push') or ''))

# friend request and accept
rpc(A, 'friend_request', '@bob_push')
rows = claim()
check('friend request notifies the other player', len(rows) == 1 and rows[0]['kind'] == 'friend_request' and rows[0]['tokens'] == [TB]
      and rows[0]['data']['name'] == 'Ann' and rows[0]['data']['key'] == 'q:' + str(A), rows)
check('claimed rows are not sent twice', claim() == [])
rpc(B, 'friend_respond', A, True)
rows = claim()
check('accept notifies the one who asked', len(rows) == 1 and rows[0]['kind'] == 'friend_accepted' and rows[0]['tokens'] == [TA]
      and rows[0]['data']['name'] == 'Bob' and rows[0]['data']['key'] == 'a:' + str(B), rows)

# no phone, no notification
rpc(C, 'friend_request', '@ann_push')
rows = claim()
check('request to a player with a phone', [r['kind'] for r in rows] == ['friend_request'] and rows[0]['tokens'] == [TA])
rpc(A, 'friend_respond', C, True)
check('accept for a player without a phone queues nothing', claim() == [])

# challenge: Ann challenges Bob, plays it, Bob is told; Bob plays, Ann gets the result
m = rpc(A, 'start_match', 'challenge', 'space', B, 1, 10000, None)
check('nothing until the challenger has played', claim() == [])
for r in range(7): rpc(A, 'get_round', m['id'], r); rpc(A, 'submit_answer', m['id'], r, 0, 3000)
rpc(A, 'finish_match', m['id'], False)
rows = claim()
check('challenge reaches the friend once the challenger is done', [r['kind'] for r in rows] == ['challenge'] and rows[0]['tokens'] == [TB]
      and rows[0]['data']['match'] == m['id'] and rows[0]['data']['key'] == 'c:' + m['id'], rows)
rpc(B, 'join_match', m['id'])
for r in range(7): rpc(B, 'get_round', m['id'], r); rpc(B, 'submit_answer', m['id'], r, 1, 4000)
rpc(B, 'finish_match', m['id'], False)
rows = claim()
mine = db.execute("select score from match_players where match_id = %s and user_id = %s", (m['id'], A)).fetchone()[0]
theirs = db.execute("select score from match_players where match_id = %s and user_id = %s", (m['id'], B)).fetchone()[0]
check('result reaches the challenger with both scores', [r['kind'] for r in rows] == ['result'] and rows[0]['tokens'] == [TA]
      and rows[0]['data']['score'] == str(theirs) and rows[0]['data']['my'] == str(mine) and rows[0]['data']['name'] == 'Bob', rows)

# live invite
lm = rpc(B, 'start_match', 'live', 'space', A, 1, 10000, None)
rows = claim()
check('live invite is instant', [r['kind'] for r in rows] == ['live_invite'] and rows[0]['tokens'] == [TA] and rows[0]['data']['name'] == 'Bob', rows)

# couple: partner answered, then a love note
rpc(A, 'set_partner', B); rpc(B, 'set_partner', A); rpc(A, 'my_couple'); claim()
rpc(A, 'couple_answer', [0, 1, 2], [0, 0, 0])
rows = claim()
check('partner hears that it is their turn', [r['kind'] for r in rows] == ['partner_answered'] and rows[0]['tokens'] == [TB], rows)
rpc(B, 'couple_answer', [0, 0, 0], [0, 1, 2])
check('the second answer does not nag the first', claim() == [])
rpc(B, 'send_note', 'Good game ❤️', None)
rows = claim()
check('love note arrives with its text', [r['kind'] for r in rows] == ['note'] and rows[0]['data']['body'] == 'Good game ❤️' and rows[0]['tokens'] == [TA], rows)

# blocked players can't reach you (block ends the friendship and stops requests)
rpc(C, 'block_player', A)
check('blocked: request refused, nothing queued', rpc(A, 'friend_request', '@cat_push') == 'not_found' and claim() == [])

# phones move and go away
rpc(B, 'save_push_token', TA)
check('a phone that changes account moves over', db.execute("select user_id from push_tokens where token = %s", (TA,)).fetchone()[0] == B)
rpc(B, 'drop_my_push_token', TA)
check('sign-out removes the phone', db.execute("select count(*) from push_tokens where token = %s", (TA,)).fetchone()[0] == 0)
check('someone else cannot remove my phone', rpc(A, 'drop_my_push_token', TB) == 'dropped' and db.execute("select count(*) from push_tokens where token = %s", (TB,)).fetchone()[0] == 1)
db.execute("select public.drop_push_token(%s)", (TB,))
check('the sender removes dead phones', db.execute("select count(*) from push_tokens").fetchone()[0] == 0)
check('old outbox rows are cleaned up', claim() == [])

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
