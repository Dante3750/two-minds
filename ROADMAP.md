# Two Minds – next update (1.1) package

Ships together in one Play update after Google approves 1.0.

## Already built (on the `hindi` branch)
- 6-digit email codes (links still work for old versions)
- Hindi and Malayalam app text, with a 3-way language switch
- Continue with Google
- Quick Match plays a recorded game when nobody is online

## Picked for the package (not built yet)
1. Hindi and Malayalam questions, plus a "questions in my language" switch
2. Instant notifications through Firebase Cloud Messaging (today the phone checks about every 15 minutes)
3. Share a result as an image card on WhatsApp, with a link that opens the challenge
4. Daily Duel streak: make it more visible (the Daily Duel and the "Week of fire" badge already exist)
5. Couple corner: more question packs (the daily "3 questions about each other" already exists)

## More ideas (choose which to add)
- Head-to-head record with each friend
- One lifeline per match: 50-50 or +5 seconds
- A one-line fact after each answer
- Leagues: weekly bronze/silver/gold groups with promotion
- Home-screen widget: today's Daily Duel and "your partner answered"
- Offline practice
- Couple corner: anniversary countdown and "on this day" memories
- Monthly "Wrapped" summary card
- Play in-app update prompt and an in-app review prompt after a win
- Free crash reports (Firebase Crashlytics)
- Larger-text setting

## Settings screen (gear on Profile) – BUILT
- Profile keeps only: you, stats, badges, history
- Settings: Account · Language · Look (theme, text size, reduce motion) · Game (answer time, practice bot) · Sound & vibration · Notifications by type + quiet hours · Help & feedback (report a bug, rate the app) · About (version, what's new, credits, privacy, terms) · Sign out / delete account
- Sign-in screen keeps a small language button

## Engineering must-haves – items 1–7 BUILT (staged rollouts and free-limit watching still to do)
- Minimum-version check: tell old apps to update when the backend changes
- Feature switches stored in Supabase (turn a feature off without an update)
- Crash reports, privacy-friendly usage counts
- Weekly database backup through GitHub Actions (needs SUPABASE_DB_URL and BACKUP_PASSPHRASE secrets, and runs from the default branch)
- Block and report a player (Play policy for apps where users write content)
- Clear offline/error screens with retry
- "What's new" sheet after an update
- Staged rollouts on Play (10% → 100%)
- Watch free-tier limits (database size, emails per hour)

---
# Version 2.1 – sent to Google Play for review on 11 Dec 2026 (version code 59)
Don't upload anything to Play until Google approves it (a new upload restarts the review).

# Version 2.2 – picked (build on the `hindi` branch while 2.1 is in review)
1. Instant notifications through Firebase Cloud Messaging (challenges, friend requests, accepts, notes)
2. WhatsApp share card: an image of the result with a "beat me" link
3. Play Store page in Hindi and Malayalam (title, description, screenshots)
4. Questions in every language, one shared pool:
   - each question stored once with Hindi and Malayalam text; both players get the same question in their own language
   - "this language only" questions (wordplay, regional film songs) go only to players of that language
   - start with ~200 questions in GK, India and cricket
5. Rematch button on results, with a "Rohan wants a rematch!" notification
6. Weekly friend league: the week's winner among friends gets a crown on their avatar
7. Streak freeze: miss one day without losing the streak (earned by 7 days in a row)
8. Invite reward: you and the friend who joins from your link both get a special frame
9. Play as guest: one quick match before signing up
10. Lifeline: one 50-50 per match
11. A one-line fact after each answer
12. Emoji reactions in live matches
13. Couple corner: anniversary countdown and monthly "Us Wrapped"
14. Dares: the loser buys coffee, with a "you owe them" list
15. Automatic name filter for rude usernames (English, Hindi, Malayalam)
16. Before every Play upload: check the admin inbox for new crashes
17. Debug symbols uploaded with each Play bundle (the warning on 2.1)

## Build order for 2.2 (agreed)
1. Instant notifications  2. Rematch button  3. Name filter  4. WhatsApp share card
5. Questions in every language  6. Lifeline + one-line facts  7. the rest

## Draw & Guess (proposed, 2.2 or 2.3)
- Turn-based first, like "Draw Something": pick 1 of 3 secret words (easy/medium/hard), draw it, send it.
  Your friend watches the drawing replay stroke by stroke and guesses by tapping letters. Both score; keep a streak going.
- Works without both being online, so it suits couples and friends in different time zones and uses the notifications we already have.
- Word lists in English, Hindi and Malayalam (everyday things, Bollywood, cricket, food, Kerala).
- Friends and partner only (no strangers), with Report on every drawing.
- Later: live mode where the guess happens while you draw (needs real-time messaging).

## 2.3 cleanup list (agreed 12 Dec; list first, build later)
Your items
1. Leave guest account (built and pushed; phone test still to check)
2. Stop draw requests: Decline on live-draw invites (+ "Not now" declines); no invites from blocked people (database part written)
3. Remove pending drawings (gone for both), with Undo bar or "are you sure?" (database part written)
Same kind of gap
4. Decline a challenge in your inbox
5. Live quiz invite "Not now" tells the inviter
6. Received friend request: decline + block
7. Love notes: delete a note / turn off notes
8. Mute a person (stop invites) without blocking
9. Hide a match from history
10. Per-person notification mute
Confusing
11. Two tier systems on Home (League vs Season): merge or explain
12. Recap plurals ("1 matches", "1 days") in en/hi/ml
13. Near-empty league: explain it fills up
14. Guests: hint where friends are needed (Draw, Couple, Live)
15. Old draw games with no turn for 14+ days disappear
Polish
16. Live draw: visible Leave button; the other side is told
17. First-match tip for the 50:50
18. Offline: friendly message on draw/live screens instead of raw errors
19. Check the share-card picture on a real phone
Gameplay
20. Live games: both agree on 10 or 15 seconds
21. Head-to-head record between two players ("You lead Rohan 5–3")
22. Daily Duel: your rank among everyone today
23. Wrong-question reports: tell the reporter when it's fixed
24. Small topics: "You've seen all of this topic" + a suggestion
Social
25. Friend activity feed (level ups, beaten scores)
(26 dropped: find friends from contacts)
27. Your record against a friend on their profile
28. "Invite all online friends"
Couple
29. Anniversary date: reminder + special questions on the day
30. Couple streak at risk: evening nudge
Draw & Guess
31. Live draw hints: a letter at 40s and 60s
32. More words + themed packs (Bollywood, Kerala, food)
33. Save/share a drawing as a picture
Settings and account
34. Change username
35. Download my data
36. Theme follows the phone by default
Quality
37. Crash/ANR check before every Play upload
38. Debug symbols upload
39. Slow network: retry quietly
40. Accessibility labels + big-text checks
Growth
41. New Play Store screenshots (clean look, en/hi/ml)
42. Rate-the-app prompt after a win, max once a month
43. Invite links that open the app on the friend's profile
New games
44. Hum & Guess: hum a song for 10s (your own voice, no copyright issue), your friend guesses it

## Later: test pipeline and build reports (noted 13 Dec, not started)
- Unit tests for the app logic (Kotlin/JUnit: scoring, levels, word-chain letters, i18n templates) that run on every push.
- Bring over the approach from the other repo that writes and runs test cases, so new features come with tests.
- One pipeline: unit tests → database tests → phone (emulator) test → only then publish the APK.
- A test report for every build (what passed and failed, with screenshots), so if something breaks it's clear what and where.

## 2.5 list (picked 13 Dec; 5 group play, 7 offline practice, 8 widget dropped)
1. First-run tour: pick topics, add a friend or play a bot, try one game
2. One daily goal ("play any 2 games") and one streak flame on Home
3. Weekly Wrapped card every Sunday, shareable
4. Supabase Realtime instead of 1-second polling for live draw, Word Chain, Story
6. Smarter questions: track hard ones, harder ones in higher leagues, auto-retire broken ones, "Why?" after answers
9. Better notifications: grouped, "remind me in 1 hour", nudge only when a friend is online
10. Accessibility and performance pass (2 GB phone, large text, TalkBack)
11. Polish: haptics on answers, sound toggle, swipe between profile tabs, confetti, dark-mode check
12. Safety: profanity filter on Story/Word Chain text, report button on stories
Added to the 2.5 list (top 5 of the next ideas):
13. Rematch / "Play again" at the end of every game, plus "Play with someone else"
14. Friend suggestions: people your friends play with, people you played recently
17. Seasonal events (Diwali, Onam, Christmas, IPL, Valentine's): themed questions, draw words, frame, limited badge
22. Shake to send feedback with a screenshot, to the admin inbox
24. Guests: after 3 games, a gentle nudge to save progress with Google or email

## Next (discussed 13 Dec, after 2.4 went live)
- Friends page for 100+ friends: simple rows (avatar, name, league, online dot), long-press/⋯ for actions, search, sections (Online now · Recently played · A–Z), requests folded into one row, lazy list, small "Add friend" button once you have friends.
- Streak freeze for the one daily streak: earn 1 per 7 days (max 2), used automatically, ❄️ on the Home chip, streak screen with 30-day calendar; maybe buy one with XP.
- Tidy-ups: Play tab games as a 2-column grid, profile calendar collapsed to 4 weeks, Home inbox capped at 3.
- Avatar frames unlocked by progress: every league you reach, season tiers, Epic/Legendary badges, events. Frame picker shows locked frames greyed with "how to unlock".
- Admin web portal (GitHub Pages + Supabase, admin-only): questions (add/edit/hide/import), reports and suggestions queue, events/fests (dates, question pack, badge, frame, goal), draw words, hum songs, Mind Match prompts, users (search, rename, ban), feedback with screenshots, crash reports, feature switches, announcements/push to everyone, stats.
