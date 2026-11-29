# Console Gaming

PS5 rental business: customer booking website + admin Android app, both on one Firebase project (`console-gaming-bf98a`).

```
web/   → customer website (GitHub Pages)      https://javarammali-crypto.github.io/console-gaming/
app/   → CG Admin Android app (APK via GitHub releases, auto-update)
firestore.rules → database security rules (paste into Firebase console → Firestore → Rules)
```

## How updates go live (no laptop needed)
- **Website:** every push to `main` publishes `web/` to the `gh-pages` branch within ~1 minute.
- **Admin app:** push to the `release` branch (`git push origin main:release`) or Actions → *Build & deploy* → Run workflow.
  The APK is published as a GitHub release; the installed app shows an "Update available" screen.
- Build logs are copied to the `ci-logs` branch.

## Secrets (Settings → Secrets and variables → Actions)
| Secret | What |
|---|---|
| `KEYSTORE_BASE64` | release signing key (base64). Never lose the `.jks` – updates must be signed with it. |
| `KEYSTORE_PASSWORD` | its password |

## Admins
Add a document to Firestore collection `admins` whose ID is your Firebase user ID (the app shows it on first sign-in).
