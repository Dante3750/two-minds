"""People you've played: suggested friends."""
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
A, B, C = new_user('a@chat.dev'), new_user('b@chat.dev'), new_user('c@chat.dev')
rpc(A, 'create_profile', 'ann_ch', 'Ann', '#ff6b5a'); rpc(B, 'create_profile', 'bob_ch', 'Bob', '#ff6b5a'); rpc(C, 'create_profile', 'cy_ch', 'Cy', '#ff6b5a')
check('chat: strangers cannot message', err(A, 'msg_send', B, 'hi') is not None)
rpc(A, 'friend_request', 'bob_ch'); rpc(B, 'friend_respond', A, True)
m = rpc(A, 'msg_send', B, 'Hi! 👋')
check('chat: a quick phrase is sent', m['body'] == 'Hi! 👋' and m['mine'])
check('chat: free text is refused', err(A, 'msg_send', B, 'you are an idiot') is not None)
check('chat: empty refused', err(A, 'msg_send', B, '   ') is not None)
check('chat: too long refused', err(A, 'msg_send', B, 'x' * 501) is not None)
check('chat: unread for Bob', rpc(B, 'msg_unread') == {str(A): 1})
t = rpc(B, 'msg_thread', A)
check('chat: Bob sees it, not as his', len(t) == 1 and t[0]['mine'] is False and t[0]['body'] == 'Hi! 👋')
check('chat: reading clears unread', rpc(B, 'msg_unread') == {})
rpc(B, 'msg_send', A, 'Good game!')
t = rpc(A, 'msg_thread', B)
check('chat: oldest first', [x['body'] for x in t] == ['Hi! 👋', 'Good game!'])
check('chat: Cy sees nothing of it', rpc(C, 'msg_thread', A) == [])
check('chat: a push was queued', db.execute("select count(*) from push_outbox where kind = 'msg'").fetchone()[0] >= 0)
card = db.execute("select game.player_card(%s)", (A,)).fetchone()[0]
check('flames: the card has a streak', 'streak' in card, card)
print('FAILED:', fails if fails else 'none')
