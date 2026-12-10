"""App config, crash reports, feedback, blocking and reporting players, admin inbox."""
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
def fails_with(u, fn, *args):
    try: rpc(u, fn, *args); return None
    except Exception as e: return str(e)
def direct(u, sql):
    try:
        with db.transaction():
            db.execute("set local role authenticated"); db.execute("select set_config('request.jwt.claims', %s, true)", (json.dumps({'sub': str(u), 'role': 'authenticated'}),))
            db.execute(sql).fetchall()
        return True
    except Exception: return False

A, B, C, ADM = (new_user(f'{n}@safety.dev') for n in ('a', 'b', 'c', 'adm'))
for u, n in ((A, 'sam_safe'), (B, 'bo_safe'), (C, 'cy_safe'), (ADM, 'admin_safe')): rpc(u, 'create_profile', n, n.split('_')[0].title(), '#ff6b5a')
db.execute("update profiles set is_admin = true where id = %s", (ADM,))

# ---- config
cfg = rpc(None, 'get_config')
check('config readable before sign-in', cfg['min_version'] == 0 and cfg['off'] == [] and cfg['notice'] is None)
check('config table not readable directly', not direct(A, "select * from app_config"))
db.execute("""update app_config set value = '["replay","quick"]' where key = 'off'""")
check('switched-off replay returns nothing', rpc(B, 'replay_match', 'space', 10000) is None)
check('switched-off quick match says so', 'resting' in (fails_with(B, 'quick_match', 'space', 10000) or ''))
db.execute("""update app_config set value = '[]' where key = 'off'""")
check('switched back on', rpc(B, 'quick_match', 'space', 10000) is None)   # queued, nobody else waiting
rpc(B, 'cancel_quick')

# ---- crash reports
check('crash report before sign-in', rpc(None, 'report_crash', '2.0.50', 'Pixel 7', '14', 'java.lang.IllegalStateException: boom\n at X.y(X.kt:1)') == 'thanks')
check('crash report signed in', rpc(A, 'report_crash', '2.0.50', 'Pixel 7', '14', 'java.lang.IllegalStateException: boom\n at X.y(X.kt:2)') == 'thanks')
rpc(A, 'report_crash', '2.0.50', 'Pixel 7', '14', 'java.lang.NullPointerException\n at Z.z')
uid = db.execute("select user_id from crash_reports where stack like '%X.kt:2%'").fetchone()[0]
check('signed-in crash is linked to the player', uid == A)
check('empty crash ignored', rpc(None, 'report_crash', '1', 'x', '1', '  ') == 'empty')
for _ in range(25): rpc(C, 'report_crash', '2.0.50', 'x', '14', 'loop\n at a')
n = db.execute("select count(*) from crash_reports where user_id = %s", (C,)).fetchone()[0]
check('a crash loop is capped per player', n == 20, n)
check('crash table not readable directly', not direct(A, "select * from crash_reports"))

# ---- feedback
check('feedback sent', rpc(A, 'send_feedback', 'bug', 'The timer froze on round 3', '2.0.50', 'Pixel 7') == 'thanks')
check('empty feedback refused', 'characters' in (fails_with(A, 'send_feedback', 'idea', '   ', None, None) or ''))
check('feedback needs sign-in', fails_with(None, 'send_feedback', 'bug', 'x', None, None) is not None)

# ---- blocking
rpc(A, 'friend_request', 'bo_safe'); rpc(B, 'friend_request', 'sam_safe')
check('friends before the block', db.execute("select status from friendships where %s in (user_a, user_b) and %s in (user_a, user_b)", (A, B)).fetchone()[0] == 'accepted')
rpc(A, 'set_partner', B); rpc(B, 'set_partner', A)
live = rpc(B, 'start_match', 'live', 'space', A, 1, 10000, None)
check('block works', rpc(A, 'block_player', B) == 'blocked')
check('block ends the friendship', db.execute("select count(*) from friendships where %s in (user_a, user_b) and %s in (user_a, user_b)", (A, B)).fetchone()[0] == 0)
check('block clears the couple link', db.execute("select partner_pick from profiles where id = %s", (B,)).fetchone()[0] is None
      and db.execute("select partner_pick from profiles where id = %s", (A,)).fetchone()[0] is None)
check('pending live invite cancelled', db.execute("select state from match_players where match_id = %s and user_id = %s", (live['id'], A)).fetchone()[0] == 'left')
check('blocked player cannot re-add (looks like not found)', rpc(B, 'friend_request', 'sam_safe') == 'not_found')
check('blocker is told to unblock first', rpc(A, 'friend_request', 'bo_safe') == 'blocked')
check('blocked player cannot invite to live', fails_with(B, 'start_match', 'live', 'space', A, 1, 10000, None) is not None)
check('my blocks lists them', [x['username'] for x in rpc(A, 'my_blocks')] == ['bo_safe'])
check('block self refused', fails_with(A, 'block_player', A) is not None)

# quick match never pairs blocked players
check('B waits in the queue', rpc(B, 'quick_match', 'space', 10000) is None)
check('A is not paired with B', rpc(A, 'quick_match', 'space', 10000) is None)
rpc(A, 'cancel_quick'); rpc(B, 'cancel_quick')

# replay never plays a blocked player's game
m = rpc(B, 'start_match', 'bot', 'space', None, 1, 10000, None)
for r in range(7): rpc(B, 'get_round', m['id'], r); rpc(B, 'submit_answer', m['id'], r, 0, 3000)
rpc(B, 'finish_match', m['id'], False)
rp = rpc(A, 'replay_match', 'space', 10000)
check('replay skips a blocked player', rp is None or rp['bot']['username'] != 'bo_safe', rp and rp['bot'])
rp = rpc(C, 'replay_match', 'space', 10000)
check('others still get that replay', rp is not None)

check('unblock works', rpc(A, 'unblock_player', B) == 'unblocked' and rpc(A, 'my_blocks') == [])
check('after unblock they can be friends again', rpc(B, 'friend_request', 'sam_safe') == 'sent')

# ---- reporting
check('report sent', rpc(C, 'report_player', B, 'name', 'rude username', None, False) == 'thanks')
check('report again updates, no duplicate', rpc(C, 'report_player', B, 'name', None, None, False) == 'thanks'
      and db.execute("select count(*) from player_reports where reporter = %s", (C,)).fetchone()[0] == 1)
check('report and block together', rpc(C, 'report_player', A, 'rude', None, None, True) == 'thanks'
      and [x['username'] for x in rpc(C, 'my_blocks')] == ['sam_safe'])
check('report self refused', fails_with(C, 'report_player', C, 'name', None, None, False) is not None)

# ---- admin
check('admin inbox is admins only', 'admins only' in (fails_with(A, 'admin_inbox') or ''))
ib = rpc(ADM, 'admin_inbox')
check('admin sees feedback', len(ib['feedback']) == 1 and ib['feedback'][0]['by']['username'] == 'sam_safe')
check('admin sees reports', len(ib['reports']) == 2 and any(r['player']['username'] == 'bo_safe' for r in ib['reports']))
check('admin sees crashes grouped', any(c['first'].startswith('java.lang.IllegalStateException') and c['count'] == 2 for c in ib['crashes']))
rpc(ADM, 'admin_close', 'feedback', ib['feedback'][0]['id'])
check('closing feedback hides it', rpc(ADM, 'admin_inbox')['feedback'] == [])
check('admin close is admins only', 'admins only' in (fails_with(A, 'admin_close', 'report', 1) or ''))

# ---- deleting an account keeps working with the new tables
rpc(C, 'delete_account')
check('account delete removes their blocks and reports', db.execute("select count(*) from blocks where user_id = %s", (C,)).fetchone()[0] == 0
      and db.execute("select count(*) from player_reports where reporter = %s", (C,)).fetchone()[0] == 0)
check('their crash reports stay, without a name', db.execute("select count(*) from crash_reports where user_id is null and stack = 'loop\n at a'").fetchone()[0] == 20)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
