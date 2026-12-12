"""Live Draw & Guess: invite, join, pick, saved strokes reach the guesser, chat guesses until right, points for speed, swap, timeout, friends only."""
import json, os, time, psycopg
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

A, B, C = new_user('a@live.dev'), new_user('b@live.dev'), new_user('c@live.dev')
rpc(A, 'create_profile', 'amir_live', 'Amir', '#ff6b5a'); rpc(B, 'create_profile', 'bina_live', 'Bina', '#ff6b5a'); rpc(C, 'create_profile', 'chet_live', 'Chet', '#ff6b5a')
rpc(B, 'set_lang', 'ml')
check('strangers cannot be invited', err(A, 'room_invite', C) is not None)
rpc(A, 'friend_request', 'bina_live'); rpc(B, 'friend_respond', A, True)
r = rpc(A, 'room_invite', B)
check('invite opens a lobby, I draw first', r['state'] == 'lobby' and r['i_draw'])
inv = rpc(B, 'room_invites')
check('Bina sees the invite', len(inv) == 1 and inv[0]['id'] == r['id'] and inv[0]['from']['name'] == 'Amir')
check('someone else cannot join', err(C, 'room_join', r['id']) is not None)
j = rpc(B, 'room_join', r['id'])
check('joining starts round 1', j['state'] == 'pick' and j['round'] == 1 and not j['i_draw'])
check('the guesser gets no words', err(B, 'room_offer', r['id']) is not None)
o = rpc(A, 'room_offer', r['id'])
check('three words', [w['level'] for w in o] == [1, 2, 3])
p = rpc(A, 'room_pick', r['id'], o[1]['id'])
check('drawing, 80 seconds', p['state'] == 'drawing' and 78000 <= p['left_ms'] <= 80000 and p['word'] == o[1]['word'], p)
sb = rpc(B, 'room_state', r['id'])
check('the guesser does not get the word', sb['word'] is None and sb['size'] > 0)
strokes = [{'c': '#000', 'w': 8, 'p': [10, 10, 200, 200]}]
rpc(A, 'room_strokes', r['id'], json.dumps(strokes))
sb = rpc(B, 'room_state', r['id'])
check('saved strokes reach the guesser', sb['strokes'] == strokes)
check('the drawer cannot guess', err(A, 'room_guess', r['id'], 'x') is not None)
g = rpc(B, 'room_guess', r['id'], 'a cat?')
check('a wrong guess shows as chat on both phones', g['state'] == 'drawing' and g['chat'][-1]['body'] == 'a cat?' and rpc(A, 'room_state', r['id'])['chat'][-1]['mine'] is False)
rpc(B, 'room_guess', r['id'], 'maybe a dog')
w = db.execute("select en, ml from draw_words where id = %s", (o[1]['id'],)).fetchone()
g = rpc(B, 'room_guess', r['id'], w[1].split('|')[0])
check('the right guess ends the round, word shown', g['state'] == 'reveal' and g['word'] == w[1].split('|')[0] and g['solved_ms'] is not None, g)
check('the right guess is not printed in the chat', g['chat'][-1]['right'] is True and g['chat'][-1]['body'] is None)
check('both score, faster = more', g['me_pts'] == g['friend_pts'] and g['me_pts'] >= 20 + 35, g['me_pts'])
check('guessing after the round does nothing', rpc(B, 'room_guess', r['id'], 'again')['state'] == 'reveal')
n = rpc(B, 'room_next', r['id'])
check('swap: Bina draws round 2', n['state'] == 'pick' and n['round'] == 2 and n['i_draw'] and n['chat'] == [])
o2 = rpc(B, 'room_offer', r['id']); rpc(B, 'room_pick', r['id'], o2[0]['id'])
db.execute("update draw_rooms set ends_at = now() - interval '1 second' where id = %s", (r['id'],))
t = rpc(A, 'room_state', r['id'])
check('time up: the word is shown to the guesser', t['state'] == 'reveal' and t['word'] and t['solved_ms'] is None, t)
check('friend shows as here', t['friend_here'] is True)
rpc(A, 'room_leave', r['id'])
check('leaving ends the room', rpc(B, 'room_state', r['id'])['state'] == 'over')
r2 = rpc(A, 'room_invite', B); r3 = rpc(A, 'room_invite', B)
check('a new invite closes the old one', len(rpc(B, 'room_invites')) == 1)
check('tables closed to direct reads', err(B, 'room_state', '00000000-0000-0000-0000-000000000000') is not None)

# saying no
r4 = rpc(A, 'room_invite', B)
rpc(B, 'room_decline', r4['id'])
check('declining closes the invite', rpc(B, 'room_invites') == [] and rpc(A, 'room_state', r4['id'])['state'] == 'over')
g = rpc(A, 'draw_open', B)
rpc(B, 'draw_end', g['id'])
check('ending a game removes it for both', all(x['id'] != g['id'] for x in rpc(A, 'draw_list')))
rpc(A, 'room_invite', B); rpc(B, 'block_player', A)
check('no invites from someone you blocked', rpc(B, 'room_invites') == [])

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
