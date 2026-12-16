"""Streak freeze, earned frames, season card, daily question, tournaments, announcements, admin portal."""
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

A, B, ADM = new_user('a@v26.dev'), new_user('b@v26.dev'), new_user('adm@v26.dev')
rpc(A, 'create_profile', 'avi_v26', 'Avi', '#ff6b5a'); rpc(B, 'create_profile', 'bea_v26', 'Bea', '#ff6b5a'); rpc(ADM, 'create_profile', 'boss_v26', 'Boss', '#ff6b5a')
db.execute("update profiles set is_admin = true where id = %s", (ADM,))

# ---- freeze
db.execute("update profiles set goal_day = (now() at time zone 'Asia/Kolkata')::date - 3, goal_streak = 9, goal_freezes = 2 where id = %s", (A,))
d = rpc(A, 'my_day')
check('freeze: two missed days are covered and the streak lives', d['streak'] == 9 and d['freezes'] == 0, d)
check('freeze: frozen days show on the calendar', sum(1 for x in d['days'] if x['s'] == 'frozen') == 2 and len(d['days']) == 30)
db.execute("update profiles set goal_day = (now() at time zone 'Asia/Kolkata')::date - 3, goal_freezes = 1 where id = %s", (A,))
check('freeze: not enough freezes, streak breaks', rpc(A, 'my_day')['streak'] == 0)
db.execute("update profiles set xp = 1000, xp_spent = 0, goal_day = (now() at time zone 'Asia/Kolkata')::date - 1, goal_freezes = 1 where id = %s", (A,))
d = rpc(A, 'buy_freeze'); check('freeze: buy one with spare XP', d['freezes'] == 2 and d['spare_xp'] == 700, d)
check('freeze: hold at most 2', err(A, 'buy_freeze') is not None)
check('freeze: level XP untouched', db.execute("select xp from profiles where id = %s", (A,)).fetchone()[0] == 1000)
db.execute("update profiles set goal_day = (now() at time zone 'Asia/Kolkata')::date - 1, goal_streak = 6, goal_freezes = 0 where id = %s", (B,))
for _ in range(2):
    m = rpc(B, 'start_match', 'bot', 'gk', None, 1, 10000, None); play(B, m['id'])
d = rpc(B, 'my_day'); check('freeze: day 7 earns one', d['streak'] == 7 and d['freezes'] == 1, d)

# ---- banned players
db.execute("update profiles set banned = true where id = %s", (B,))
check('ban: banned players cannot play', 'suspended' in (err(B, 'start_match', 'bot', 'gk', None, 1, 10000, None) or ''))
db.execute("update profiles set banned = false where id = %s", (B,))

# ---- season card + best tiers
db.execute("update profiles set season = '2026-11', season_pts = 1300 where id = %s", (A,))
db.execute("update profiles set season = '2026-12', season_pts = 0 where id = %s", (A,))
r = rpc(A, 'my_season_result'); check('season: last month\'s result is waiting', r and r['tier'] == 2 and r['pts'] == 1300, r)
rpc(A, 'season_result_seen', '2026-11'); check('season: shown once', rpc(A, 'my_season_result') is None)
check('season: best tier remembered', db.execute("select season_best from profiles where id = %s", (A,)).fetchone()[0] == 2)

# ---- daily question
q = rpc(A, 'daily_question'); check('daily q: everyone gets one with 4 options', q and len(q['options']) == 4 and not q['answered'])
check('daily q: same for everyone', rpc(B, 'daily_question')['q'] == q['q'])
right = db.execute("select a from questions where id = game.daily_q_id((now() at time zone 'Asia/Kolkata')::date)").fetchone()[0]
r = rpc(A, 'answer_daily_question', right); check('daily q: answer and see the stats', r['answered'] and r['stats']['pct'] == 100, r)
wrong = next(o for o in q['options'] if o != right)
r = rpc(B, 'answer_daily_question', wrong); check('daily q: wrong answer counted', r['stats']['pct'] == 50 and r['right'] == right, r)

# ---- tournament
db.execute("delete from tournaments")
db.execute("insert into tournaments (name, topic, starts, ends) values ('Test Cup', 'gk', now() - interval '1 hour', now() + interval '1 day')")
m = rpc(A, 'start_match', 'bot', 'gk', None, 1, 10000, None); play(A, m['id'])
t = rpc(B, 'tournament'); check('tournament: board shows the best score', t['live'] and t['top'][0]['card']['name'] in ('Avi', 'Bea'), t)
db.execute("update tournaments set ends = now() - interval '1 second', starts = now() - interval '1 day'")
rpc(B, 'tournament')
check('tournament: medals handed out at the end', 't_gold' in db.execute("select badges from profiles where id = (select user_id from game.tournament_board((select t from tournaments t limit 1)) where r = 1 limit 1)").fetchone()[0])

# ---- admin
check('admin: players are kept out', 'admins only' in (err(A, 'admin_stats') or ''))
s = rpc(ADM, 'admin_stats'); check('admin: stats', s['users'] >= 3 and 'games_7d' in s, s)
qid = rpc(ADM, 'admin_save_question', json.dumps({'topic_id': 'gk', 'q': 'Admin test question one?', 'a': 'Yes', 'w': ['No', 'Maybe', 'Never'], 'difficulty': 1}))
check('admin: add a question', db.execute("select a from questions where id = %s", (qid,)).fetchone()[0] == 'Yes')
rpc(ADM, 'admin_save_question', json.dumps({'id': qid, 'topic_id': 'gk', 'q': 'Admin test question one?', 'a': 'Sure', 'w': ['No', 'Maybe', 'Never'], 'status': 'hidden'}))
check('admin: edit and hide it', db.execute("select a, status from questions where id = %s", (qid,)).fetchone() == ('Sure', 'hidden'))
r = rpc(ADM, 'admin_import_questions', 'gk', json.dumps([{'q': 'Bulk one here?', 'a': 'A', 'w': ['B', 'C', 'D']}, {'q': 'Bulk one here?', 'a': 'A', 'w': ['B', 'C', 'D']}, {'q': 'Bad', 'a': 'A', 'w': ['B']}]))
check('admin: bulk import skips duplicates and bad rows', r == {'added': 1, 'skipped': 2}, r)
check('admin: question search', rpc(ADM, 'admin_questions', 'gk', 'Bulk one', None, 0)['total'] == 1)
rpc(ADM, 'admin_save', 'event', json.dumps({'id': 'diwali27', 'name': 'Diwali Fest', 'starts': '2027-10-20', 'ends': '2027-11-05', 'topic': 'festive', 'badge': 'festive26', 'goal': 5}))
rpc(ADM, 'admin_save', 'daily', json.dumps({'day': '2027-01-01', 'question_id': qid}))
rpc(ADM, 'admin_save', 'announcement', json.dumps({'title': 'New games are here!', 'body': 'Try Word Chain', 'push': True}))
sc = rpc(ADM, 'admin_schedule')
check('admin: schedule shows events, daily, announcements', any(e['id'] == 'diwali27' for e in sc['events']) and sc['announcements'][0]['title'] == 'New games are here!')
check('announcement: players see it on Home', rpc(A, 'announcements_now')[0]['title'] == 'New games are here!')
rpc(ADM, 'admin_save', 'config', json.dumps({'key': 'off', 'value': ['hum']}))
check('admin: switch a feature off', db.execute("select game.is_off('hum')").fetchone()[0])
rpc(ADM, 'admin_save', 'config', json.dumps({'key': 'off', 'value': []}))
rpc(ADM, 'admin_save', 'mind_prompt', json.dumps({'en': 'A pizza place', 'hi': 'कोई पिज़्ज़ा की जगह', 'ml': 'ഒരു പിസ്സ കട'}))
check('admin: content editable', any(m['en'] == 'A pizza place' for m in rpc(ADM, 'admin_content')['mind_prompts']))
u = rpc(ADM, 'admin_users', 'bea_v26'); check('admin: find a user', len(u) == 1 and u[0]['email'] == 'b@v26.dev')
rpc(ADM, 'admin_user_action', B, 'rename', 'Bea R'); check('admin: rename', db.execute("select name from profiles where id = %s", (B,)).fetchone()[0] == 'Bea R')
check('admin: not on yourself', err(ADM, 'admin_user_action', ADM, 'ban', '') is not None)

# ---- frames
check('frames: locked league frame refused', 'unlocked' in (err(A, 'update_profile', None, None, 'l5') or ''))
db.execute("update profiles set league_best = 5 where id = %s", (A,))
rpc(A, 'update_profile', None, None, 'l5'); check('frames: earned league frame', db.execute("select frame from profiles where id = %s", (A,)).fetchone()[0] == 'l5')
check('frames: badge frame needs the badge', err(A, 'update_profile', None, None, 'b:legend') is not None)
fr = rpc(A, 'my_frames'); check('frames: my_frames', fr['league_best'] == 5 and fr['season_best'] >= 2, fr)
check('recent friends: empty list ok', rpc(A, 'recent_friends') == [])

check('admin: feedback list', isinstance(rpc(ADM, 'admin_feedback'), list))
db.execute("update questions set reports = 2 where id = %s", (qid,))
check('admin: reported questions', any(x['id'] == qid for x in rpc(ADM, 'admin_reported_questions')))

rpc(ADM, 'admin_save', 'couple_prompt', json.dumps({'q': 'Who cooks better?', 'o': ['Me', 'You', 'Both', 'Neither']}))
check('admin: couple prompt added', any(c['q'] == 'Who cooks better?' for c in rpc(ADM, 'admin_content')['couple_prompts']))

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
