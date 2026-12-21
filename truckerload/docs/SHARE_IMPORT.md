# Share sheet import

TruckoRig appears in the Android system share sheet and in **Open with**. A shared or opened
file is copied on the phone, shown on a preview screen, and only then handed to a journal
form. Nothing is written to the database until the driver taps **Save** on that form.

Processing stays on the phone. Text comes from the share itself, from the PDF text layer
(`PdfTextLayerExtractor`), or from the existing on-device OCR path (`LoadDocumentTextExtractor`
→ ML Kit Latin, then Tesseract when the Latin result is empty or Cyrillic). Nothing in this
flow is uploaded.

## Preview-first flow

1. `ShareReceiverActivity` copies the URI into `cache/share-inbox/` before the temporary grant ends.
2. If App Lock is on, the staged copy waits behind the biometric / PIN gate.
3. The preview screen shows the PDF pages, the photo, or the extracted spreadsheet / text.
4. **Auto-fill** spends one free smart import (3 per calendar month) unless Premium is active,
   then opens the matching form with fields pre-filled and the file attached.
5. **Cancel** deletes the staged copy and saves nothing.

Low-confidence files open the type picker. Settlement packets that list trips are classified
as Paycheck, never as a Load.

## Why a separate activity

The official receiving guide is
[Receive data from other apps](https://developer.android.com/develop/ui/compose/sharing/receive).
`MainActivity` is the launcher task (`singleTop`, deep links, the Loads journal). Putting
`ACTION_SEND` on it would mix share extras with those deep links and would leave a second
recents entry while the driver is still in Gmail or WhatsApp.

`ShareReceiverActivity` is the share target instead:

- `exported=true` with `CATEGORY_DEFAULT`, which `startActivity` always adds.
- Filters for `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, and `ACTION_VIEW` covering text, PDF,
  images, XLSX, XLS, and CSV.
- `launchMode=singleTask` and `taskAffinity=""` so a second share reuses this activity
  instead of stacking, and the share task is not the app's normal task.
- `excludeFromRecents=true` so the checker does not sit in Recents.
- `configChanges` includes orientation so a rotate does not run the import twice.
  `onCreate` also ignores a restored instance: the URI grant does not survive process death.

## Limits and checks

- At most 8 files, 20 MB each, 40 MB per share. Larger input is refused and nothing is saved.
- Shared text is capped at 500 KB.
- The first bytes must agree with the declared type (`%PDF`, JPEG, PNG, GIF, WEBP, HEIC, or
  text with no NUL). A renamed executable is not parsed as a PDF.
- Classic `.xls` keeps the "save as .xlsx" hint.

## Classification

`SmartFileClassifier` scores spreadsheet structure, the document header, the filename, and
multilingual keywords, then applies hard vetoes:

- Settlement markers (`Net Pay`, `Driver Settlement`, `Pay Period`, `YTD`, `Gross Pay`,
  `Deductions`) block Load and route to Paycheck.
- Diesel and DEF on the same receipt classify as Diesel.
- A signed POD / BOL without rate or linehaul markers goes to Other.

Duplicates (SHA-256 or load number + broker) show a warning on the preview. They still do
not insert a row.

## Quota and pending files

Preview and Cancel are free. Auto-fill is unlimited on Premium. Free drivers get 3 auto-fills
per `YYYY-MM`. After that, Auto-fill opens the Premium paywall and keeps the staged file in
`SharePendingStore` for 24 hours so a trial or subscription can resume the same file.
