# TruckoRig control inventory

Light Midnight & Gold screenshots: `docs/qa/screens/` and CI artifact `app/build/reports/qa-screens/`.

Tests: `ReleaseControlCatalogUiTest` (Robolectric, unit CI) and `ReleaseControlCatalogInstrumentedTest` (emulator). Paywall quote is $4.99/month, $49.99/year, 14-day store trial. Camera is a generated JPEG. Map tiles and the live camera shutter stay manual.

`yes` means a test taps that control and checks the result. `pass` means that test passed locally.

| Screen | Control | Expected action | Covered | Status |
|---|---|---|---|---|
| Onboarding / first run | Save while the name is empty | Stays disabled | yes | pass |
| Onboarding / first run | Skip | Local sign-in | yes | pass |
| Onboarding / first run | First name + Save | Signs in as Alex | yes | pass |
| Onboarding / Telegram token | Later | Skips the wizard | yes | pass |
| Onboarding / Telegram paired | Done | Finishes linking | yes | pass |
| Onboarding / Telegram premium | Later, plan cards | Skip or open Play | no | not run |
| Journal opening | Opening copy | Shown while the database opens | yes | pass |
| Journal failed | Try again / Recover journal | Retry or recover | yes | pass |
| Bottom tabs | Home, Stats, Profile | Switches the main tab | yes | pass |
| Home | Diesel, Paycheck, Expense, Scanner tiles | Opens that journal | yes | pass |
| Home | Load row | Opens the load | yes | pass |
| Home | Period This week → Last week | Filter changes | yes | pass |
| Home | Search, menu, Share, Profile avatar | Toggles search, opens the drawer, share, profile | yes | pass |
| Home | Add load FAB | Opens add-load | no | not run |
| Add load | Paste / Manual / Photo or PDF | Switches mode | yes | pass |
| Add load | Rate, Stop A, Save load | Saves when rate and a stop exist; card shows #T-100 | yes | pass |
| Add load | Delete, then Cancel, then Delete | Confirm dialog; cancel keeps the card; delete removes it | yes | pass |
| Load card | Camera / scanner on the card | Open camera or scanner for that load | no | not run |
| Weekly goal | Previous week | Requests the previous week | yes | pass |
| Weekly goal | Custom amount, Save, Cancel | Edits the target | yes | pass |
| Weekly goal | See Premium | Opens the paywall | yes | pass |
| Drawer | Paycheck, Diesel, Other expenses, Reports, Taxes, Map, Camera, Scanner, Maintenance, Settings, Gallery, What to improve, About | Each item navigates | yes | pass |
| Quick actions | Add load, Camera, Scanner, Add diesel | Runs that action | yes | pass |
| Diesel journal | Fill row | Opens the fill | yes | pass |
| Diesel journal | Delete confirm / Cancel | Cancel keeps the row; Delete removes it | yes | pass |
| Diesel journal | Add fill, week arrows, import | Open the form or import sheet | no | not run |
| Paycheck journal | Paycheck row | Opens the paycheck | yes | pass |
| Paycheck journal | Delete confirm | Removes the row | yes | pass |
| Paycheck journal | Add paycheck, replace-week dialog | Save or replace a week | no | not run |
| Other expenses | Save of a validated amount and description | Row appears; total becomes $12.50 | yes | pass |
| Other expenses | Delete, Cancel, Delete | Cancel keeps the row; confirm removes it | yes | pass |
| Other expenses | Share CSV, receipt photo | Share or attach a file | no | not run |
| Maintenance / ТО | Done, Delete then Cancel, Delete, Add reminder | Completes the reminder, confirm keeps or removes it, Add adds Tires | yes | pass |
| Maintenance / ТО | Reminder dialog fields, history PDF, receipt photo | The reminder dialog never goes idle in the test runner; PDF and the photo picker need the system UI | no | not run |
| Taxes | Send data: uncheck Loads, Send | File includes diesel, per diem, and maintenance | yes | pass |
| Taxes | Quarter arrows, year chips | Change the tax period | no | not run |
| Reports | Share on the home bar | Starts the share action | yes | pass |
| Reports | PDF or text dialog | Needs the report model; the system share sheet stays manual | no | not run |
| Map | Add load while the map is loading | Add-load action; tiles stay manual | yes | pass |
| Map | Back | Leaves the map | yes | pass |
| Map | State chips, fullscreen, real tiles | Need the map SDK | no | not run |
| Gallery | Photos / Scans, Take photo, Back | Switch tab, start capture, leave | yes | pass |
| Camera permission | Open settings is shown; Continue without a photo | Continue leaves; opening system Settings stays manual | yes | pass |
| Camera shutter | Take a photo | Needs the camera | no | not run |
| Language | English, Русский, Español, Français, Back | Selects the language | yes | pass |
| Distance units | Miles, Kilometers, Back | Selects the unit | yes | pass |
| Settings rows | Backup, CSV, Language, Units, Week start, RPM, Telegram, Quiet hours, Privacy, Delete all data | Each row opens its sheet; Cancel closes it | yes | pass |
| Settings / privacy sheet | Privacy page link is shown | Opening the browser stays manual | yes | pass |
| Settings / backup | Restore preview: Cancel, then Restore | Cancel keeps the journal; Restore applies the file counts | yes | pass |
| Settings / backup | Pick an export or import file | System file picker | no | not run |
| Settings switch | Theme switch off, on, off | The switch follows the tap | yes | pass |
| Settings sheets | Week chips, RPM save, quiet-hours times, sounds | Those editors read a Hilt model as soon as they open | no | not run |
| Improve | Topic chips, Send empty, type a note, Back | Empty send stays; the note is kept; mail handoff stays manual | yes | pass |
| About | What to improve, Back | Opens feedback, leaves | yes | pass |
| Paywall | Monthly, Yearly | Selects the plan | yes | pass |
| Paywall | Start 14-day free trial | Starts the Play purchase | yes | pass |
| Paywall | Restore purchases, Back | Refresh Play, close | yes | pass |
| Profile | Last name + Save | Saves Alex Driver and shows it | yes | pass |
| Profile | Premium, backup row | Opens paywall or settings; the paywall itself is covered above | no | not run |
