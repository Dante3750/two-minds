"""People you've played: suggested friends."""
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
A, B, C = new_user('a@sugg.dev'), new_user('b@sugg.dev'), new_user('c@sugg.dev')
rpc(A, 'create_profile', 'ann_sg', 'Ann', '#ff6b5a'); rpc(B, 'create_profile', 'bob_sg', 'Bob', '#ff6b5a'); rpc(C, 'create_profile', 'cy_sg', 'Cy', '#ff6b5a')
check('nothing before playing anyone', [x['card'] for x in rpc(A, 'friend_suggestions')] == [])
# A and B become friends so they can share a card game; C played A in a card game too, via a game row
rpc(A, 'friend_request', 'bob_sg'); rpc(B, 'friend_respond', A, True)
db.execute("insert into card_games (kind, seats, names, turn, state, scores, created_by) values ('war', array[%s, %s]::uuid[], array['Ann','Cy'], 0, '{}', array[0,0], %s)", (A, C, A))
s = [x['card'] for x in rpc(A, 'friend_suggestions')]
names = [x.get('name') for x in s]
check('someone you played shows up', 'Cy' in names, s)
check('friends are not suggested', 'Bob' not in names, s)
db.execute("insert into blocks (user_id, blocked_id) values (%s, %s)", (C, A))
check('blocked people are not suggested', [x for x in [x['card'] for x in rpc(A, 'friend_suggestions')] if x.get('name') == 'Cy'] == [])
print('FAILED:', fails if fails else 'none')
