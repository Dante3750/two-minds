# Two Minds on Google Play: everything to paste in

Files in this folder:
- `icon-512.png`: app icon (512 × 512)
- `feature-graphic-1024x500.png`: feature graphic
- `screenshots/`: phone screenshots (1080 × 2160), taken by the automatic phone test

The app bundle to upload is **`two-minds-play.aab`** on the
[android-native release](https://github.com/Dante3750/two-minds/releases/tag/android-native).

## Store listing

**App name** (30 max)
```
Two Minds: Quiz Battles
```

**Short description** (80 max)
```
Quiz battles with friends and your partner. 7,500+ questions, fresh every week.
```

**Full description**
```
Two Minds is a fast, friendly quiz game for you and the people you love.

⚡ BATTLE IN 7 ROUNDS
Pick a topic and play a quick 7-round match. Answer faster to score more, and the last round counts double. Play live against a friend, send a challenge they can play later, or practise against a bot.

❤️ MADE FOR COUPLES
Pair up with your partner and get 3 new questions about each other every day. Answer for yourself, guess their answer, and see how well you really know each other. Keep your shared streak alive and send love notes after a match.

🧠 7,500+ QUESTIONS, NEVER THE SAME
Bollywood, cricket, India, mythology, science, history, space, music, movies, geography, flags, emoji puzzles and more. Two Minds remembers what you've seen, so you don't get repeats, and new questions arrive every week.

📰 CURRENT AFFAIRS
A topic that refreshes every week with questions from that week's news, from India and around the world.

🏆 LEVELS, BADGES AND LEADERBOARDS
Level up in every topic, unlock badges and avatar frames, climb the weekly board and the monthly season.

🔔 NEVER MISS A TURN
Get a notification when someone challenges you, when your partner answers today's questions, or when a love note arrives.

No ads. No tracking. Free.
```

**Category**: Game → Trivia · **Tags**: Trivia, Quiz, Couples, Word & trivia
**Contact email**: your email · **Website**: https://dante3750.github.io/two-minds/
**Privacy policy**: https://dante3750.github.io/two-minds/privacy/

## App content answers

- **Ads**: No, the app contains no ads.
- **App access**: Login needed. Give reviewers a test account (make one in the app, for example `review@…` with a password) and paste its email and password here.
- **Target audience**: 13 and over (not designed for children).
- **Content rating questionnaire**: category *Game*, trivia. No violence, sex, drugs, gambling. Users can interact (friends, notes): answer *Yes* to "users can interact/exchange content". Expected rating: Everyone / PEGI 3 with "Users interact".
- **News app**: No.
- **Government app / financial features / health**: No.

## Data safety form

- **Does your app collect or share user data?** Yes, collects. Shares: **No**.
- **Is all data encrypted in transit?** Yes.
- **Can users request deletion?** Yes, in the app (Profile → Delete my account) and at
  https://dante3750.github.io/two-minds/delete-account/

Data collected (all *required*, *not shared*, purpose **App functionality** and **Account management**):

| Category | Type | Why |
|---|---|---|
| Personal info | Email address | Sign-in |
| Personal info | Name (display name, username) | Shown to friends and opponents |
| Personal info | User IDs | Account |
| App activity | App interactions (matches, answers, scores) | The game itself |
| App activity | Other user-generated content (love notes, suggested questions) | Couple notes, question suggestions |
| Messages | Other in-app messages (love notes) | Sent only to your partner |

Not collected: location, contacts, photos/videos, audio, files, calendar, health, financial info, device IDs, web history.

## Steps

1. **Create a developer account** at play.google.com/console ($25 one-time, personal account, ID check).
2. **Create app** → name "Two Minds: Quiz Battles", Game, Free.
3. **Testing → Closed testing → Create track.** Upload `two-minds-play.aab`. Add 15+ testers' Gmail addresses (a Google Group is easiest), save, send them the opt-in link. Let Google manage the app signing key (default).
4. Fill **Store listing**, **App content** and **Data safety** with the answers above.
5. Keep at least 12 testers opted in for **14 days in a row**, then **Apply for production** (Dashboard) and answer the questions about your test.
6. After approval, **Production → Create release** with the same bundle.

Updates: every build on GitHub makes a new `two-minds-play.aab` with a higher version number; upload it as a new release.
