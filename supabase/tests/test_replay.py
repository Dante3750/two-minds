"""Replay opponents: Quick Match against a real player's recorded game when nobody is online."""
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

# a topic of its own, so other tests' games don't count here
db.execute("insert into topics (id, name, icon, color, category) values ('replayt', 'Replay Test', 'x', '#ffffff', 'world') on conflict do nothing")
db.execute("insert into questions (topic_id, q, a, w, norm) select 'replayt', q || ' (r)', a, w, norm || ' r' from questions where topic_id = 'space' and status = 'live' limit 14")
A, B = new_user('a@replay.dev'), new_user('b@replay.dev')
rpc(A, 'create_profile', 'amy_replay', 'Amy', '#ff6b5a'); rpc(B, 'create_profile', 'ben_replay', 'Ben', '#38d6ff')

check('no recorded games yet: nothing to replay', rpc(B, 'replay_match', 'replayt', 10000) is None)

# Amy plays a practice-free bot match on space: picks right, wrong, right..., time-out on the last
m = rpc(A, 'start_match', 'bot', 'replayt', None, 1, 10000, None)
plan = [0, 1, 0, 2, 0, 3, -1]
for r, want in enumerate(plan):
    rd = rpc(A, 'get_round', m['id'], r)
    # tap the option whose original index is `want` (or time out)
    orders = db.execute("select orders from matches where id = %s", (m['id'],)).fetchone()[0]
    opt = -1 if want == -1 else [k for k in range(4) if orders[r * 4 + k] == want][0]
    rpc(A, 'submit_answer', m['id'], r, opt, 3000)
rpc(A, 'finish_match', m['id'], False)
amy_score = db.execute("select score from match_players where match_id = %s and user_id = %s", (m['id'], A)).fetchone()[0]

check('the other answer time has nothing', rpc(B, 'replay_match', 'replayt', 15000) is None)
check('I never get my own game back', rpc(A, 'replay_match', 'replayt', 10000) is None)

r = rpc(B, 'replay_match', 'replayt', 10000)
check('a replay starts', r is not None and r['mode'] == 'replay')
check('the opponent is the real player', r['bot']['name'] == 'Amy' and r['bot']['replay'] is True and r['bot']['username'] == 'amy_replay')
check('picks stay hidden from the app', 'picks' not in r['bot'] and 'user' not in r['bot'])
same_q = db.execute("select (select qids from matches where id = %s) = (select qids from matches where id = %s)", (r['id'], m['id'])).fetchone()[0]
check('same 7 questions as the recorded game', same_q)

for rd in range(7):
    g = rpc(B, 'get_round', r['id'], rd)
    if rd == 0: check('the recorded time shows as the opponent answering', g['ghost_ms'] == 3000)
    res = rpc(B, 'submit_answer', r['id'], rd, 0, 2000)
    if rd == 6: check('a recorded time-out shows as no answer', res['opp']['option'] == -1 and res['opp']['points'] == 0)
    if rd == 1: check('a recorded wrong answer shows as wrong', res['opp']['points'] == 0 and res['opp']['option'] != res['right'])
    if rd == 0: check('a recorded right answer shows as right', res['opp']['option'] == res['right'] and res['opp']['points'] > 0)
fin = rpc(B, 'finish_match', r['id'], False)
me = [p for p in fin['players'] if p['id'] == str(B)][0]
check('the result is decided', me['result'] in ('w', 'l', 'd'))
d = rpc(B, 'match_detail', r['id'])
opp_total = sum(x['bot']['points'] for x in d['rounds'])
check('the replayed score equals the real one', opp_total == amy_score, f'{opp_total} vs {amy_score}')
check('a time-out has no answer text', d['rounds'][6]['bot']['text'] is None)
check('replays count for the weekly board', db.execute("select count(*) from weekly where user_id = %s", (B,)).fetchone()[0] == 1)
check('Amy is untouched by the replay', db.execute("select count(*) from match_players where user_id = %s", (A,)).fetchone()[0] == 1)
try: rpc(None, 'replay_match', 'replayt', 10000); anon_ok = False
except psycopg.Error: anon_ok = True
check('signed-out callers cannot start one', anon_ok)
print('FAILED:', fails or 'none')
if fails: raise SystemExit(1)
