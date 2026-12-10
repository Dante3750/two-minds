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
