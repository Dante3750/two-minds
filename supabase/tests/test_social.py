"""Friends' activity, change username, download my data, anniversary."""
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
def play(u, m):
    for r in range(7):
        rpc(u, 'get_round', m, r)
        pos = db.execute("select array_position(orders[%s:%s], 0::smallint) - 1 from matches where id = %s", (r * 4 + 1, r * 4 + 4, m)).fetchone()[0]
        rpc(u, 'submit_answer', m, r, pos, 1500)
    rpc(u, 'finish_match', m, False)

A, B, C = new_user('a@soc.dev'), new_user('b@soc.dev'), new_user('c@soc.dev')
rpc(A, 'create_profile', 'avi_soc', 'Avi', '#ff6b5a'); rpc(B, 'create_profile', 'bea_soc', 'Bea', '#ff6b5a'); rpc(C, 'create_profile', 'cal_soc', 'Cal', '#ff6b5a')
rpc(A, 'friend_request', 'bea_soc'); rpc(B, 'friend_respond', A, True)
m = rpc(B, 'start_match', 'bot', 'gk', None, 1, 10000, None); play(B, m['id'])
mc = rpc(C, 'start_match', 'bot', 'gk', None, 1, 10000, None); play(C, mc['id'])
feed = rpc(A, 'friend_feed')
check('a friend\'s perfect game shows in my feed', any(e['who']['name'] == 'Bea' and e['kind'] == 'perfect' for e in feed), feed)
check('strangers don\'t show', not any(e['who']['name'] == 'Cal' for e in feed))

check('change username', rpc(A, 'change_username', 'avi_new') == 'ok' and db.execute("select username from profiles where id = %s", (A,)).fetchone()[0] == 'avi_new')
check('only once a month', rpc(A, 'change_username', 'avi_again') == 'too_soon')
check('taken names refused', rpc(B, 'change_username', 'avi_new') == 'taken')
check('bad names refused', rpc(B, 'change_username', 'A B') == 'invalid')

d = rpc(A, 'export_my_data')
check('my data: profile, friends, matches', d['profile']['username'] == 'avi_new' and len(d['friends']) == 1 and 'matches' in d and 'is_admin' not in d['profile'])

check('no anniversary without a partner', err(A, 'set_anniversary', '2023-02-14') is not None)
rpc(A, 'set_partner', B); rpc(B, 'set_partner', A)
rpc(A, 'set_anniversary', '2023-02-14')
check('both partners see the anniversary', str(rpc(B, 'my_anniversary')) == '2023-02-14')

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
