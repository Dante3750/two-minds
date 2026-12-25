"""Word packs, live hints, Hum & Guess."""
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

A, B, C = new_user('a@gm.dev'), new_user('b@gm.dev'), new_user('c@gm.dev')
rpc(A, 'create_profile', 'avi_gm', 'Avi', '#ff6b5a'); rpc(B, 'create_profile', 'bea_gm', 'Bea', '#ff6b5a'); rpc(C, 'create_profile', 'cal_gm', 'Cal', '#ff6b5a')
rpc(A, 'friend_request', 'bea_gm'); rpc(B, 'friend_respond', A, True)

# packs
rpc(A, 'set_draw_pack', 'food')
r = rpc(A, 'room_invite', B); rpc(B, 'room_join', r['id'])
o = rpc(A, 'room_offer', r['id'])
packs = {db.execute("select pack from draw_words where id = %s", (w['id'],)).fetchone()[0] for w in o}
check('offer comes from my pack', packs == {'food'} and len(o) == 3, (packs, o))

# hints: nothing at first, the first tile after 30s, first + last after 55s
rpc(A, 'room_pick', r['id'], o[2]['id'])
v = rpc(B, 'room_state', r['id'])
check('no hint at the start', v['hint'] is not None and all(x == '' for x in v['hint']) and v['word'] is None)
check('the drawer gets no hint', rpc(A, 'room_state', r['id'])['hint'] is None)
db.execute("update draw_rooms set ends_at = now() + interval '45 seconds' where id = %s", (r['id'],))
v = rpc(B, 'room_state', r['id'])
check('first tile after 30s', v['hint'][0] != '' and all(x == '' for x in v['hint'][1:]), v['hint'])
db.execute("update draw_rooms set ends_at = now() + interval '20 seconds' where id = %s", (r['id'],))
v = rpc(B, 'room_state', r['id'])
check('first and last after 55s', v['hint'][0] != '' and v['hint'][-1] != '', v['hint'])

# hum & guess
off = rpc(A, 'hum_offer', None)
check('three songs to hum', len(off) == 3 and sorted(x['level'] for x in off) == [1, 2, 3])
audio = 'A' * 1000
check('strangers get no hums', err(A, 'hum_send', C, off[0]['id'], audio, 4000) is not None)
check('empty recordings refused', err(A, 'hum_send', B, off[0]['id'], 'x', 4000) is not None)
check('send', rpc(A, 'hum_send', B, off[0]['id'], audio, 4000) == 'ok')
lst = rpc(B, 'hum_list')
check('waiting for her', len(lst['waiting']) == 1 and lst['waiting'][0]['from']['name'] == 'Avi')
t = rpc(B, 'hum_open', lst['waiting'][0]['id'])
check('four choices with the song among them', len(t['choices']) == 4 and off[0]['id'] in [c['id'] for c in t['choices']] and t['audio'] == audio)
check('others cannot open it', rpc(C, 'hum_open', t['id']) is None)
g = rpc(B, 'hum_guess', t['id'], off[0]['id'])
check('right guess', g['right'] and g['title'] == off[0]['title'])
check('audio cleared after guessing', db.execute("select audio from hum_turns where id = %s", (t['id'],)).fetchone()[0] is None)
check('no second guess', err(B, 'hum_guess', t['id'], off[0]['id']) is not None)
sc = rpc(B, 'hum_list')['score']
check('score counts it', sc[0]['mine'] == 1 and sc[0]['theirs'] == 0, sc)
check('the hummer sees the result', rpc(A, 'hum_list')['sent'][0]['state'] == 'right')

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
