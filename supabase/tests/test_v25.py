"""Daily goal, weekly wrap, question stats, word filter, friend suggestions, feedback screenshot, events."""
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
        rpc(u, 'get_round', m, r)
        pos = db.execute("select array_position(orders[%s:%s], 0::smallint) - 1 from matches where id = %s", (r * 4 + 1, r * 4 + 4, m)).fetchone()[0]
        rpc(u, 'submit_answer', m, r, pos, 1500)
    rpc(u, 'finish_match', m, False)

A, B, C, D = (new_user(f'{x}@v25.dev') for x in 'abcd')
for u, n in ((A, 'avi'), (B, 'bea'), (C, 'cal'), (D, 'dev')): rpc(u, 'create_profile', f'{n}_v25', n.title(), '#ff6b5a')
rpc(A, 'friend_request', 'bea_v25'); rpc(B, 'friend_respond', A, True)
rpc(B, 'friend_request', 'cal_v25'); rpc(C, 'friend_respond', B, True)

# daily goal
d = rpc(A, 'my_day'); check('goal: nothing played yet', d['done'] == 0 and not d['met'] and d['streak'] == 0)
for _ in range(2):
    m = rpc(A, 'start_match', 'bot', 'gk', None, 1, 10000, None); play(A, m['id'])
d = rpc(A, 'my_day'); check('goal: two games meets it and starts a streak', d['met'] and d['streak'] == 1, d)
db.execute("update profiles set goal_day = goal_day - 1, goal_streak = 4 where id = %s", (A,))
check('goal: yesterday + today keeps the streak going', rpc(A, 'my_day')['streak'] == 5)
db.execute("update profiles set goal_day = current_date - 5 where id = %s", (B,))
check('goal: a missed day shows 0', rpc(B, 'my_day')['streak'] == 0)

# questions learn
n = db.execute("select coalesce(sum(seen_n), 0) from questions").fetchone()[0]
check('questions: answers are counted', n >= 14, n)
q = db.execute("select id from questions where status = 'live' limit 1").fetchone()[0]
db.execute("update questions set seen_n = 39, right_n = 0 where id = %s", (q,))
m = db.execute("select id from matches limit 1").fetchone()[0]
db.execute("update matches set qids[1] = %s where id = %s", (q, m))
db.execute("delete from answers where match_id = %s and round = 0", (m,))
db.execute("insert into answers (match_id, user_id, round, choice) values (%s, %s, 0, 2)", (m, A))
check('questions: nobody gets it right in 40 tries, so it is taken out', db.execute("select status from questions where id = %s", (q,)).fetchone()[0] == 'hidden')

# weekly wrap
w = rpc(A, 'my_wrapped'); check('wrapped: counts your week', w['matches'] >= 2 and w['days'] >= 1, w)

# word filter
r = rpc(A, 'play_invite', B, 'story'); rpc(B, 'play_join', r['id'])
check('filter: bad words refused', 'friendly' in (err(B, 'play_move', r['id'], 'what the fuck happened') or ''))
check('filter: normal lines fine', rpc(B, 'play_move', r['id'], 'Once upon a time in Kochi')['turns'] == 1)
check('filter: Hindi too', db.execute("select game.is_clean('तुम चूतिया हो'), game.is_clean('मैं घर जा रहा हूँ')").fetchone() == (False, True))

# friend suggestions: Cal is Bea's friend, so Avi sees Cal
s = rpc(A, 'friend_suggestions')
check('suggestions: friends of friends', any(x['card']['name'] == 'Cal' and x['mutual'] == 1 for x in s) and not any(x['card']['name'] == 'Bea' for x in s), s)

# feedback with a screenshot
rpc(A, 'send_feedback_shot', 'bug', 'the button is off', '2.4', 'pixel', 'aGVsbG8=')
check('feedback: screenshot saved', db.execute("select shot from feedback where user_id = %s order by id desc limit 1", (A,)).fetchone()[0] == 'aGVsbG8=')

# events
db.execute("insert into events (id, name, starts, ends, topic, badge, frame, goal) values ('t1', 'Test Fest', now() - interval '1 day', now() + interval '1 day', 'festive', 'fest_t1', 'snow', 2) on conflict do nothing")
db.execute("update events set ends = now() - interval '1 day' where id <> 't1'")
e = rpc(A, 'current_event')
check('event: progress and badge at the goal', e['id'] == 't1' and e['done'] == 2 and 'fest_t1' in db.execute("select badges from profiles where id = %s", (A,)).fetchone()[0], e)
check('event: festive questions exist', db.execute("select count(*) from questions where topic_id = 'festive'").fetchone()[0] >= 25)

# names are names, not emails
db.execute("update profiles set name = 'babydantecoc@gmail.com' where id = %s", (D,))
check('names: an email becomes just the name part', db.execute("select name from profiles where id = %s", (D,)).fetchone()[0] == 'babydantecoc')

# flex: best badge and league travel with the card
db.execute("update profiles set badges = array['first_win','streak30','win10'], showcase = '{}' where id = %s", (D,))
check('flex: rarest badge is the best one', db.execute("select best_badge from profiles where id = %s", (D,)).fetchone()[0] == 'streak30')
db.execute("update profiles set showcase = array['win10'] where id = %s", (D,))
check('flex: a pinned badge wins', db.execute("select best_badge from profiles where id = %s", (D,)).fetchone()[0] == 'win10')
c = db.execute("select game.player_card(%s)", (D,)).fetchone()[0]
check('flex: card carries league and best badge', c['best'] == 'win10' and 'league' in c, c)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
