# TruckoRig control inventory

Light Midnight & Gold screenshots: `docs/qa/screens/`.
Compose UI tests (Robolectric in unit CI, same cases on the emulator):
`ReleaseControlCatalogUiTest` and `ReleaseControlCatalogInstrumentedTest`.

Prices asserted on the paywall come from a fake Play quote: **$4.99/month**, **$49.99/year**, **14-day** store trial. No on-device trial. Camera uses a generated JPEG. Location stamp used by tests is Garner, NC (not a live GPS fix).

`covered` is `yes` only when a test taps the control and checks the result.
`status` is `pass` when that test passed locally, otherwise `not run`.

| Screen | Control | Expected action | Covered | Status |
|---|---|---|---|---|
| First run | Save (empty name) | Stays disabled | yes | pass |
| First run | Skip | Local sign-in, no name required | yes | pass |
| First run | First name + Save | Signs in as Alex | yes | pass |
| Telegram token | Later | Skips the wizard | yes | pass |
| Telegram paired | Done | Finishes linking | yes | pass |
| Telegram premium step | Later / plan picker | Offers Premium, can skip | no | not run |
| Journal opening | Opening message | Shown while the database opens | yes | pass |
| Journal failed | Try again | Calls retry | yes | pass |
| Journal failed | Recover journal | Calls recover | yes | pass |
| Home | Diesel tile | Opens the diesel journal | yes | pass |
| Home | Paycheck tile | Opens paychecks | yes | pass |
| Home | Expense tile | Opens other expenses | yes | pass |
| Home | Scanner tile | Opens the scanner | yes | pass |
| Home | Load row | Opens that load | yes | pass |
| Home | Period: This week, then Last week | Filter becomes last week | yes | pass |
| Home | Search | Shows the search field | no | not run |
| Home | Menu | Opens the drawer | no | not run |
| Home | Add load FAB | Opens add load | no | not run |
| Add load modes | Paste / Manual / Photo or PDF | Switches the entry mode | yes | pass |
| Add load | Save load | Saves a parsed or manual load | no | not run |
| Load detail | Edit, dispute, camera, share | Open those flows | no | not run |
| Weekly goal | Previous week | Asks for the previous week | yes | pass |
| Weekly goal | Custom amount | Opens the amount form | yes | pass |
| Weekly goal | Save | Reports the typed amount | yes | pass |
| Weekly goal | Cancel | Closes the form | yes | pass |
| Weekly goal | See Premium | Opens the paywall | yes | pass |
| Drawer | Paycheck, Diesel, Other expenses, Reports, Taxes, Map | Navigates to that destination | yes | pass |
| Drawer | Camera, Scanner | Navigates to that destination | yes | pass |
| Drawer | Maintenance, Settings, Gallery, What to improve, About app | Navigates to that destination | yes | pass |
| Quick actions | Add load, Camera, Scanner, Add diesel | Runs that action | yes | pass |
| Distance units | Miles / Kilometers | Selects that unit | yes | pass |
| Distance units | Back | Leaves the screen | yes | pass |
| Language | English, Русский, Español, Français | Selects that language | yes | pass |
| Language | Back | Leaves the screen | yes | pass |
| Gallery | Photos / Scans | Switches the tab | yes | pass |
| Gallery | Take photo | Starts a capture | yes | pass |
| Gallery | Back | Leaves the screen | yes | pass |
| Camera permission | Open settings | Sends the app-settings intent | yes | pass |
| Camera permission | Continue without a photo | Leaves the camera | yes | pass |
| Camera preview | Shutter | Saves a photo | no | not run |
| Improve | Add / Improve / Works / Broken | Selects the topic | yes | pass |
| Improve | Send (empty) | Stays on the screen | yes | pass |
| Improve | Send (with text) | Hands the draft to email or the clipboard | yes | pass |
| Improve | Back | Leaves the screen | yes | pass |
| About | What to improve | Opens feedback | yes | pass |
| About | Back | Leaves the screen | yes | pass |
| Privacy | Privacy link | Opens the policy URL | yes | pass |
| Privacy | Back | Leaves the screen | yes | pass |
| Paywall | Monthly / Yearly | Selects that plan | yes | pass |
| Paywall | Start 14-day free trial | Starts the Play purchase | yes | pass |
| Paywall | Restore purchases | Asks Play to refresh | yes | pass |
| Paywall | Back | Closes the paywall | yes | pass |
| Settings | Backup, CSV, language row, units row, week start, RPM, Telegram, quiet hours, privacy row, theme, sounds, delete | Open the matching sheet or screen | no | not run |
| Profile | Name, backup, Premium | Edit name, open settings, open paywall | no | not run |
| Diesel / Paycheck / Expenses / Maintenance / Taxes / Reports / Map / Scanner | Screen buttons | Their own save, filter, and share actions | no | not run |
| Bottom bar | Home, Stats, Profile | Switches the main tab | no | not run |

Hilt screens that open a database (full add-load form, journals, map, live camera, settings sheets) are not launched in this catalog. The drawer test checks that each of those destinations is wired to a click. A phone pass for them is in `smoke-checklist.md`.
