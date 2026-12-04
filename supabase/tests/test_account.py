"""Delete my account removes the person and their data, and nobody else's."""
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
        if u: db.execute("set local role authenticated"); db.execute("select set_config('request.jwt.claims', %s, true)", (json.dumps({'sub': str(u), 'role': 'authenticated'}),))
        else: db.execute("set local role anon")
        r = db.execute(f"select public.{fn}({ph})", args).fetchone()
    return r[0] if r else None
K, L = new_user('k@del.dev'), new_user('l@del.dev')
rpc(K, 'create_profile', 'kay_del', 'Kay', '#ff6b5a'); rpc(L, 'create_profile', 'lee_del', 'Lee', '#38d6ff')
rpc(K, 'friend_request', '@lee_del'); rpc(L, 'friend_respond', K, True)
rpc(K, 'start_match', 'bot', 'gk', None, 1, 10000, None)
try: rpc(None, 'delete_account'); anon_ok = False
except psycopg.Error: anon_ok = True
check('signed-out callers cannot delete', anon_ok)
check('delete returns deleted', rpc(K, 'delete_account') == 'deleted')
check('sign-in removed', db.execute("select count(*) from auth.users where id = %s", (K,)).fetchone()[0] == 0)
check('profile removed', db.execute("select count(*) from profiles where id = %s", (K,)).fetchone()[0] == 0)
check('matches removed', db.execute("select count(*) from match_players where user_id = %s", (K,)).fetchone()[0] == 0)
check('friendship removed', db.execute("select count(*) from friendships where %s in (user_a, user_b)", (K,)).fetchone()[0] == 0)
check('the friend is untouched', db.execute("select count(*) from profiles where id = %s", (L,)).fetchone()[0] == 1)
print('FAILED:', fails or 'none')
if fails: raise SystemExit(1)
