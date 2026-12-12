#!/usr/bin/env python3
"""Turns one CI run's logs into a short report: unit tests, database tests, the phone test, and what failed.
Usage: report.py <results dir> <out.md>   (results/<artifact name>/<files>, as download-artifact leaves them)"""
import glob, os, re, sys
import xml.etree.ElementTree as ET
root, out = sys.argv[1], sys.argv[2]
env = os.environ.get
icon = lambda r: {'success': '✅', 'failure': '❌', 'cancelled': '⏹️', 'skipped': '⏭️'}.get(r or '', '❔')
lines = [f"# Test report · build {env('RUN_NUMBER', '?')} · `{env('BRANCH', '?')}` · `{(env('SHA') or '')[:7]}`", '',
         f"[Open the run]({env('RUN_URL', '')})", '',
         '| Stage | Result |', '|---|---|',
         f"| Build + unit tests | {icon(env('APK'))} {env('APK')} |",
         f"| Database tests | {icon(env('BACKEND'))} {env('BACKEND')} |",
         f"| Phone (emulator) test | {icon(env('PHONE'))} {env('PHONE')} |",
         f"| Published APK | {'✅ yes' if all(env(k) == 'success' for k in ('APK', 'BACKEND', 'PHONE')) else '❌ no (something above failed)'} |", '']

# unit tests (JUnit XML)
tests = fails = 0; failed = []
for f in glob.glob(os.path.join(root, 'unit-results', '**', '*.xml'), recursive=True):
    t = ET.parse(f).getroot()
    for c in t.iter('testcase'):
        tests += 1
        if c.find('failure') is not None or c.find('error') is not None:
            fails += 1; failed.append(f"{c.get('classname', '').split('.')[-1]}.{c.get('name')}")
lines += ['## Unit tests', f'{tests - fails} of {tests} passed.' if tests else 'No results (the build may have failed before the tests ran).']
lines += [f'- ❌ {x}' for x in failed] + ['']

# database tests: "PASS name" / "FAIL name" lines, one suite per file
def pf(path):
    txt = open(path, errors='replace').read() if os.path.exists(path) else ''
    return re.findall(r'^PASS (.+)$', txt, re.M), re.findall(r'^FAIL (.+)$', txt, re.M), txt
p, f, txt = pf(os.path.join(root, 'backend-log', 'backend.log'))
lines += ['## Database tests', f'{len(p)} checks passed, {len(f)} failed.' if p or f else 'No log.']
lines += [f'- ❌ {x.strip()}' for x in f]
m = re.search(r'FAILED in (\S+)', txt)
if m: lines.append(f'- ❌ a migration failed to apply: `{m.group(1)}`')
lines.append('')

# phone test
p, f, txt = pf(os.path.join(root, 'phone-log', 'drive.log'))
lines += ['## Phone test (real app on an emulator)', f'{len(p)} checks passed, {len(f)} failed.' if p or f else 'No log (the emulator may not have started).']
lines += [f'- ❌ {x.strip()}' for x in f]
if p: lines += ['', '<details><summary>Every check</summary>', ''] + [f'- ✅ {x.strip()}' for x in p] + [f'- ❌ {x.strip()}' for x in f] + ['', '</details>']
lines += ['', 'Screenshots from the phone test are on the `ci-phone-screens-' + (env('BRANCH') or '') + '` release.']
open(out, 'w').write('\n'.join(lines) + '\n')
print('\n'.join(lines[:12]))
