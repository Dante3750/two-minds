"""One 50-50 per match (hides two wrong answers, never the right one) and a fact after each answer, in your language."""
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

check('facts loaded', db.execute("select count(*) from questions where fact is not null and tr->'hi' ? 'f' and tr->'ml' ? 'f'").fetchone()[0] >= 115)
E, H = new_user('e@life.dev'), new_user('h@life.dev')
rpc(E, 'create_profile', 'eli_life', 'Eli', '#ff6b5a'); rpc(H, 'create_profile', 'hema_life', 'Hema', '#ff6b5a'); rpc(H, 'set_lang', 'hi')
db.execute("update questions set status = 'hidden' where topic_id = 'cricket' and fact is null")

m = rpc(E, 'start_match', 'bot', 'cricket', None, 1, 10000, None)
check('no 50-50 before the round is on screen', err(E, 'use_fifty', m['id'], 0) is not None)
g = rpc(E, 'get_round', m['id'], 0)
right_pos = db.execute("select array_position(orders[1:4], 0::smallint) - 1 from matches where id = %s", (m['id'],)).fetchone()[0]
f = rpc(E, 'use_fifty', m['id'], 0)
check('50-50 hides two answers', len(f['hide']) == 2 and len(set(f['hide'])) == 2 and all(0 <= i <= 3 for i in f['hide']))
check('never the right one', right_pos not in f['hide'], (right_pos, f))
check('fact hidden until you answer', rpc(E, 'round_fact', m['id'], 0) is None)
rpc(E, 'submit_answer', m['id'], 0, right_pos, 2000)
fe = rpc(E, 'round_fact', m['id'], 0)
check('fact after answering, in English', fe is not None and all(ord(c) < 0x900 for c in fe), fe)
g = rpc(E, 'get_round', m['id'], 1)
check('only one 50-50 per match', 'already' in (err(E, 'use_fifty', m['id'], 1) or ''))
check('someone else cannot use mine', err(H, 'use_fifty', m['id'], 1) is not None)

mh = rpc(H, 'start_match', 'bot', 'cricket', None, 1, 10000, None)
rpc(H, 'get_round', mh['id'], 0); rpc(H, 'submit_answer', mh['id'], 0, 0, 2500)
fh = rpc(H, 'round_fact', mh['id'], 0)
check('fact in Hindi for a Hindi player', fh is not None and any('ऀ' <= c <= 'ॿ' for c in fh), fh)
check('cannot peek at another round', rpc(H, 'round_fact', mh['id'], 3) is None)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
