# Two Minds security notes

**What protects the game**
- All game rules run on the server (Supabase functions): scores, timing (2 s slack), which questions you get, XP, leaderboards. A modified app can't give itself points.
- Clients can't read or write tables directly. Every table has row-level security; inserts/updates/deletes are revoked; the signed-out (anon) role can't call any game function. Correct answers are never sent before you answer.
- Admin rights (`is_admin`) and partner picks can only be changed by server functions.
- Emails are never shown to other players (they live only in the sign-in system).
- Passwords are stored only as hashes by Supabase Auth. New accounts need 8+ characters. "Forgot password?" emails a reset link.
- The app has no secrets in it: the project URL and publishable key are meant to be public; everything they allow is limited by the rules above.
- Release builds block plain-HTTP traffic and are minified (R8). Backups are off, so sign-in tokens aren't copied off the phone.
- Account deletion: in the app (Profile) and at https://dante3750.github.io/two-minds/delete-account/

**Signing keys**
- `android/app/sideload.keystore` signs the APKs we share directly. Its password is in the repo, so treat sideloaded APKs as "from this repo only".
- On Google Play, choose **"Let Google manage and protect your app signing key"**. Play then re-signs the app with a key only Google holds, so nobody can push a fake update to Play users, even with the upload key.

**Worth turning on in Supabase (Authentication settings)**
- Minimum password length 8 (Auth → Providers → Email).
- Bot protection with Cloudflare Turnstile/hCaptcha if strangers start making spam accounts.
