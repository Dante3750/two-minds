"""my_inbox names who sent a friend request and tells the sender when it was accepted."""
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
        return db.execute(f"select public.{fn}({ph})", args).fetchone()[0]

A, B, C = (new_user(f'{n}@news.dev') for n in ('a', 'b', 'c'))
for u, n in ((A, 'amy_news'), (B, 'ben_news'), (C, 'cal_news')): rpc(u, 'create_profile', n, n.split('_')[0].title(), '#ff6b5a')

check('nothing yet', rpc(B, 'my_inbox')['request_from'] == [] and rpc(A, 'my_inbox')['accepted'] == [])
rpc(A, 'friend_request', 'ben_news'); rpc(C, 'friend_request', 'ben_news')
ib = rpc(B, 'my_inbox')
check('receiver sees who asked', sorted(x['username'] for x in ib['request_from']) == ['amy_news', 'cal_news'] and ib['requests'] == 2)
check('sender sees nothing accepted yet', rpc(A, 'my_inbox')['accepted'] == [])
rpc(B, 'friend_respond', A, True)
acc = rpc(A, 'my_inbox')['accepted']
check('sender is told it was accepted', [x['username'] for x in acc] == ['ben_news'] and acc[0]['id'] == str(B))
check('accepter is not told about their own accept', rpc(B, 'my_inbox')['accepted'] == [])
check('request list shrinks after accepting', [x['username'] for x in rpc(B, 'my_inbox')['request_from']] == ['cal_news'])
rpc(B, 'friend_respond', C, False)
check('a declined request is not "accepted"', rpc(C, 'my_inbox')['accepted'] == [])
db.execute("update friendships set accepted_at = now() - interval '4 days' where requester = %s", (A,))
check('old accepts drop off after 3 days', rpc(A, 'my_inbox')['accepted'] == [])

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
