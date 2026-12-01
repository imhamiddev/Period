# Security

## What protects the data
- **Row Level Security** on every table; users only read their own rows, her partner reads what she shares while sharing is on (`supabase/schema.sql`, `migrations_00x`).
- **`migrations_010_hardening.sql`**: connections (`pairs`) can only go pending -> active, messages are immutable for the receiver (only `read_at`), the role lock can't be undone, pairing codes for new accounts come from a CSPRNG with a daily guess cap, size/date/volume limits on user rows, a message flood limit, and coins are paid only for real actions.
- **On the phone**: tokens, the offline copy and the unsent queue are AES-256-GCM encrypted with an Android Keystore key; backups are off; app lock with screenshots/Recents blocked.
- **Network**: HTTPS only, system CAs only, no https->http redirects.
- **Updates**: only GitHub release hosts over https, SHA-256 checked, and the APK must be signed by the same key as the installed app.

## Known limits (be honest with users)
- Data is **not end-to-end encrypted**: whoever has the Supabase service key / dashboard can read it. Treat the dashboard login and service key like a master key (2FA on, never in the app or repo).
- Old accounts keep their old (shorter, md5-based) pairing code.
- Supabase Auth settings are not part of this repo, see the checklist below.

## Supabase dashboard checklist (manual)
1. Authentication -> Providers -> Email: turn **Confirm email ON** (needs an SMTP provider) or use e-mail OTP; otherwise anyone can register with someone else's address.
2. Authentication -> Policies: minimum password length **8+**, enable **leaked password protection**.
3. Authentication -> Rate limits and **CAPTCHA** (Turnstile/hCaptcha) for sign-up and sign-in.
4. Authentication -> URL configuration: remove unused redirect URLs.
5. Settings -> API: never ship the `service_role` key; rotate it if it was ever pasted anywhere.
6. Database -> Backups (point-in-time recovery on a paid plan), Network restrictions if possible, 2FA on your Supabase and GitHub accounts.
7. GitHub: branch protection on `main` (PR + passing CI), secret scanning + push protection, Dependabot, 2FA. Keep a **backup of the signing keystore** offline: if it is lost, nobody can update the app.

## Reporting
Open a private security advisory on the GitHub repository.
