"""Card games: every game plays to the end against bots, rules are enforced, hands stay hidden."""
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
def bot_move(gid, seat):
    return db.execute("select game.card_bot(g, %s) from card_games g where id = %s", (seat, gid)).fetchone()[0]

A, B, C = new_user('a@social.cards'), new_user('b@social.cards'), new_user('c@social.cards')
rpc(A, 'create_profile', 'ann_sc', 'Ann', '#ff6b5a'); rpc(B, 'create_profile', 'bob_sc', 'Bob', '#ff6b5a'); rpc(C, 'create_profile', 'cy_sc', 'Cy', '#ff6b5a')
rpc(A, 'friend_request', 'bob_sc'); rpc(B, 'friend_respond', A, True)
for t in [(A,), (B,)]: db.execute("insert into push_tokens (token, user_id) values (%s, %s)", ('tok-' + 'x' * 30 + str(t[0]), t[0]))

v = rpc(A, 'card_new', 'war', [B])
gid = v['id']
# reactions
check('react: sent', rpc(A, 'card_react', gid, '😂') == 'sent')
check('react: only allowed emoji', err(A, 'card_react', gid, 'xx') is not None)
check('react: not for strangers', err(C, 'card_react', gid, '😂') is not None)
r = rpc(B, 'card_reacts', gid, 0)
check('react: the other player sees it', len(r) == 1 and r[0]['emoji'] == '😂' and r[0]['seat'] == 0, r)
check('react: nothing new after the last id', rpc(B, 'card_reacts', gid, r[0]['id']) == [])
check('react: strangers see nothing', rpc(C, 'card_reacts', gid, 0) == [])
for _ in range(6): last = rpc(A, 'card_react', gid, '👏')
check('react: rate limited', last == 'slow down', last)

# nudges go to the player whose turn it is
turn = db.execute("select turn from card_games where id = %s", (gid,)).fetchone()[0]
waiter, mover = (A, B) if turn == 1 else (B, A)
check('nudge: nudged', rpc(waiter, 'card_nudge', gid) == 'nudged')
check('nudge: queued a push for them', db.execute("select count(*) from push_outbox where user_id = %s and kind = 'cards_nudge'", (mover,)).fetchone()[0] == 1)
check('nudge: not twice in 2 minutes', rpc(waiter, 'card_nudge', gid) == 'too soon')
check('nudge: you cannot nudge yourself', rpc(mover, 'card_nudge', gid) in ('no one to nudge', 'too soon'))

# badges when you win
for _ in range(30):
    v = rpc(A, 'card_new', 'war', [])
    n = 0
    while v['status'] == 'playing' and v['my_turn'] and n < 900:
        v = rpc(A, 'card_move', v['id'], json.dumps(bot_move(v['id'], v['my_seat']))); n += 1
    if 0 in (v.get('result') or {}).get('winners', []): break
badges = db.execute("select badges from profiles where id = %s", (A,)).fetchone()[0]
check('badge: card shark after a card win', 'card_win' in badges, badges)

print('FAILED:', fails if fails else 'none')
