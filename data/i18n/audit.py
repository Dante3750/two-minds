"""Lists English UI strings in the app that have no Hindi or Malayalam translation.
Run: python3 data/i18n/audit.py [--json out.json]"""
import re, os, sys, json
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../android/app/src/main/java/io/github/dante3750/twominds')
def read(p): return open(os.path.join(root, p), encoding='utf-8').read()
def unesc(s): return s.encode('utf-8').decode('unicode_escape').encode('latin-1').decode('utf-8') if '\\' in s else s
LIT = r'"((?:[^"\\\n]|\\.)*)"'
def keys_of(text):
    return {unesc(m.group(1)) for m in re.finditer(LIT + r'\s+to\s+' + LIT, text)}
i18n, ml, more = read('ui/I18n.kt'), read('ui/I18nMl.kt'), read('ui/I18nMore.kt')
mi = more.index('val ML_MORE')
HI = keys_of(i18n) | keys_of(more[:mi]); ML = keys_of(ml) | keys_of(more[mi:])
tmpl = lambda t: [re.compile('^' + re.escape(k).replace(r'\{0\}', '(.+)').replace(r'\{1\}', '(.+)').replace(r'\{2\}', '(.+)') + '$') for k in t if '{' in k]
HI_T, ML_T = tmpl(HI), tmpl(ML)
CALLS = r'\b(?:Txt|Small|Btn|H1|H2|TopBar|tr|Chip|SectionHead|Label|Empty|toast|HandTxt|SerifTxt|Banner|TodayCard|Way|GameCard|GameT|InboxItem|Field|post|RowHead|Legend|StreakStat|Stat|Tabs|listOf)\s*\('
skip_files = {'ui/I18n.kt', 'ui/I18nMl.kt', 'ui/I18nMore.kt', 'ui/IconPaths.kt', 'screens/PrivacyText.kt'}
found = {}
for dp, _, fs in os.walk(root):
    for f in fs:
        if not f.endswith('.kt'): continue
        rel = os.path.relpath(os.path.join(dp, f), root)
        if rel in skip_files: continue
        src = read(rel)
        for m in re.finditer(CALLS, src):
            # the string literals in this call's argument list (up to the matching paren, roughly)
            depth, j = 1, m.end()
            while j < len(src) and depth:
                depth += {'(': 1, ')': -1}.get(src[j], 0); j += 1
            for lm in re.finditer(LIT, src[m.end():j]):
                s = unesc(lm.group(1))
                if '$' in s:
                    # "$name hummed a song" -> "{0} hummed a song": needs a template
                    n = [0]
                    def sub(_):
                        n[0] += 1; return '{%d}' % (n[0] - 1)
                    s = re.sub(r'\$\{[^}]*\}|\$[A-Za-z_]\w*', sub, s)
                    if not re.search('[A-Za-z]{3}', re.sub(r'\{\d\}', '', s)): continue
                if len(s.strip()) < 2 or not re.search('[A-Za-z]', s): continue
                if not (re.search(r'[A-Z]', s[:1]) or ' ' in s.strip()): continue          # ids, keys, icon names
                if re.fullmatch(r'[#a-z_:./0-9-]+', s) or s.startswith('http') or s.startswith('#'): continue
                found.setdefault(s, rel)
def has(s, keys, ts): return s in keys or s.strip() in keys or any(t.match(s) for t in ts)
miss_hi = sorted(s for s in found if not has(s, HI, HI_T))
miss_ml = sorted(s for s in found if not has(s, ML, ML_T))
print(f'UI strings: {len(found)} · missing Hindi: {len(miss_hi)} · missing Malayalam: {len(miss_ml)}')
if '--json' in sys.argv:
    out = sys.argv[sys.argv.index('--json') + 1]
    json.dump({'hi': miss_hi, 'ml': miss_ml, 'where': {s: found[s] for s in set(miss_hi) | set(miss_ml)}}, open(out, 'w'), ensure_ascii=False, indent=1)
else:
    for s in sorted(set(miss_hi) | set(miss_ml)): print(f'  [{found[s]}] {s}')
