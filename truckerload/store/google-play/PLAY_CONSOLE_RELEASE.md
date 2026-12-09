# Google Play release runbook — TruckoRig (`com.truckorig`)

Ship checklist for version **1.6.1** (`versionCode` **19**, `targetSdk` **36**).

## 0) Prerequisites (you must do once)

1. **Upload keystore** — create or reuse (never lose this file):

   ```bash
   cd truckerload
   # follow keystore.properties.example
   cp keystore.properties.example keystore.properties
   # edit passwords; place .keystore under signing/
   ```

2. **Google Cloud / Play**
   - Android OAuth client: package **`com.truckorig`** + upload-key SHA-1  
   - After first Play upload: add **App signing certificate** SHA-1 as a second Android client  
   - Restrict Maps API key (if used) to `com.truckorig` + signing certs

3. **Privacy policy URL** — host `store/google-play/PRIVACY_POLICY.md` (or equivalent HTML) on HTTPS and paste the URL into Play Console. That file is the canonical text for the rentry page and the Play form; `docs/release/PRIVACY_POLICY.md` is the bilingual Android + iOS version for the App Store and static hosting.

## 1) Build the release bundle

```bash
cd truckerload
# Production-oriented local.properties (gitignored):
#   LOCAL_ONLY_MODE=false
#   MAPS_API_KEY=...          # needed for the in-app map; see docs/MAPS_API_KEY.md
# Never put TELEGRAM_BOT_TOKEN in release (forced empty).
# CI passes the GitHub Actions secret MAPS_API_KEY into the release build environment.

sh ./gradlew :app:bundleRelease
# Output: app/build/outputs/bundle/release/app-release.aab
```

Optional APK smoke: `sh ./gradlew :app:assembleRelease`

Confirm:

- [ ] `verifyReleaseSecretsEmpty` passed (bot token empty)  
- [ ] AAB is **signed** (keystore.properties present)  
- [ ] `versionName=1.6.1`, `versionCode=19`

## 2) Play Console — create / update listing

**Package name:** `com.truckorig`

| Field | Source file |
| --- | --- |
| App name | English: **TruckoRig: Driver Logbook** (25 characters; Play max 30) in `listing/en-US/title.txt`. Russian: `listing/ru-RU/title.txt` |
| Support email | `truckorig@gmail.com` (Play Console contact email) |
| Short description | `…/short-description.txt` |
| Full description | `…/full-description.txt` |
| High-res icon | `store/google-play/high-res-icon.png` |
| Feature graphic | `feature-graphic-en.png` / `feature-graphic-ru.png` |
| Phone screenshots | `phone-en/` (7) · `phone-ru/` (8) · same English frames in `docs/play-store-screenshots-en/` |
| Tablet | `tablet-10-en/` · `tablet-10-ru/` |
| What’s new | `RELEASE_NOTES_1.6.1.md` (user-facing section) |

## 3) App content / policy forms

- [ ] Privacy policy URL  
- [ ] Data safety — follow `DATA_SAFETY.md`  
- [ ] Photos / videos policy (camera)  
- [ ] Location declaration  
- [ ] Target audience / content ratings questionnaire  
- [ ] News apps / COVID / financial features — answer honestly (journal ≠ banking)

## 4) Release track

1. Upload `app-release.aab` to **Internal testing** first  
2. Smoke on a clean device (`docs/SMOKE_TEST_SCRIPT.md`)  
3. Promote to **Closed** → **Open** → **Production** when green  
4. Countries / pricing: the **app download stays free**. Paid access is the in-app subscription below, not a paid app price.

## 4b) Subscription — 14-day trial, then $4.99/month or $49.99/year

The app cannot set this price. Play Console is the only place the charge exists. Create it **before** you expect the Subscribe button to open a payment sheet. Billing also needs the app uploaded to at least internal testing, with the same package `com.truckorig`.

Play Console → **Monetize** → **Products** → **Subscriptions** → **Create subscription**

| Field | Value |
| --- | --- |
| Product ID | `premium_monthly_subscription` (cannot be changed later) |
| Name | TruckoRig Premium |
| Description | 14-day free trial, then Premium: Telegram, analytics, weekly goal, map, taxes, scanner, camera, export. Deadhead stays free. |

**Base plan** `monthly` (Add base plan):

| Field | Value |
| --- | --- |
| Base plan ID | `monthly` |
| Type | Auto-renewing |
| Billing period | Monthly (1 month) |
| Price | **USD 4.99**. Use Play’s price conversion for other countries, or set them yourself. |
| Activation | Activate the base plan |

**Base plan** `yearly` (Add base plan on the same product):

| Field | Value |
| --- | --- |
| Base plan ID | `yearly` |
| Type | Auto-renewing |
| Billing period | Yearly (1 year) |
| Price | **USD 49.99**. Use Play’s price conversion for other countries, or set them yourself. |
| Activation | Activate the base plan |

**Offer** on each base plan (Add offer):

| Field | Value |
| --- | --- |
| Phase | Free trial, duration **14 days** (`P14D`) on both `monthly` and `yearly` |
| Eligibility | New subscribers (people who have not already used this offer) |
| Regions | Same countries as the base plan |
| Activation | Activate the offer, then activate the subscription |

Do not create a one-month free offer or a $2.99 price. The app shows only the localized price Play returns. It prefers a free-trial pricing phase (14 days on both plans). After the trial, `monthly` renews every month and `yearly` renews every year until the user cancels in Google Play → Payments and subscriptions at least 24 hours before the period ends. The manifest already has `com.android.vending.BILLING`.

**Try a purchase:** Play Console → **Settings** → **License testing** → add your Gmail. Install the app **from Play** (internal testing is enough), not as a sideloaded APK. License testers are not charged; test renewals are accelerated (a month can renew in minutes).

**Manage / cancel:** Settings → Premium → “Manage subscription in Google Play”, or Play → Payments and subscriptions.

Republish the privacy policy by hand at https://rentry.co/truckorig-privacy-policy so the live page matches `store/google-play/PRIVACY_POLICY.md` (23 November 2026), including `truckorig@gmail.com`. The repo cannot update rentry. Do not submit the Data safety form until that page matches. Fill the form from `store/google-play/DATA_SAFETY.md`.

## 5) Post-upload

- [ ] Register Play App Signing SHA-1 in Google Cloud OAuth  
- [ ] Watch Play vitals / ANRs 24–48h (`docs/POST_RELEASE_MONITORING.md`). This app does not send Firebase Crashlytics.  
- [ ] Keep this upload keystore backed up offline

## Blockers this repo cannot finish for you

| Item | Why |
| --- | --- |
| Signing keystore + passwords | Secret; not in git |
| Public privacy-policy HTTPS URL | https://rentry.co/truckorig-privacy-policy |
| Play Console account / listing creation | Manual |
| Production Maps / Supabase / backend URLs | Your infra |

## Related docs

- `docs/GOOGLE_SIGNIN_SETUP.md`  
- `docs/RELEASE_CHECKLIST.md`  
- `store/google-play/README.md` (image specs)  
- `docs/RELEASE_PACKET_INDEX.md`
