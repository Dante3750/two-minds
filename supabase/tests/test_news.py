"""Current Affairs: the news file importer."""
import json, os, psycopg
DSN = f"host={os.environ.get('PGHOST', '/var/tmp/tmpg')} port={os.environ.get('PGPORT', '54329')} user=postgres dbname=twominds_test"
db = psycopg.connect(DSN, autocommit=True)
fails = []
def check(name, ok, extra=''):
    print(('PASS ' if ok else 'FAIL ') + name, extra if not ok else '')
    if not ok: fails.append(name)
check('topic exists', db.execute("select name from topics where id = 'news'").fetchone() == ('Current Affairs',))
rows = [
  {"q": "Which country hosted the test summit in this week's news?", "a": "Testland", "w": ["Mockovia", "Stubistan", "Fakeria"], "d": 2, "week": "2026-11-30"},
  {"q": "Bad row with only two wrong answers?", "a": "A", "w": ["B", "C"], "week": "2026-11-30"},
  {"q": "Duplicate answers are refused here?", "a": "A", "w": ["A", "B", "C"], "week": "2026-11-30"},
]
n = db.execute("select game.news_rows(%s::jsonb)", (json.dumps(rows),)).fetchone()[0]
check('only the valid row is added', n == 1, n)
check('second import adds nothing', db.execute("select game.news_rows(%s::jsonb)", (json.dumps(rows),)).fetchone()[0] == 0)
r = db.execute("select source, license from questions where topic_id = 'news'").fetchone()
check('marked as news with its week', r[0] == 'news' and '2026-11-30' in r[1], r)
db.execute("update questions set added_at = now() - interval '200 days' where topic_id = 'news'")
db.execute("select game.news_tick()")
check('old news gets hidden', db.execute("select status from questions where topic_id = 'news'").fetchone()[0] == 'hidden')
check('the real news file is valid', all(len(x['w']) == 3 and x['q'] and x['a'] for x in json.load(open(os.path.join(os.path.dirname(__file__), '../../data/news.json')))))
print('FAILED:', fails or 'none')
if fails: raise SystemExit(1)
