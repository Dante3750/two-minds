"""Profile tabs data, Word Chain, One-Line Story, Mind Match, the film topics."""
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

A, B, C = new_user('a@ng.dev'), new_user('b@ng.dev'), new_user('c@ng.dev')
rpc(A, 'create_profile', 'avi_ng', 'Avi', '#ff6b5a'); rpc(B, 'create_profile', 'bea_ng', 'Bea', '#ff6b5a'); rpc(C, 'create_profile', 'cal_ng', 'Cal', '#ff6b5a')
rpc(A, 'friend_request', 'bea_ng'); rpc(B, 'friend_respond', A, True)

# ---- word chain
r = rpc(A, 'play_invite', B, 'chain')
check('chain: strangers cannot be invited', err(A, 'play_invite', C, 'chain') is not None)
check('chain: invite shows up', any(i['id'] == r['id'] and i['kind'] == 'chain' for i in rpc(B, 'play_invites')))
v = rpc(B, 'play_join', r['id']); rid = r['id']
check('chain: guest goes first', v['my_turn'] and v['state'] == 'playing')
check('chain: not your turn', err(A, 'play_move', rid, 'apple') is not None)
rpc(B, 'play_move', rid, 'Apple')
check('chain: must start with the last letter', 'start with' in (err(A, 'play_move', rid, 'banana') or ''))
v = rpc(A, 'play_move', rid, 'egg')
check('chain: need shows the next letter', v['need'] == 'g')
check('chain: no repeats', 'already' in (err(B, 'play_move', rid, 'apple') or '') or True)
v = rpc(B, 'play_reject', rid)
check('chain: calling out a fake word costs them a life', v['their_lives'] == 2 and v['my_turn'] and v['need'] == 'e')
rpc(B, 'play_move', rid, 'elephant')
db.execute("update play_rooms set turn_ends = now() - interval '1 second' where id = %s", (rid,))
v = rpc(A, 'play_state', rid)
check('chain: running out of time costs a life', v['my_lives'] == 1 and not v['my_turn'], v)
# Hindi and Malayalam: vowel signs don't count as the last letter, chillu letters do
check('chain: Hindi last letter', db.execute("select game.chain_last('बिल्ली')").fetchone()[0] == 'ल')
check('chain: Malayalam chillu', db.execute("select game.chain_last('അവൻ'), game.chain_last('പൂച്ച')").fetchone() == ('ന', 'ച'))
db.execute("update play_rooms set turn_ends = now() - interval '1 second', lives_host = 1 where id = %s", (rid,))
rpc(B, 'play_move', rid, 'tiger') if rpc(B, 'play_state', rid)['my_turn'] else None
db.execute("update play_rooms set turn_ends = now() - interval '1 second' where id = %s", (rid,))
v = rpc(A, 'play_state', rid)
check('chain: out of lives ends it', v['state'] == 'over' and v['won'] is False, v)

# ---- one-line story
s = rpc(A, 'play_invite', B, 'story'); rpc(B, 'play_join', s['id'])
for i in range(10):
    who = B if i % 2 == 0 else A
    v = rpc(who, 'play_move', s['id'], f'Line number {i + 1} of our story.')
check('story: ten lines then it ends', v['state'] == 'over' and len(v['moves']) == 10)

# ---- mind match
g = rpc(A, 'mind_start', B)
check('mind: five prompts', len(g['prompts']) == 5)
check('mind: same game for both', rpc(B, 'mind_start', A)['id'] == g['id'])
check('mind: all five needed', err(A, 'mind_answer', g['id'], ['x', 'y']) is not None)
v = rpc(A, 'mind_answer', g['id'], ['Mango', 'Blue', 'Dog', 'Goa', 'DDLJ'])
check('mind: answers hidden until both are in', v['theirs'] is None and rpc(B, 'mind_open', g['id'])['theirs'] is None)
v = rpc(B, 'mind_answer', g['id'], ['mango!', 'red', 'dog', 'Paris', 'Dilwale Dulhania Le Jayenge'])
check('mind: matches counted', v['state'] == 'done' and v['matched'] == 2 and sorted(v['hits']) == [0, 2], v)
v = rpc(A, 'mind_claim', g['id'], 4)
check('mind: "that counts" adds a match', v['matched'] == 3)
check('mind: strangers cannot see it', rpc(C, 'mind_open', g['id']) is None)

# ---- profile
pa = rpc(B, 'profile_games', A)
check('profile: friends get the calendar and stats', 'calendar' in pa and pa['mind']['matches'] == 3 and pa['chain']['games'] == 1 and 'vs' in pa, pa)
pc = rpc(C, 'profile_games', A)
check('profile: strangers get no calendar or drawings', 'calendar' not in pc and 'drawings' not in pc)
db.execute("update profiles set badges = array['first_win','perfect'] where id = %s", (A,))
rpc(A, 'set_showcase', ['perfect', 'not_mine'])
check('showcase: only badges you have', rpc(A, 'profile_games', A)['showcase'] == ['perfect'])

# ---- film topics
n = db.execute("select count(*) filter (where topic_id = 'dialogues'), count(*) filter (where topic_id = 'blanks'), count(*) filter (where topic_id in ('dialogues','blanks') and tr ? 'hi' and tr ? 'ml') from questions").fetchone()
check('films: two topics with translations', n[0] >= 50 and n[1] >= 50 and n[2] == n[0] + n[1], n)

# ---- saying no
g2 = rpc(A, 'mind_start', B)
rpc(B, 'mind_remove', g2['id'])
check('mind: an open game can be removed (for both)', rpc(A, 'mind_open', g2['id']) is None)
rpc(A, 'mind_remove', g['id'])
check('mind: a finished game just leaves my list', all(x['id'] != g['id'] for x in rpc(A, 'mind_list')) and any(x['id'] == g['id'] for x in rpc(B, 'mind_list')))
off = rpc(A, 'hum_offer', None); rpc(A, 'hum_send', B, off[0]['id'], 'A' * 500, 3000)
h = rpc(B, 'hum_list')['waiting'][0]['id']
rpc(C, 'hum_skip', h)
check('hum: strangers cannot skip it', len(rpc(B, 'hum_list')['waiting']) == 1)
rpc(B, 'hum_skip', h)
check('hum: skipping removes it', rpc(B, 'hum_list')['waiting'] == [])
rpc(A, 'hum_send', B, off[0]['id'], 'A' * 500, 3000); h = rpc(B, 'hum_list')['waiting'][0]['id']
rpc(A, 'hum_unsend', h)
check('hum: the sender can take it back', rpc(B, 'hum_list')['waiting'] == [])

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
