"""Rematch: the person you just played (even a stranger), never someone blocked; the invite says it's a rematch."""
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

A, B, C = (new_user(f'{n}@rematch.dev') for n in ('a', 'b', 'c'))
for u, n in ((A, 'ava_re'), (B, 'ben_re'), (C, 'cal_re')): rpc(u, 'create_profile', n, n.split('_')[0].title(), '#ff6b5a')
rpc(A, 'save_push_token', 'tok-ava-' + 'x' * 30); rpc(B, 'save_push_token', 'tok-ben-' + 'y' * 30)

# A and B meet in quick match (strangers)
check('B waits', rpc(B, 'quick_match', 'space', 10000) is None)
q = rpc(A, 'quick_match', 'space', 10000)
check('quick match made', q is not None)
check('strangers cannot invite each other out of nowhere', 'friends' in (err(A, 'start_match', 'live', 'space', B, 1, 10000, None) or ''))
db.execute("select public.claim_push()")
r = rpc(A, 'start_match', 'live', 'space', B, 1, 10000, q['id'])
check('rematch the stranger you just played', r is not None and r['mode'] == 'live')
check('rematch is remembered', db.execute("select rematch_of from matches where id = %s", (r['id'],)).fetchone()[0] is not None)
rows = db.execute("select public.claim_push()").fetchone()[0]
check('the invite says it is a rematch', len(rows) == 1 and rows[0]['kind'] == 'live_invite' and rows[0]['data'].get('rematch') == '1', rows)
check('cannot borrow someone else match for a rematch', 'friends' in (err(C, 'start_match', 'live', 'space', A, 1, 10000, q['id']) or ''))
rpc(B, 'block_player', A)
check('no rematch with someone who blocked you', 'friends' in (err(A, 'start_match', 'live', 'space', B, 1, 10000, q['id']) or ''))

# an ordinary invite between friends is not a rematch
rpc(A, 'friend_request', '@cal_re'); rpc(C, 'friend_respond', A, True)
rpc(C, 'save_push_token', 'tok-cal-' + 'z' * 30); db.execute("select public.claim_push()")
rpc(A, 'start_match', 'live', 'space', C, 1, 10000, None)
rows = db.execute("select public.claim_push()").fetchone()[0]
check('a normal invite is not marked as a rematch', len(rows) == 1 and 'rematch' not in rows[0]['data'], rows)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
