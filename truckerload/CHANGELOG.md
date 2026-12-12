# Changelog

## [Unreleased] — KMP foundation

- Convert `:shared:contract` to Kotlin Multiplatform (JVM always; iOS targets on macOS).
- Add `:shared:domain` with portable weekly-goal math and `PlatformTime`.
- Accept `platform=ios` push tokens in the API/schema; FCM still notifies Android only.
- Sign in with Apple is reserved (`AuthProvider.APPLE`) and not implemented.
- Roadmap: `docs/KMP_IOS_ROADMAP.md`.
- Maintenance (ТО): receipt recognition removed. A visit is entered by hand (any number of items, each with its own price, total shown) and can be edited. Each visit holds any number of photos from the camera or gallery; they are only stored (app-private, in backups), never read. Room schema 46 adds `maintenance_photos`.

## [1.6.6] — unreleased (`versionCode` 27; Play Alpha already has 26)

- Taxes screen: tax estimate, quarterly plan and payments, per diem sheet.
- Rate map: $/mile by state, outbound and inbound, Week/Month/Quarter/YTD/All.
- Camera and document scan: Repair and Expense categories, unified scan review, offline OCR, duplicate warning on review.
- Load reminders start from the pickup date; document imports keep it; the rate confirmation file stays on the load.
- Duplicate check for diesel receipts imported from Telegram or Share.
- Diesel receipt photos saved with the fill-up.
- Backups include scans, diesel receipt photos and scan links.
- Redesigned Maintenance, Paycheck and Expenses/Reports screens; many parser and import fixes.

## [1.6.5] — unreleased (`versionCode` 26; Play Alpha already has 25)

- Weekly goal: whole dollars, pace verdict, one-tap empty state, and loads · miles · $/mi.
- Gross / after-diesel toggle with a weekly breakeven mark.
- Work days and a 34-hour reset, a load-need helper, day loads, week history, and a streak.
- Tablet two-column goal, Thursday/Saturday nudges, and a widget pace line.
- The goal itself stays free. Pace, the day plan, and after-diesel are a blurred Premium teaser.
- Share or open an Excel workbook, a CSV, or a PDF. A confident load still saves. Anything else asks which journal it belongs to, in the same order as iOS.

## [1.6.4] — unreleased (`versionCode` 24)

- Tablet: Add/Edit load, paycheck, diesel and Load detail keep a centered phone-width column; Settings and Profile cards are narrowed with the background still full-bleed.
- Tablet (wide screens): the Diesel journal shows fill-ups and the add/edit form side by side.

## [1.6.3] — unreleased (`versionCode` 23)

- Fix: the Maintenance (ТО) and Scanner screens crashed on open in the 1.6.2 release build. R8 had removed the ML Kit component registrar constructors; they are kept now, and OCR falls back to Tesseract if ML Kit is unavailable.
- Debug builds install as `com.truckorig.debug` ("TruckoRig Debug"), so an Android Studio run no longer replaces the Play app and its data.

## [1.6.2] — unreleased (`versionCode` 22)

- Home-screen widget: larger semibold RPM pill (mint on dark green, thin green outline) on every split-header size that shows it.
- Remove Google Drive sync and Google Sign-In. The app has no accounts and sends the journal nowhere; backup is a file the user saves (Settings → Backup).
- One-time cleanup on first start: cancel the Drive worker, wipe the Drive link, sign-in cache, old Google ID token, and unused email/password verifiers. The journal and media are not touched.
- Play Data safety, privacy policy, deletion page, and store listing updated to match.

## [1.6.1] — 2026-11-25 (`versionCode` 19)

- PDF statements and reports: replace iText with PdfBox-Android (Apache 2.0). PDF text stays English-only.
- Accessibility: TalkBack names for quick actions and the tablet drawer, larger profile target, text wraps at large font sizes, reduced-motion respects the system setting.
- Battery: in-app Telegram polling stops after 10 minutes in the background and WorkManager takes over; the maintenance alarm no longer blocks the main thread.
- Startup: widget, share shortcut, and day-7 poll wait until after the first frame.
- Database: maintenance miles are summed in SQL.
- Import: plain-text file import and Telegram history import use the shared parser.
- Data layer: repositories emit write events; widgets, backups, and reminders react in the app layer.
- Play Data safety answers and the privacy policy match what the app does.
- CI: lint, detekt, ktlint, coverage floors, 16 KB alignment, and Play bundle checks on every PR; compileSdk 37.

## [1.6.0] — Legacy audit complete (`v1.6.0-legacy-audit-complete`)

End-to-end quality/architecture pass: Room migration hardening, Hilt account scope,
Compose/AndroidX upgrades, god-file splits, SocialRepository facade removal, and
cloud-first Ktor sync scaffolding. Soft Kotlin file-size baseline is empty.

### Phase 0 — Data-loss / release hygiene
- Fix persistent storage and secret-leak issues (see `docs/PHASE0_DATA_LOSS_FIXES.md`).

### Phase 1 — Room migrations (#97)
- Fail-closed pre-v6 upgrades (`UnsupportedDatabaseUpgradeException`).
- Strengthen idempotent migration helpers and session repairs.

### Phase 2 — Hilt DI (#99)
- Account-scoped `UserComponent` graph for per-user repositories.
- Finish constructor injection for ViewModels / repositories.

### Phase 4 — Compose / AndroidX (#98)
- Compose BOM `2026.06.01` and related AndroidX / deprecated API cleanup.

### Phase 3 — God-file splits & social domain graph
| Step | PR | Summary |
|------|-----|---------|
| 3.1 | #111 | Split `SocialRepository` into domain repositories (+ facade) |
| 3.2 | #122 | Split `FriendsLiveMapScreen` → `social/friends/map/*` |
| 3.3 | #123 | Split `TelegramBotSyncEngine` → `sync/telegram/*` |
| 3.4 | #124 | One social ViewModel per file |
| 3.5 | #125 | Extract `AuthRepository` + `AuthViewModel` from `LoginScreen` |
| 3.6 | #126 | Remove `SocialRepository` facade; inject domain repos |
| 3.7 | #128 | Split remaining presentation god-files (Home, Stats, Nav, Profile, Community, Maintenance) |

Also:
- Kotlin file-size lint gate (soft 600 / ideal 350) with baseline.
- `DatabaseMigrations` split into `migrations/Migrations{Early,Mid,Late}.kt` bands; entry point ≤200 LOC.
- Baseline cleared (zero entries).

Archived planning docs: `docs/archive/PHASE3_PR_DESCRIPTIONS.md`,
`docs/archive/PHASE3_GODFILE_SPLIT_PROMPT.md`.

### Phase 5 — Cloud-first (#127)
- Ktor client layer (`data/remote/ktor/*`).
- `SyncMode` orchestration (`data/sync/cloud/*`).
- Rollback notes: `docs/CLOUD_ROLLBACK.md`.

### Verification
- `./gradlew clean :app:assembleDebug`
- `./gradlew :app:testDebugUnitTest`
- `./gradlew :app:checkKotlinFileSize` (zero baseline entries)

