"""Saying no: mute, decline a challenge, hide a match, delete/turn off notes, old drawing games fade."""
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
        rpc(u, 'get_round', m, r); rpc(u, 'submit_answer', m, r, 0, 2000)
    rpc(u, 'finish_match', m, False)

A, B = new_user('a@no.dev'), new_user('b@no.dev')
rpc(A, 'create_profile', 'ada_no', 'Ada', '#ff6b5a'); rpc(B, 'create_profile', 'bo_no', 'Bo', '#ff6b5a')
rpc(A, 'friend_request', 'bo_no'); rpc(B, 'friend_respond', A, True)
db.execute("insert into push_tokens (user_id, token) select %s, 'tok-bo' where not exists (select 1 from push_tokens where token = 'tok-bo')", (B,))

# challenge: decline
m = rpc(A, 'start_match', 'challenge', 'gk', B, 1, 10000, None); play(A, m['id'])
check('challenge reaches the inbox', any(c['id'] == m['id'] for c in rpc(B, 'my_inbox')['challenges']))
rpc(B, 'decline_challenge', m['id'])
check('declined challenge leaves the inbox', not any(c['id'] == m['id'] for c in rpc(B, 'my_inbox')['challenges']))

# mute: no invites, no notifications, still friends
rpc(B, 'mute_player', A, True)
check('mute listed', [c['name'] for c in rpc(B, 'my_mutes')] == ['Ada'])
n0 = db.execute("select count(*) from push_outbox where user_id = %s", (B,)).fetchone()[0]
m2 = rpc(A, 'start_match', 'challenge', 'gk', B, 1, 10000, None); play(A, m2['id'])
rpc(A, 'room_invite', B)
check('muted: no challenge in inbox', not any(c['id'] == m2['id'] for c in rpc(B, 'my_inbox')['challenges']))
check('muted: no live draw invite', rpc(B, 'room_invites') == [])
check('muted: no notifications', db.execute("select count(*) from push_outbox where user_id = %s", (B,)).fetchone()[0] == n0)
check('muted: still friends', db.execute("select game.are_friends(%s, %s)", (A, B)).fetchone()[0])
rpc(B, 'mute_player', A, False)
check('unmute brings them back', any(c['id'] == m2['id'] for c in rpc(B, 'my_inbox')['challenges']))
check('cannot mute yourself', err(A, 'mute_player', A, True) is not None)

# hide a match
mb = rpc(A, 'start_match', 'bot', 'gk', None, 1, 10000, None); play(A, mb['id'])
check('match in history', any(x['id'] == mb['id'] for x in rpc(A, 'my_history', 40, None)))
rpc(A, 'hide_match', mb['id'], True)
check('hidden match leaves history', not any(x['id'] == mb['id'] for x in rpc(A, 'my_history', 40, None)))

# notes
rpc(A, 'set_partner', B); rpc(B, 'set_partner', A)
rpc(A, 'send_note', 'hello', None)
nid = rpc(B, 'my_inbox')['notes'][0]['id']
rpc(B, 'delete_note', nid)
check('note deleted', rpc(B, 'my_inbox')['notes'] == [])
rpc(B, 'set_notes_off', True)
check('notes off: sending is refused', 'turned off' in (err(A, 'send_note', 'hi again', None) or ''))
rpc(B, 'set_notes_off', False)
check('notes back on', err(A, 'send_note', 'hi again', None) is None)

# old drawing games fade, and come back when played
g = rpc(A, 'draw_open', B)
db.execute("update draw_games set updated_at = now() - interval '20 days' where id = %s", (g['id'],))
check('old drawing game drops off the list', not any(x['id'] == g['id'] for x in rpc(A, 'draw_list')))
o = rpc(A, 'draw_offer', g['id']); rpc(A, 'draw_send', g['id'], o[0]['id'], json.dumps([{'c': '#000', 'w': 5, 'p': [1, 1, 9, 9]}]))
check('playing it brings it back', any(x['id'] == g['id'] for x in rpc(A, 'draw_list')))

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
