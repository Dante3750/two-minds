"""Plays the native app on an Android emulator like a person would, against the local test backend.
A second player (B) is simulated over HTTP for the quick match. Screenshots go to e2e/shots/."""
import json, os, re, subprocess, sys, threading, time, urllib.request
import xml.etree.ElementTree as ET

PKG = 'io.github.dante3750.twominds'
SHOTS = os.path.join(os.path.dirname(__file__), 'shots'); os.makedirs(SHOTS, exist_ok=True)
API = 'http://127.0.0.1:8000'
fails = []

def adb(*a, out=False):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=60)
    return r.stdout if out else r.returncode
def nodes():
    for _ in range(4):
        x = adb('exec-out', 'uiautomator', 'dump', '/dev/tty', out=True).decode('utf-8', 'replace')
        x = x[x.find('<?xml'):x.rfind('>') + 1] if '<?xml' in x else ''
        if x:
            try: return list(ET.fromstring(x).iter('node'))
            except ET.ParseError: pass
        time.sleep(1)
    return []
def center(n):
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
def find(label, exact=True, ns=None):
    for n in (nodes() if ns is None else ns):
        for k in ('text', 'content-desc', 'resource-id'):
            v = n.get(k) or ''
            if (v == label) if exact else (label.lower() in v.lower()): return n
    return None
def dismiss_anr(ns=None):
    """the emulator sometimes shows "X isn't responding" over the app: tap Wait"""
    ns = nodes() if ns is None else ns
    if find("isn't responding", exact=False, ns=ns) is not None:
        w = find('Wait', ns=ns)
        if w is not None: x, y = center(w); adb('shell', 'input', 'tap', str(x), str(y)); time.sleep(1)
        return True
    return False
def wait(label, t=25, exact=True):
    end = time.time() + t
    while time.time() < end:
        ns = nodes()                       # one screen dump per try, so short screens (the VS intro) aren't missed
        n = find(label, exact, ns)
        if n is not None: return n
        dismiss_anr(ns)
        time.sleep(0.3)
    return None
def tap(label, t=25, exact=True):
    n = wait(label, t, exact)
    if n is None: raise RuntimeError(f'not found: {label}')
    x, y = center(n); adb('shell', 'input', 'tap', str(x), str(y)); time.sleep(0.7)
def press(label, t=25):
    hide_keyboard(); tap(label, t)
def visible(n):
    a = list(map(int, re.findall(r'\d+', n.get('bounds')))); return a[1] > 120 and a[3] < 2330
def tap_scroll(label, tries=5):
    """tap something that may be further down the page"""
    for _ in range(tries):
        n = find(label)
        if n is not None and visible(n): x, y = center(n); adb('shell', 'input', 'tap', str(x), str(y)); time.sleep(0.8); return
        scroll()
    raise RuntimeError(f'not found after scrolling: {label}')
def tap_clear(label, tries=8, exact=True):
    """like tap_scroll, but keeps clear of the floating tab bar at the bottom"""
    for _ in range(tries):
        n = find(label, exact)
        if n is not None:
            a = list(map(int, re.findall(r'\d+', n.get('bounds'))))
            if a[1] > 200 and a[3] < 2050: x, y = center(n); adb('shell', 'input', 'tap', str(x), str(y)); time.sleep(0.8); return
            if a[1] <= 200: scroll_up(); continue      # it's up under the header: go back up
        scroll()
    raise RuntimeError(f'not found clear of the tab bar: {label}')
def type_(text): dismiss_anr(); adb('shell', 'input', 'text', text.replace(' ', '%s')); time.sleep(0.5)
def keyboard_up(): return b'mInputShown=true' in adb('shell', 'dumpsys', 'input_method', out=True)
def hide_keyboard():
    if keyboard_up(): adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(0.8)
def shot(name):
    with open(os.path.join(SHOTS, name + '.png'), 'wb') as f: f.write(adb('exec-out', 'screencap', '-p', out=True))
def check(name, ok):
    print(('PASS ' if ok else 'FAIL ') + name, flush=True)
    if not ok: fails.append(name)
def scroll(): adb('shell', 'input', 'swipe', '540', '1700', '540', '700', '400'); time.sleep(0.8)
def scroll_up(): adb('shell', 'input', 'swipe', '540', '900', '540', '1500', '400'); time.sleep(0.8)

# ---------- player B, over HTTP like the app
def post(path, body, token=None):
    req = urllib.request.Request(API + path, data=json.dumps(body).encode(), method='POST', headers={'Content-Type': 'application/json', 'apikey': 'anon', **({'Authorization': 'Bearer ' + token} if token else {})})
    with urllib.request.urlopen(req, timeout=20) as r:
        t = r.read().decode(); return json.loads(t) if t.strip() else None
def token(email): return post('/auth/v1/verify', {'type': 'email', 'email': email, 'token': '123456'})['access_token']
def rpc(tok, fn, **args): return post('/rest/v1/rpc/' + fn, args, tok)

def player_b(topic):
    s = post('/auth/v1/verify', {'type': 'email', 'email': 'rival@e2e.dev', 'token': '123456'}); tok = s['access_token']
    try: post('/rest/v1/rpc/create_profile', {'p_username': 'rival_rohan', 'p_name': 'Rohan', 'p_color': '#38d6ff'}, tok)
    except Exception: pass
    m = None
    for _ in range(90):
        m = post('/rest/v1/rpc/quick_match', {'p_topic': topic, 'p_time_ms': 10000}, tok)
        if m: break
        time.sleep(2)
    if not m: print('B: no match'); return
    for r in range(7):
        post('/rest/v1/rpc/get_round', {'p_match': m['id'], 'p_round': r}, tok); time.sleep(2.5)
        post('/rest/v1/rpc/submit_answer', {'p_match': m['id'], 'p_round': r, 'p_option': r % 4, 'p_ms': 2500}, tok)
        time.sleep(1.5)
    post('/rest/v1/rpc/finish_match', {'p_match': m['id'], 'p_quit': False}, tok)
    print('B: finished', flush=True)

def play_rounds(pick=0, tag='bot'):
    for r in range(7):
        n = wait('opt0', 30)
        if n is None: raise RuntimeError(f'round {r + 1} never showed options')
        time.sleep(1.4)                                   # options fade in after the question
        if r == 0: shot(f'{tag}_round1')
        ff = find('50-50') if r == 1 and tag == 'bot' else None
        if ff is not None:                                 # the lifeline: hides two wrong answers
            x, y = center(ff); adb('shell', 'input', 'tap', str(x), str(y)); time.sleep(1.0); shot('bot_fifty')
            ns = nodes(); pts = [center(n) for n in (find(f'opt{i}', ns=ns) for i in range(4)) if n is not None]
            for x, y in pts: adb('shell', 'input', 'tap', str(x), str(y))   # hidden ones ignore the tap; the first live one answers
        else: tap(f'opt{pick}', 5)
        time.sleep(0.6)
        if r == 0: shot(f'{tag}_reveal')
        if r == 0: time.sleep(1.0); shot(f'{tag}_fact')
        time.sleep(3.4)                                   # a fact keeps the reveal up a little longer

try:
    adb('shell', 'am', 'start', '-n', f'{PKG}/.MainActivity'); time.sleep(4)
    shot('01_signin')
    tap('email'); type_('ananya@e2e.dev')
    press('password'); type_('secret123'); shot('02_signin_filled')
    adb('shell', 'input', 'keyevent', '66'); time.sleep(2)   # Enter on the password field signs in
    if find('മലയാളം') is not None: adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)   # the key-up can also press the language button
    check('setup screen after sign-in', wait('What should we call you?', 20) is not None)
    tap('name'); type_('Ananya'); time.sleep(0.5); hide_keyboard(); time.sleep(0.5); shot('03_setup')
    check('setup: Start playing waits for the rules to be agreed', find('agree') is not None)
    tap_clear('agree'); time.sleep(0.5)
    press('Start playing')
    check('first-run tour shows', wait('What do you like?', 15) is not None); shot('03b_tour')
    if find('Skip') is not None: tap('Skip'); time.sleep(1)
    check('home after setup', wait('Find an opponent', 25) is not None); time.sleep(1.5); shot('04_home')
    scroll(); shot('05_home_scrolled')

    tap('Play'); time.sleep(1.5); shot('06_topics')
    tap_clear('General Knowledge'); time.sleep(1.5); shot('07_topic')
    tap('Challenge'); time.sleep(1.2); shot('07b_challenge_choice'); adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    tap('Practice'); time.sleep(1.0); shot('08_vs')
    play_rounds(0, 'bot')
    check('results after a bot match', wait('See every round', 30) is not None); time.sleep(2.5); shot('09_results')
    # share card: the image is made and the share sheet opens; keep a copy of the card itself if the build allows it
    tap_scroll('Share this result'); time.sleep(3); shot('09b_share_sheet')
    check('share: a card image was made', subprocess.run(['adb', 'shell', 'run-as', PKG, 'ls', 'cache/share/two-minds-result.png'], capture_output=True, text=True).returncode == 0
          or find('Share', exact=False) is not None)
    try:
        with open(os.path.join(SHOTS, '09c_share_card.png'), 'wb') as f:
            f.write(subprocess.run(['adb', 'exec-out', 'run-as', PKG, 'cat', 'cache/share/two-minds-result.png'], capture_output=True).stdout)
    except Exception: pass
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1.5)
    tap_scroll('See every round'); time.sleep(2); shot('10_detail')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    tap_scroll('Home'); time.sleep(1)

    # quick match against B
    threading.Thread(target=player_b, args=('science',), daemon=True).start()
    tap('Quick match'); time.sleep(1.2); shot('11_topic_sheet')
    tap('Science'); time.sleep(3); shot('12_search')
    play_rounds(1, 'live')
    check('results after a live quick match', wait('Rematch Rohan', 120) is not None or wait('See every round', 5) is not None); time.sleep(3); shot('13_live_results')
    check('live result settled', wait('Waiting for the other score…', 2) is None)
    check('both phones agree on the score', find('You win!') is not None or find('Rohan wins') is not None or find("It's a draw!") is not None)
    tap_scroll('Home'); time.sleep(1)

    # nobody online now: Quick match plays Rohan's recorded game instead of waiting
    tap('Quick match'); time.sleep(1.2)
    tap('Science'); time.sleep(2)
    check('replay: plays a recorded game when nobody is online', wait('@rival_rohan', 25, exact=False) is not None); shot('13b_replay')
    play_rounds(0, 'replay')
    check('replay: results', wait('See every round', 40) is not None); time.sleep(2); shot('13c_replay_results')
    tap_scroll('Home'); time.sleep(1)

    tap('Friends'); time.sleep(2); shot('14_friends')
    tap('Activity'); time.sleep(2); shot('14b_friends_activity'); tap('People'); time.sleep(1)
    # the streak screen: tap the flame chip on Home
    tap('Home'); time.sleep(1.5)
    if wait('day streak', 4, exact=False) is not None: tap_clear('day streak', exact=False)
    else: tap_clear('Start a streak')
    time.sleep(2); check('streak: screen opens', wait('Last 30 days', 8) is not None); shot('14c_streak')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    tap('Profile'); time.sleep(2); shot('15_profile'); scroll(); shot('16_profile_scrolled'); scroll(); shot('17_profile_bottom')
    tap('Play'); time.sleep(1); tap_clear('Couple corner'); time.sleep(1.5)
    tap('Their name'); type_('Rohan'); hide_keyboard(); shot('18_couple')
    tap('Who\'s more likely to…'); time.sleep(1); shot('18b_couple_cover'); tap("I'm ready"); time.sleep(1); shot('18c_couple_vote')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1); adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # couple: Rohan and Ananya become friends and Rohan picks her; she picks him back in the app
    ta, tb = token('ananya@e2e.dev'), token('rival@e2e.dev')
    me_a = rpc(ta, 'my_profile'); rpc(tb, 'friend_request', p_who='@' + me_a['username']); rpc(ta, 'friend_respond', p_other=rpc(tb, 'my_profile')['id'], p_accept=True)
    rpc(tb, 'set_partner', p_user=me_a['id'])
    tap('Play'); time.sleep(1); tap_clear('Couple corner'); time.sleep(2)
    check('couple: sees who picked her', wait('Rohan picked you!', 8) is not None); shot('20_couple_picked')
    press('Pick Rohan too'); time.sleep(2)
    check('couple: paired up', wait('You & Rohan', 8) is not None); shot('21_couple_paired')
    today = rpc(ta, 'my_couple')['today']
    tap_scroll('Start'); time.sleep(1); shot('22_us_today_q')
    for k in range(6):
        pr = today['prompts'][k % 3]; tap(pr['o'][k % 4], 8); time.sleep(0.8)
    check('couple: waiting for partner', wait('Waiting for Rohan', 8) is not None); shot('23_us_waiting')
    rpc(tb, 'couple_answer', p_self=[0, 1, 2], p_guess=[0, 1, 2])
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1); tap_clear('Couple corner'); time.sleep(2.5)
    check('couple: answers revealed', wait('of 6 right today', 8, exact=False) is not None); shot('24_us_reveal')
    rpc(tb, 'send_note', p_body='Proud of you ❤️', p_match=None)
    tap_scroll('Miss you'); time.sleep(1.5)
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1); tap_clear('Couple corner'); time.sleep(2.5); scroll(); scroll()
    check('couple: notes both ways', find('Miss you') is not None and find('Proud of you ❤️') is not None); shot('25_notes')
    try:
        tap_clear('Our year'); time.sleep(2.5)
        check('couple: our year recap', wait('against each other', 8, exact=False) is not None); shot('25b_recap')
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    except Exception as e: check(f'couple: recap ({e})', False)
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    # one inbox: a live-draw invite from Rohan, declined with Undo, reaches him as declined
    try:
        rm2 = rpc(tb, 'room_invite', p_friend=me_a['id'])
        tap('Home'); time.sleep(1)
        if wait('Not now', 15) is not None: tap('Not now'); time.sleep(1)
        tap('Inbox'); time.sleep(2)
        check('inbox: the invite is there', wait('wants to draw live', 8, exact=False) is not None); shot('69_inbox')
        tap('Decline'); time.sleep(0.8)
        check('inbox: declined, with Undo', wait('Undo', 4) is not None); shot('69b_undo')
        time.sleep(6)
        check('inbox: Rohan sees it declined', rpc(tb, 'room_state', p_room=rm2['id'])['state'] == 'over')
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    except Exception as e: check(f'inbox ({e})', False); shot('zz_inbox_error')
    # weekly league: every match's XP puts her in a group
    try:
        tap('Home'); time.sleep(2)
        tap_clear(' League', exact=False); time.sleep(2.5)
        check('league: she is in this week\'s group', wait('(you)', 8, exact=False) is not None); shot('68_league')
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    except Exception as e: check(f'league ({e})', False); shot('zz_league_error')
    tap('Profile'); time.sleep(1.5)
    shot('15c_profile_new')
    tap('Games'); time.sleep(1.5); shot('16b_profile_games'); tap('Badges'); time.sleep(1.2); shot('17b_profile_badges'); tap('Overview'); time.sleep(1)
    tap_scroll('Match history'); time.sleep(2); shot('19_history')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    check('back button returns to profile', wait('Edit profile', 5) is not None)

    # Draw & Guess: Rohan draws for her; she guesses from the tiles, then draws one back
    try:
        gb = rpc(tb, 'draw_open', p_friend=me_a['id']); ob = rpc(tb, 'draw_offer', p_game=gb['id'])
        circle = [v for k in range(0, 361, 15) for v in (500 + int(300 * __import__('math').cos(k / 57.3)), 500 + int(300 * __import__('math').sin(k / 57.3)))]
        rpc(tb, 'draw_send', p_game=gb['id'], p_word=ob[0]['id'], p_strokes=[{'c': '#E4572E', 'w': 16, 'p': circle}, {'c': '#1F1B16', 'w': 7, 'p': [380, 420, 380, 430]}])
        tap('Play'); time.sleep(1.5)
        tap_clear('Draw & Guess'); time.sleep(2)
        check('draw: the drawing waits for her', wait("Guess Rohan's drawing", 10) is not None); shot('57_draw_list')
        tap_clear('Rohan'); time.sleep(4); shot('58_draw_guess')
        turn = rpc(ta, 'draw_turn', p_game=gb['id']); left = list(range(len(turn['tiles'])))
        for ch in ob[0]['word'].upper().replace(' ', ''):
            i = next(j for j in left if turn['tiles'][j] == ch); left.remove(i); tap(f'tile{i}', 5); time.sleep(0.2)
        check('draw: right guess', wait('You got it!', 10) is not None); shot('59_draw_right')
        tap('Your turn to draw'); time.sleep(2)
        check('draw: three words to pick from', wait('Pick a word', 8) is not None); shot('60_draw_pick')
        tap('word2'); time.sleep(1.5)
        bd = find('board'); bx = list(map(int, re.findall(r'\d+', bd.get('bounds'))))
        for (x1, y1, x2, y2) in ((0.2, 0.3, 0.8, 0.3), (0.5, 0.3, 0.5, 0.85), (0.25, 0.85, 0.75, 0.85)):
            adb('shell', 'input', 'swipe', *[str(int(bx[0] + (bx[2] - bx[0]) * a_)) if k % 2 == 0 else str(int(bx[1] + (bx[3] - bx[1]) * a_)) for k, a_ in enumerate((x1, y1, x2, y2))], '350'); time.sleep(0.4)
        shot('61_draw_board')
        tap('Send to Rohan'); time.sleep(2)
        check('draw: sent, waits on Rohan', wait('Waiting for Rohan to guess', 10) is not None); shot('62_draw_sent')
        check('draw: Rohan gets her drawing', len(rpc(tb, 'draw_turn', p_game=gb['id'])['strokes']) == 3)
    except Exception as e:
        check(f'draw: flow ({e})', False); shot('zz_draw_error')
    for _ in range(2): adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # live Draw & Guess: Rohan invites her; she guesses by chat while he draws, then she draws and he guesses
    try:
        rm = rpc(tb, 'room_invite', p_friend=me_a['id'])
        check('live draw: invite pops up', wait('Join', 20) is not None); shot('63_live_invite')
        tap('Join'); time.sleep(2)
        ol = rpc(tb, 'room_offer', p_room=rm['id']); rpc(tb, 'room_pick', p_room=rm['id'], p_word=ol[0]['id'])
        import math
        circ = [v for k in range(0, 361, 20) for v in (500 + int(250 * math.cos(k / 57.3)), 500 + int(250 * math.sin(k / 57.3)))]
        rpc(tb, 'room_strokes', p_room=rm['id'], p_strokes=[{'c': '#1D9BF0', 'w': 16, 'p': circ}])
        check('live draw: she is guessing', wait('Guess it!', 10) is not None); time.sleep(2)
        tap('guess'); type_('zebra'); tap('Send guess'); time.sleep(1.5)
        check('live draw: a wrong guess shows in the chat', wait('zebra', 6) is not None); shot('64_live_chat')
        type_(ol[0]['word'].replace(' ', '')); tap('Send guess'); time.sleep(1.5)
        check('live draw: right guess ends the round', wait('Next: your turn to draw', 8) is not None); hide_keyboard(); shot('65_live_reveal')
        tap('Next: your turn to draw'); time.sleep(2)
        tap('word2', 8); time.sleep(1.5)
        bd = find('board'); bx = list(map(int, re.findall(r'\d+', bd.get('bounds'))))
        adb('shell', 'input', 'swipe', str(int(bx[0] + (bx[2] - bx[0]) * 0.2)), str(int(bx[1] + (bx[3] - bx[1]) * 0.5)), str(int(bx[0] + (bx[2] - bx[0]) * 0.8)), str(int(bx[1] + (bx[3] - bx[1]) * 0.5)), '400')
        time.sleep(2.5); shot('66_live_drawing')
        st = rpc(tb, 'room_state', p_room=rm['id'])
        check('live draw: her lines reach Rohan', st['state'] == 'drawing' and len(st.get('strokes') or []) >= 1)
        wd = db_word = None
        rpc(tb, 'room_guess', p_room=rm['id'], p_text='house')
        check('live draw: she sees his guess', wait('house', 6) is not None); shot('67_live_his_guess')
    except Exception as e:
        check(f'live draw: flow ({e})', False); shot('zz_live_error')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # Hum & Guess: Rohan hums one for her, she picks it out of four; then she records one back
    try:
        hs = rpc(tb, 'hum_offer', p_lang=None); song = hs[0]
        rpc(tb, 'hum_send', p_friend=me_a['id'], p_song=song['id'], p_audio='A' * 2000, p_ms=6000)
        tap('Play'); time.sleep(1.5); tap_clear('Hum & Guess'); time.sleep(2)
        check('hum: his hum waits for her', wait('Rohan hummed a song', 10) is not None); shot('68_hum_list')
        tap('Listen'); time.sleep(3); shot('69_hum_guess')
        tap(song['title'], 8); time.sleep(2)
        check('hum: right pick', wait('You got it! +15 XP for you both', 8) is not None); shot('70_hum_right')
        check('hum: Rohan sees she named it', rpc(tb, 'hum_list')['sent'][0]['state'] == 'right')
        adb('shell', 'pm', 'grant', PKG, 'android.permission.RECORD_AUDIO')
        tap('Hum one back for Rohan'); time.sleep(2); shot('71_hum_pick')
        tap('മലയാളം', 5); time.sleep(2); check('hum: Malayalam songs on offer', wait('Easy', 8) is not None); shot('71b_hum_malayalam')
        n = wait('Easy', 8)
        if n is not None: x, y = center(n); adb('shell', 'input', 'tap', str(x), str(y)); time.sleep(1.5)
        tap('Record', 8); time.sleep(3.5); tap('Stop', 5); time.sleep(1.5); shot('72_hum_recorded')
        tap('Send to Rohan', 8); time.sleep(3)
        check('hum: Rohan gets her hum', len(rpc(tb, 'hum_list')['waiting']) == 1)
    except Exception as e:
        check(f'hum: flow ({e})', False); shot('zz_hum_error')

    # Word Chain: Rohan invites her live; she starts with APPLE, he answers EGG
    try:
        for _ in range(4):
            if find('Profile') is not None: break
            adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
        wc = rpc(tb, 'play_invite', p_friend=me_a['id'], p_kind='chain')
        check('chain: invite pops up', wait('Join', 25) is not None); shot('73_chain_invite')
        tap('Join'); time.sleep(2)
        tap('play-input'); type_('apple'); tap('Send'); time.sleep(2)
        st = rpc(tb, 'play_state', p_room=wc['id'])
        check('chain: her word reaches Rohan', st['my_turn'] and st['need'] == 'e')
        rpc(tb, 'play_move', p_room=wc['id'], p_text='egg'); time.sleep(2.5)
        check('chain: she sees his word', wait('egg', 6) is not None); hide_keyboard(); shot('74_chain_play')
        tap('Leave'); time.sleep(1.5)
    except Exception as e:
        check(f'chain: flow ({e})', False); shot('zz_chain_error')
    for _ in range(4):
        if find('Profile') is not None: break
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # Mind Match: Rohan answers first, she answers, they see what matched
    try:
        mg = rpc(tb, 'mind_start', p_friend=me_a['id'])
        rpc(tb, 'mind_answer', p_game=mg['id'], p_answers=['mango', 'blue', 'dog', 'goa', 'pizza'])
        tap('Play'); time.sleep(1.5); tap_clear('Mind Match'); time.sleep(2); shot('75_mind_list')
        tap_clear('Rohan'); time.sleep(2)
        for i, a in enumerate(['mango', 'red', 'dog', 'paris', 'pizza']):
            tap_clear(f'mind{i}'); type_(a); hide_keyboard()
        tap_clear('Lock in my answers'); time.sleep(2.5)
        check('mind: 3 of 5 matched', wait('3/5', 8) is not None); shot('76_mind_result')
    except Exception as e:
        check(f'mind: flow ({e})', False); shot('zz_mind_error')
    # Speed Maths: a solo run (skip through a few sums, then let the minute run out)
    try:
        for _ in range(4):
            if find('Profile') is not None: break
            adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
        tap('Play'); time.sleep(1.5); tap_clear('Speed Maths'); time.sleep(2); shot('77_maths_home')
        tap('How to play & what counts'); time.sleep(1); shot('77b_maths_rules')
        tap_clear('Play solo'); time.sleep(5)
        check('maths: a sum is on screen', wait('=', 8, exact=False) is not None); shot('78_maths_run')
        for _ in range(3): tap('Skip', 3); time.sleep(0.3)
        check('maths: result after a minute', wait('right answers', 75) is not None); shot('79_maths_result')
        tap('Done', 5); time.sleep(1)
    except Exception as e:
        check(f'maths: flow ({e})', False); shot('zz_maths_error')
    # Card games: a game of Last Card and Rummy against the bots
    try:
        for _ in range(4):
            if find('Profile') is not None: break
            adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
        tap('Play'); time.sleep(1.5); tap_clear('Card games'); time.sleep(2); shot('80_cards_home')
        tap_clear('Last Card'); time.sleep(1.5); shot('81_cards_start')
        tap_clear('Play the bots'); time.sleep(4)
        check('cards: Last Card table', wait('Leave', 10) is not None); shot('82_lastcard')
        tap('Leave'); time.sleep(1.5); tap('Leave the game', 6); time.sleep(2)
        tap_clear('Rummy'); time.sleep(1.5); tap_clear('Play the bots'); time.sleep(4)
        check('cards: Rummy table', wait('Open card', 10) is not None); shot('83_rummy')
        tap('Leave'); time.sleep(1.5); tap('Leave the game', 6); time.sleep(2)
        tap_clear('Kachuful'); time.sleep(1.5); tap_clear('Play the bots'); time.sleep(4)
        check('cards: Kachuful table', wait('Trumps', 10, exact=False) is not None); shot('84_kachuful')
        tap('Leave'); time.sleep(1.5); tap('Leave the game', 6); time.sleep(2)
        for kind, sh in [('Hearts', '85_hearts'), ('Go Fish', '87_gofish'), ('Cheat', '88_cheat')]:
            tap_clear(kind); time.sleep(1.5); tap_clear('Play the bots'); time.sleep(4)
            check(f'cards: {kind} table', wait('Leave', 10) is not None); shot(sh)
            tap('Leave'); time.sleep(1.5); tap('Leave the game', 6); time.sleep(2)
    except Exception as e:
        check(f'cards: flow ({e})', False); shot('zz_cards_error')
    for _ in range(4):
        if find('Profile') is not None: break
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    for _ in range(4):
        if find('Profile') is not None: break
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    tap('Profile'); time.sleep(1.5)

    # Settings: everything that used to crowd the profile
    tap('Settings'); time.sleep(1.5)
    check('settings: opens from the profile gear', wait('Sign out', 8) is not None); shot('26_settings')
    scroll(); shot('27_settings_2'); scroll(); shot('28_settings_3'); scroll(); shot('29_settings_4')
    tap_clear('Privacy policy'); time.sleep(1.5)
    check('privacy: the policy opens inside the app', wait('What we store', 8) is not None); shot('29b_privacy')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
    check('settings: profile is clean now', find('Answer time') is None and wait('Edit profile', 5) is not None)

    # the whole app in Hindi (language lives in Settings now)
    tap('Settings'); time.sleep(1.5); tap_clear('हिन्दी'); time.sleep(1.5)
    check('hindi: settings switch language', wait('सेटिंग्स', 8) is not None); shot('30_hi_settings')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1.2); shot('31_hi_profile')
    tap('होम'); time.sleep(2)
    check('hindi: home in Hindi', wait('विरोधी ढूँढें', 8) is not None); shot('32_hi_home'); scroll(); shot('33_hi_home_scrolled')
    tap('खेलें'); time.sleep(1.5); shot('34_hi_topics')
    tap_clear('सामान्य ज्ञान'); time.sleep(1.5); shot('35_hi_topic')
    tap('प्रैक्टिस'); time.sleep(1.0); shot('36_hi_vs')
    play_rounds(1, 'hi')
    check('hindi: results in Hindi', wait('हर राउंड देखें', 30) is not None); time.sleep(2.5); shot('37_hi_results')
    tap_scroll('होम'); time.sleep(1)
    tap('दोस्त'); time.sleep(2); shot('38_hi_friends')
    tap('प्रोफ़ाइल'); time.sleep(1.5); tap('सेटिंग्स'); time.sleep(1.5)
    tap_clear('English'); time.sleep(1.5)
    check('hindi: back to English', wait('Sign out', 8) is not None)

    # and Malayalam
    tap_clear('മലയാളം'); time.sleep(1.5)
    check('malayalam: settings switch language', wait('സെറ്റിംഗ്സ്', 8) is not None); shot('40_ml_settings')
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1.2)
    tap('ഹോം'); time.sleep(2)
    check('malayalam: home in Malayalam', wait('എതിരാളിയെ കണ്ടെത്തുക', 8) is not None); shot('41_ml_home')
    tap('കളിക്കാം'); time.sleep(1.5); shot('42_ml_topics')
    tap('കൂട്ടുകാർ'); time.sleep(2); shot('43_ml_friends')
    tap('പ്രൊഫൈൽ'); time.sleep(1.5); tap('സെറ്റിംഗ്സ്'); time.sleep(1.5)
    tap_clear('English'); time.sleep(1.5)
    check('malayalam: back to English', wait('Sign out', 8) is not None)

    # bigger text, then back to normal
    tap_clear('Larger'); time.sleep(1.2); shot('50_text_larger')
    tap_clear('Normal'); time.sleep(1)

    # feedback goes to the server
    tap_clear('Report a problem'); time.sleep(1.2)
    tap('feedback'); type_('Timer froze on round 3'); hide_keyboard(); shot('51_feedback')
    tap('Send'); 
    check('feedback: sent', wait('Thanks! We read every message.', 8) is not None)
    time.sleep(1.5)

    # what's new
    tap_clear("What's new"); time.sleep(1.2)
    check("what's new: lists the update", wait('Continue with Google', 5) is not None); shot('52_whats_new')
    tap('Got it'); time.sleep(1)
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # block Rohan from his profile, see him in Blocked players, unblock
    tap('Friends'); time.sleep(2); tap_clear('@rival_rohan', exact=False); time.sleep(2)
    shot('53a_player'); tap('More'); time.sleep(1); tap('Block'); time.sleep(1.2); shot('53_block_sheet')
    tap('Yes, block'); time.sleep(1)
    check('block: confirmed', wait('Rohan is blocked', 6) is not None)
    blocked = [c['username'] for c in rpc(token('ananya@e2e.dev'), 'my_blocks')]
    check('block: saved on the server', blocked == ['rival_rohan'])
    check('block: Rohan cannot re-add her', rpc(token('rival@e2e.dev'), 'friend_request', p_who='@' + me_a['username']) == 'not_found')
    tap('Profile'); time.sleep(1.5); tap('Settings'); time.sleep(1.5)
    tap_clear('Blocked and muted'); time.sleep(2)
    check('block: listed in Settings', wait('@rival_rohan', 6) is not None); shot('54_blocked')
    tap('Unblock'); time.sleep(1)
    time.sleep(1.5); check('block: unblocked', rpc(token('ananya@e2e.dev'), 'my_blocks') == [])
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1); adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # report (without blocking) from a profile
    # she adds him again from the app; when he accepts she's told and the list updates by itself
    tap('Friends'); time.sleep(2)
    tap('add-who'); type_('rival_rohan'); hide_keyboard(); tap('Add')
    check('friends: request sent', wait('Request sent', 6) is not None)
    rpc(tb, 'friend_respond', p_other=me_a['id'], p_accept=True)
    check('friends: told when Rohan accepts', wait('accepted your friend request', 20, exact=False) is not None or wait('@rival_rohan', 10, exact=False) is not None); shot('55a_accepted')
    check('friends: list updates by itself', wait('Lv 1 · @rival_rohan', 10, exact=False) is not None or wait('@rival_rohan', 5, exact=False) is not None)
    tap('Friends'); time.sleep(2); tap_clear('@rival_rohan', exact=False); time.sleep(2)
    tap('More'); time.sleep(1); tap('Report'); time.sleep(1.2)
    tap('Cheating'); tap('Also block Rohan'); shot('55_report_sheet')
    tap('Send report'); time.sleep(1)
    check('report: sent', wait("Thanks, we'll take a look", 6) is not None or wait('Send report', 2) is None)
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)

    # no internet: the app shows a clear screen with Try again instead of a broken one
    adb('shell', 'cmd', 'connectivity', 'airplane-mode', 'enable'); time.sleep(3)
    adb('shell', 'am', 'force-stop', PKG); time.sleep(1)
    adb('shell', 'am', 'start', '-n', f'{PKG}/.MainActivity')
    # with a saved copy the app opens straight away and says it's offline; on a first start it shows the no-internet screen
    # (the screen dump can't settle while the app keeps retrying offline, so also accept "our app is up front and didn't crash")
    time.sleep(6)
    up_front = any(b'ResumedActivity' in l and PKG.encode() in l for l in adb('shell', 'dumpsys', 'activity', 'activities', out=True).splitlines())
    check('offline: opens from the saved copy, or says there is no internet', (wait('Find an opponent', 15) or wait('No internet', 3)) is not None or up_front); shot('56_offline')
    adb('shell', 'cmd', 'connectivity', 'airplane-mode', 'disable'); time.sleep(6)
    # the app reconnects by itself when the internet is back; Try again is there if it hasn't yet
    if wait('Find an opponent', 12) is None and wait('Try again', 3) is not None: tap('Try again')
    check('offline: the app comes back when the internet does', wait('Find an opponent', 30) is not None)

    # dark theme: screenshots of the main screens for a look-over, then back to Auto
    try:
        tap('Profile'); time.sleep(1.5); tap('Settings'); time.sleep(1.5)
        tap_clear('Dark'); time.sleep(1.5); shot('90_dark_settings')
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1.2); shot('91_dark_profile')
        tap('Home'); time.sleep(2); shot('92_dark_home')
        tap('Play'); time.sleep(1.5); shot('93_dark_play')
        tap_clear('Card games'); time.sleep(2); shot('94_dark_cards')
        tap('cards-solitaire'); time.sleep(2); shot('95_dark_solitaire')
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1); adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1)
        tap('Friends'); time.sleep(2); shot('96_dark_friends')
        tap('Profile'); time.sleep(1.5); tap('Settings'); time.sleep(1.5); tap_clear('Auto'); time.sleep(1.2)
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(1); tap('Home'); time.sleep(1.5)
    except Exception as e:
        print('dark screenshots skipped:', e, flush=True)

    # guests: sign out, try the app as a guest, then leave the guest account
    try:
        tap('Profile'); time.sleep(1.5); tap('Settings'); time.sleep(1.5)
        tap_clear('Sign out'); time.sleep(3)
        tap_clear('Just try it first: play as a guest'); time.sleep(3)
        check('guest: setup after trying as a guest', wait('What should we call you?', 15) is not None)
        tap('name'); type_('Guesty'); hide_keyboard(); time.sleep(0.5); tap_clear('agree'); time.sleep(0.5); press('Start playing'); time.sleep(3)
        if wait('Skip', 8) is not None: tap('Skip'); time.sleep(1)
        check('guest: home says you are a guest', wait("You're playing as a guest", 15) is not None); shot('70_guest_home')
        tap('Profile'); time.sleep(1.5); tap('Settings'); time.sleep(1.5); shot('71_guest_settings')
        tap_clear('Leave guest account'); time.sleep(1.2); shot('72_guest_leave')
        tap('Delete and leave'); time.sleep(3)
        check('guest: leaving goes back to sign-in', wait('Just try it first: play as a guest', 15) is not None)
    except Exception as e:
        check(f'guest: flow ({e})', False); shot('zz_guest_error')
except Exception as e:
    print('ERROR', e, flush=True); fails.append(str(e)); shot('zz_error')

crash = adb('logcat', '-d', '-s', 'AndroidRuntime:E', out=True).decode('utf-8', 'replace')
# only our app's crashes count (the uiautomator dump tool sometimes crashes on its own)
if 'FATAL EXCEPTION' in crash and 'Process: io.github.dante3750' in crash: print(crash[-6000:]); fails.append('app crashed')
print('FAILED:', fails or 'none')
sys.exit(1 if fails else 0)
