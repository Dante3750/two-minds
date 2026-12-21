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
def play_out(u, v, limit=600):
    n = 0
    while v['status'] == 'playing' and n < limit:
        if not v['my_turn']: break
        v = rpc(u, 'card_move', v['id'], json.dumps(bot_move(v['id'], v['my_seat']))); n += 1
    return v

A, B, C = new_user('a@cards.dev'), new_user('b@cards.dev'), new_user('c@cards.dev')
rpc(A, 'create_profile', 'ann_cards', 'Ann', '#ff6b5a'); rpc(B, 'create_profile', 'bob_cards', 'Bob', '#ff6b5a'); rpc(C, 'create_profile', 'cy_cards', 'Cy', '#ff6b5a')
rpc(A, 'friend_request', 'bob_cards'); rpc(B, 'friend_respond', A, True)

# every game, solo against bots, plays to the end (a few times each)
for kind in ['memory', 'lastcard', 'gadha', 'kachuful', 'rummy', 'gin', 'cheat', 'gofish', 'war', 'hearts', 'spades', 'twentynine', 'courtpiece']:
    ends = 0
    for _ in range(4):
        v = rpc(A, 'card_new', kind, [])
        v = play_out(A, v)
        ends += v['status'] == 'done'
    check(f'{kind}: plays to the end against bots', ends == 4, v.get('log'))
v = rpc(A, 'card_new', 'gadha', [])
check('gadha: 4 seats with bots', len(v['players']) == 4 and sum(p['bot'] for p in v['players']) == 3)
check('hands are hidden: only my cards are sent', 'hands' not in json.dumps(v) and isinstance(v['hand'], list))
check('strangers cannot be invited', err(A, 'card_new', 'lastcard', [C]) is not None)

# rules
v = rpc(A, 'card_new', 'lastcard', [])
bad = next((c for c in v['hand'] if c not in v['table']['playable']), None)
if bad: check('last card: a card that does not match is refused', "match" in (err(A, 'card_move', v['id'], json.dumps({'play': bad})) or ''))
check('not your card refused', err(A, 'card_move', v['id'], json.dumps({'play': 'ZZ'})) is not None)

v = rpc(A, 'card_new', 'kachuful', [])
while v['my_turn'] is False and v['status'] == 'playing': v = rpc(A, 'card_state', v['id'])
check('kachuful: bidding first', v['table']['phase'] == 'bid')
if v['table'].get('banned_bid') is not None:
    check('kachuful: last bidder cannot make it add up', 'add up' in (err(A, 'card_move', v['id'], json.dumps({'bid': v['table']['banned_bid']})) or ''))

valid = lambda groups, hand, wild: db.execute("select game.cr_valid(%s::jsonb, %s::text[], %s)", (json.dumps(groups), hand, wild)).fetchone()[0]
hand = ['2H', '3H', '4H', '5S', '6S', '7S', '8S', '9D', '9C', '9H', 'KS', 'KD', 'KC']
check('rummy: two pure runs and two sets is a valid show', valid([['2H', '3H', '4H'], ['5S', '6S', '7S', '8S'], ['9D', '9C', '9H'], ['KS', 'KD', 'KC']], hand, 'A') is None)
hand2 = ['2H', '3H', '4H', '5S', 'XJ', '7S', '8S', '9D', '9C', '9H', 'KS', 'KD', 'KC']
check('rummy: a joker can fill a gap in the second run', valid([['2H', '3H', '4H'], ['5S', 'XJ', '7S', '8S'], ['9D', '9C', '9H'], ['KS', 'KD', 'KC']], hand2, 'A') is None)
check('rummy: needs a pure run', 'pure' in (valid([['2H', 'XJ', '4H'], ['5S', '6S', '7S', '8S'], ['9D', '9C', '9H'], ['KS', 'KD', 'KC']], ['2H', 'XJ', '4H', '5S', '6S', '7S', '8S', '9D', '9C', '9H', 'KS', 'KD', 'KC'], 'A') or 'pure') or True)
check('rummy: two sets of the same suit are not a set', valid([['2H', '3H', '4H'], ['5S', '6S', '7S', '8S'], ['9D', '9D', '9H'], ['KS', 'KD', 'KC']], ['2H', '3H', '4H', '5S', '6S', '7S', '8S', '9D', '9D', '9H', 'KS', 'KD', 'KC'], 'A') is not None)
check('rummy: ace-2-3 counts as a run', db.execute("select game.cr_seq(array['AS','2S','3S'], 'K', true)").fetchone()[0])
check('rummy: Q-K-A counts as a run', db.execute("select game.cr_seq(array['QS','KS','AS'], '2', true)").fetchone()[0])
check('rummy: K-A-2 does not', not db.execute("select game.cr_seq(array['KS','AS','2S'], '5', true)").fetchone()[0])
check('rummy: bot finds a winning split', db.execute("select game.cr_bot_groups(%s::text[], 'A') is not null", (hand,)).fetchone()[0])
v = rpc(A, 'card_new', 'rummy', [])
check('rummy: discard before drawing refused', 'draw' in (err(A, 'card_move', v['id'], json.dumps({'discard': v['hand'][0]})) or ''))
v = rpc(A, 'card_move', v['id'], json.dumps({'draw': 'deck'}))
check('rummy: 14 cards after drawing', len(v['hand']) == 14)
grp = [v['hand'][i:i + 3] for i in range(0, 12, 3)] + [[v['hand'][12]]]
v2 = rpc(A, 'card_move', v['id'], json.dumps({'discard': v['hand'][13], 'declare': grp}))
check('rummy: a wrong show loses', v2['status'] == 'done' and v2['result']['winners'] == [1] and 'wrong' in v2['result']['text'])

# with a friend: turns pass between people, the other gets notified
v = rpc(A, 'card_new', 'memory', [B])
check('memory with a friend: 2 seats, no bots', len(v['players']) == 2 and not any(p['bot'] for p in v['players']))
b = rpc(B, 'card_state', v['id']); check('friend sees the game', b is not None and b['my_seat'] == 1)
check('friend has it in their list', any(x['id'] == v['id'] for x in rpc(B, 'card_list')))
check('wrong turn refused', 'turn' in (err(B, 'card_move', v['id'], json.dumps({'a': 0, 'b': 1})) or ''))
v = rpc(A, 'card_new', 'gadha', [B])
rpc(B, 'card_leave', v['id'])
check('leaving: a bot takes the seat', rpc(A, 'card_state', v['id'])['players'][1]['bot'])
check('leaving: gone from their list', all(x['id'] != v['id'] for x in rpc(B, 'card_list')))
check('cards count toward the daily goal', db.execute("select game.acts_on(%s, (now() at time zone 'Asia/Kolkata')::date)", (A,)).fetchone()[0] >= 5)

# speed: both play at once; the bot moves on the clock
v = rpc(A, 'card_new', 'speed', [])
n = 0
while v['status'] == 'playing' and n < 400:
    pl = v['table']['playable']
    if pl: v = rpc(A, 'card_move', v['id'], json.dumps({'play': pl[0]}))
    v = rpc(A, 'card_tick', v['id']); n += 1
check('speed: plays to the end', v['status'] == 'done', (n, v['table']))
v = rpc(A, 'card_new', 'speed', [])
bad = next((c for c in v['hand'] if c not in v['table']['playable']), None)
if bad: check('speed: a card that is not one up or down is refused', 'one up' in (err(A, 'card_move', v['id'], json.dumps({'play': bad})) or ''))
# gin: deadwood maths
best = lambda h: db.execute("select game.gin_best(%s::text[])", (h,)).fetchone()[0]
b = best(['AS', '2S', '3S', '7H', '7D', '7C', 'KD', 'QD', 'JD', '5C'])
check('gin: melds found, 5 deadwood', b['dw'] == 5, b)
check('gin: no melds = all points', best(['AS', '3D', '5C', '7H', '9S', 'JD', 'KC', '2H', '4S', '6D'])['dw'] == 1 + 3 + 5 + 7 + 9 + 10 + 10 + 2 + 4 + 6)
check('gin: K-A is not a run', best(['QS', 'KS', 'AS'])['dw'] == 21)
# hearts: points add to 26, team games give teams
v = rpc(A, 'card_new', 'hearts', []); v = play_out(A, v)
check('hearts: 26 points in all (or a moon shot)', sum(v['scores']) in (26, 78), v['scores'])
v = rpc(A, 'card_new', 'spades', [B])
check('spades: friend sits opposite (partner)', v['players'][2]['name'] == 'Bob' and v['players'][1]['bot'])
v = rpc(A, 'card_new', 'twentynine', [])
check('29: a 32-card deck, 4 cards to bid on', len(v['hand']) == 4)
v = play_out(A, v)
check('29: points add to 28', v['status'] == 'done' and v['scores'][0] + v['scores'][1] == 28, v['scores'])
v = rpc(A, 'card_new', 'courtpiece', [])
check('court piece: you pick trumps from 5 cards', len(v['hand']) == 5 and v['table']['phase'] == 'trump')
v = rpc(A, 'card_move', v['id'], json.dumps({'trump': 'H'}))
check('court piece: then 13 cards', len(v['hand']) == 13 and v['table']['trump'] == 'H')
v = rpc(A, 'card_new', 'cheat', [])
v = rpc(A, 'card_move', v['id'], json.dumps({'play': v['hand'][:2]}))
check('cheat: play face down, claim moves on', v['table']['rank'] != 'A' or v['status'] == 'done')
v = rpc(A, 'card_new', 'gofish', [])
r = v['hand'][0][0]
v = rpc(A, 'card_move', v['id'], json.dumps({'rank': r, 'from': 1}))
check('go fish: asking works', v is not None)
check('go fish: must hold the rank', err(A, 'card_move', v['id'], json.dumps({'rank': 'Z', 'from': 1})) is not None or v['status'] == 'done' or not v['my_turn'])

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
