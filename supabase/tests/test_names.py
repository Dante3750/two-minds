"""Name filter: rude names refused in English, Hindi and Malayalam (tricks included); ordinary names pass."""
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
def rude(t): return db.execute("select game.is_rude(%s)", (t,)).fetchone()[0]

for t in ['FuuuCK boy', 'f*ck', 'sh1thead', 'B1TCH', 'Chutiya Raj', 'b.h.e.n.c.h.o.d', 'मादरचोद', 'चूतिया', 'മൈരൻ', 'thayoli', 'TH4Y0L1', 'pussy cat']:
    check(f'refused: {t}', rude(t))
for t in ['Ananya', 'Rohan', 'Poornima', 'Ashita', 'Peacock', 'Randi', 'Kutti', 'Kunnamkulam', 'Laudable', 'Fukrey fan', 'therapist', 'Dickson',
          'Glass', 'Shitij', 'Assam', 'Sussex', 'अनन्या', 'രോഹൻ', 'ദിവ്യ', 'Puri', 'Myra', 'amy_replay', 'Lodha']:
    check(f'allowed: {t}', not rude(t))

A = new_user('a@names.dev')
check('rude display name refused at sign-up', 'different name' in (err(A, 'create_profile', 'ok_name', 'Chutiya', '#ff6b5a') or ''))
check('rude username refused at sign-up', 'different username' in (err(A, 'create_profile', 'big_fuck', 'Ava', '#ff6b5a') or ''))
check('normal sign-up works', rpc(A, 'create_profile', 'ava_names', 'Ava', '#ff6b5a')['name'] == 'Ava')
check('rude name refused when editing', 'different name' in (err(A, 'update_profile', 'bitch', None, None) or ''))
check('changing only the colour still works', rpc(A, 'update_profile', None, '#38d6ff', None)['color'] == '#38d6ff')
check('players cannot use the filter or read the list', err(A, 'is_rude', 'x') is not None)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
