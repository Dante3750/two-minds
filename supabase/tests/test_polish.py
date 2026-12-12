"""Daily Duel rank; reporters are told when a question they reported is taken out."""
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
def play(u, m, right=True):
    for r in range(7):
        rpc(u, 'get_round', m, r)
        pos = db.execute("select array_position(orders[%s:%s], 0::smallint) - 1 from matches where id = %s", (r * 4 + 1, r * 4 + 4, m)).fetchone()[0]
        rpc(u, 'submit_answer', m, r, pos if right else (pos + 1) % 4, 2000)
    rpc(u, 'finish_match', m, False)

P, Q = new_user('p@pol.dev'), new_user('q@pol.dev')
rpc(P, 'create_profile', 'pia_pol', 'Pia', '#ff6b5a'); rpc(Q, 'create_profile', 'quin_pol', 'Quin', '#ff6b5a')
mp = rpc(P, 'start_match', 'daily', 'daily', None, 1, 10000, None); play(P, mp['id'], True)
mq = rpc(Q, 'start_match', 'daily', 'daily', None, 1, 10000, None); play(Q, mq['id'], False)
rp, rq = rpc(P, 'daily_rank', mp['id']), rpc(Q, 'daily_rank', mq['id'])
check('daily rank counts everyone today', rp['of'] == rq['of'] and rp['of'] >= 2, (rp, rq))
check('the better score ranks higher', rp['rank'] < rq['rank'], (rp, rq))
check('no rank for someone else\'s match', rpc(Q, 'daily_rank', mp['id']) is None)

db.execute("insert into push_tokens (user_id, token) values (%s, 'tok-pia') on conflict do nothing", (P,))
qid = db.execute("select id from questions where status = 'live' limit 1").fetchone()[0]
db.execute("insert into reports (user_id, question_id, reason) values (%s, %s, 'wrong') on conflict do nothing", (P, qid))
db.execute("update questions set status = 'hidden' where id = %s", (qid,))
check('reporter is told the question was taken out', db.execute("select count(*) from push_outbox where user_id = %s and kind = 'fixed'", (P,)).fetchone()[0] == 1)
db.execute("update questions set status = 'live' where id = %s", (qid,))

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
