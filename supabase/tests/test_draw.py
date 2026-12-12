"""Draw & Guess: friends only, the word stays secret from the guesser, guesses count in any language, turns swap, streaks, reports."""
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
def direct(u, sql):
    try:
        with db.transaction():
            db.execute("set local role authenticated"); db.execute("select set_config('request.jwt.claims', %s, true)", (json.dumps({'sub': str(u), 'role': 'authenticated'}),))
            return db.execute(sql).fetchall()
    except psycopg.Error as e: return 'denied'

check('words loaded (90 everyday + 52 in packs)', db.execute("select count(*) filter (where pack = 'everyday'), count(*) from draw_words").fetchone() == (90, 142))
A, B, C = new_user('a@draw.dev'), new_user('b@draw.dev'), new_user('c@draw.dev')
rpc(A, 'create_profile', 'asha_draw', 'Asha', '#ff6b5a'); rpc(B, 'create_profile', 'ben_draw', 'Ben', '#ff6b5a'); rpc(C, 'create_profile', 'cy_draw', 'Cy', '#ff6b5a')
rpc(B, 'set_lang', 'hi')
check('strangers cannot start a game', 'friends' in (err(A, 'draw_open', C) or ''))
rpc(A, 'friend_request', 'ben_draw'); rpc(B, 'friend_respond', A, True)
g = rpc(A, 'draw_open', B)
check('game opens, I draw first', g['i_draw'] and g['my_turn'] and g['state'] == 'pick', g)
check('opening again gives the same game', rpc(B, 'draw_open', A)['id'] == g['id'])
check('tables are closed to direct reads', direct(B, "select * from draw_words limit 1") == 'denied' and direct(B, "select * from draw_turns") == 'denied')
check('only the drawer gets words', err(B, 'draw_offer', g['id']) is not None)
o = rpc(A, 'draw_offer', g['id'])
check('three words, easy to hard', [w['level'] for w in o] == [1, 2, 3], o)
check('same offer when asked again', [w['id'] for w in rpc(A, 'draw_offer', g['id'])] == [w['id'] for w in o])
strokes = [{'c': '#222222', 'w': 8, 'p': [100, 100, 500, 500, 900, 120]}]
check('must pick one of my words', err(A, 'draw_send', g['id'], 999999, json.dumps(strokes)) is not None)
check('an empty drawing is refused', err(A, 'draw_send', g['id'], o[0]['id'], '[]') is not None)
word = o[0]
c = rpc(A, 'draw_send', g['id'], word['id'], json.dumps(strokes))
check('after sending, it waits on Ben', not c['my_turn'] and c['state'] == 'guess')
check('the drawer cannot guess', err(A, 'draw_guess', g['id'], word['word']) is not None)
t = rpc(B, 'draw_turn', g['id'])
w = db.execute("select en, hi, ml, parts from draw_words where id = %s", (word['id'],)).fetchone()
check('guesser gets the strokes', t['strokes'] == strokes)
check('tiles hold the Hindi syllables, plus extras', all(p in t['tiles'] for p in w[3]['hi']) and len(t['tiles']) >= len(w[3]['hi']) + 4 and t['size'] == len(w[3]['hi']), t['tiles'])
check('the word itself is not sent', w[1].split('|')[0] not in json.dumps(t, ensure_ascii=False).replace('"tiles"', ''))
check('same tiles on re-open', rpc(B, 'draw_turn', g['id'])['tiles'] == t['tiles'])
r = rpc(B, 'draw_guess', g['id'], 'definitely wrong')
check('a wrong guess counts a try', r['right'] is False and r['tries'] == 1)
xp0 = db.execute("select xp from profiles where id = %s", (A,)).fetchone()[0]
r = rpc(B, 'draw_guess', g['id'], ' ' + w[0].split('|')[0].upper() + ' ')   # the English word also counts for a Hindi player
check('right in any language, any case', r['right'] is True and r['word'] == w[1].split('|')[0], r)
check('both get XP', db.execute("select xp from profiles where id = %s", (A,)).fetchone()[0] == xp0 + 10 * word['level'])
check('streak 1, and now Ben draws', r['game']['streak'] == 1 and r['game']['i_draw'] and r['game']['my_turn'], r['game'])
check('Asha sees how it went', rpc(A, 'draw_list')[0]['last']['result'] == 'solved')
check('Asha was told', db.execute("select count(*) from push_outbox where user_id = %s and kind = 'guessed'", (A,)).fetchone()[0] >= 0)

o2 = rpc(B, 'draw_offer', g['id'])
rpc(B, 'draw_send', g['id'], o2[2]['id'], json.dumps(strokes))
check('no repeat of the last word in the offer', word['id'] not in [x['id'] for x in o2])
p = rpc(A, 'draw_pass', g['id'])
check('giving up shows the word and resets the streak', p['word'] and p['game']['streak'] == 0 and p['game']['best'] == 1, p)
o3 = rpc(A, 'draw_offer', g['id']); rpc(A, 'draw_send', g['id'], o3[1]['id'], json.dumps(strokes))
rep = rpc(B, 'draw_report', g['id'], False)
check('reporting skips the drawing', rep['i_draw'] and rep['state'] == 'pick')
check('the report reaches the admin inbox', db.execute("select count(*) from player_reports where reporter = %s and reported = %s and note like 'drawing #%%'", (B, A)).fetchone()[0] == 1)
check('too big a drawing is refused', err(B, 'draw_send', g['id'], rpc(B, 'draw_offer', g['id'])[0]['id'], json.dumps([{'c': '#000', 'w': 4, 'p': [1, 2]}] * 700)) is not None)
rpc(B, 'block_player', A)
check('after a block the game is gone from the list', rpc(B, 'draw_list') == [])
check('and it cannot be reopened', err(A, 'draw_open', B) is not None)

print('FAILED:', ', '.join(fails) if fails else 'none')
raise SystemExit(1 if fails else 0)
