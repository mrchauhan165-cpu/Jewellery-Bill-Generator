# GoldenBill — Jewellery Billing

A fast, offline-first web app for jewellers to create GST-ready invoices and
estimates for gold, silver, platinum and diamond jewellery — with per-gram
rates, wastage / value addition, making charges, stone charges, old-metal
exchange, part payments, and print-ready output on A4, A5, Letter or 80 mm
thermal paper.

The same billing experience is available as a native Android APK and as a
static website. The Android app bundles every web asset inside the APK, needs
no server, and continues working without internet. Bills, settings, rates,
images, and drafts are stored locally in the app's private WebView storage.
Android can keep a single JSON backup in a user-selected Google Drive folder
through the system document provider; no Drive API key or server is required.

## Features

**Billing**
- Line items with gross / less / net weight, wastage (VA) %, rate per gram,
  and making charges as **per gram**, **% of metal value**, **per piece** or
  **flat**; stone / other charges and per-item discount.
- Purity presets (24K / 22K / 18K / 14K / 925 silver / 950 platinum …) that
  auto-fill today's rate; HSN and HUID fields.
- Old-metal exchange: net weight × purity × rate, minus a melting/testing
  deduction, subtracted from the bill (negative totals become a refund).
- Bill-level discount (amount or %) applied pro-rata **before** tax.
- Tax modes: GST (CGST + SGST), IGST, VAT, sales tax or none; tax-exclusive or
  tax-inclusive pricing; per-item tax-rate override (e.g. 18 % on a watch).
- Additional charges (hallmarking, certification, courier) with their own tax
  rate. Round-off to the nearest unit. Multiple payments (cash / UPI / card…)
  with balance due.
- Amount in words (Indian lakh/crore or international system), metal summary
  with fine weight, tax split.
- Tax invoices and estimates with separate auto-numbering
  (`INV-0001`, `EST-0001`; prefix & padding configurable).

**Output**
- Live preview with three templates (Classic / Modern / Compact) and four
  paper sizes (A4 / A5 / Letter / 80 mm thermal).
- Print or save as PDF; print Original + Duplicate (+ Office copy) in one go.
- On Android, create and attach the bill PDF to a WhatsApp share (user chooses
  the chat and confirms sending); the WhatsApp action does not send text only.
- Download a standalone HTML copy or copy a WhatsApp-friendly text summary.

**Records & settings**
- Saved bills with search, filters (invoices / estimates / due / paid),
  outstanding & monthly totals, CSV export, re-open / duplicate / delete.
- Previous customers auto-suggest.
- Shop profile (logo, signature, GSTIN, PAN, BIS licence, bank/UPI details,
  terms, footer) and billing defaults.
- Today's rates board with "derive karat rates from 24K" and a quick
  calculator.
- Structured JSON backup / restore of settings, bills, current draft, and selected invoice template / paper / copy count. Android can sync one JSON snapshot to a user-selected Drive folder; PDFs are not part of that snapshot and are made on demand.
- Keyboard shortcuts: `Ctrl/⌘+S` save, `Ctrl/⌘+P` preview → print.

## Running

For a quick browser demo, open `index.html` or serve the folder with any
static server. For normal Android use, install the APK; it contains the web
assets and launches as a native Android app, without opening an HTML file in a
browser:

```bash
python3 -m http.server 8080
# then open http://localhost:8080/
```

It works fully offline and uses device/system fonts; there are no remote runtime assets.

## Android APK

This repository contains a native Capacitor Android project in `android/`.
Use Node.js 22 and JDK 21, then run:

```bash
npm ci
npm test
npm run android:apk
```

The installable debug APK is written to:

```
android/app/build/outputs/apk/debug/app-debug.apk
```

For Android Studio development, run `npm run android:open`. After changing
`index.html`, `css/`, or `js/`, run `npm run android:sync` to copy those assets
into the native project. The generated `www/` staging directory is intentionally
ignored; the synced assets in the Android project are committed so it can also
be opened directly in Android Studio.

GitHub Actions tests and compiles the Android app on pull requests, pushes to `main`,
and manual runs. To publish an installable update APK, configure the repository
Actions secrets `GOLDENBILL_SIGNING_KEYSTORE_BASE64` and
`GOLDENBILL_SIGNING_KEYSTORE_PASSWORD`. The workflow uses that same private key
for each APK and only uploads the APK artifact when stable signing is enabled.
Keep the key safe and do not rotate it: Android only permits an in-place update
when the package ID and signing key match. The package ID remains
`com.jewellerybill.generator`.

Older APKs built before stable signing may use a different CI debug key. Moving
to the stable key can therefore require one uninstall/reinstall; back up and
sync app data to Drive first, then reconnect the Drive folder after reinstall.
Future APKs signed with the configured key can be installed as updates.

Android data is private to the installed app and persists across app restarts
and upgrades. Android removes it when the app is uninstalled or its storage is
cleared, so use **Settings → Save backup to Drive / files** before either
action.

### Google Drive automatic backup (no app/backend charge)

In the Android app, open **Settings → Automatic Drive backup → Connect Drive
folder**. In Android's folder picker, choose Google Drive, select the account if
prompted, then choose a folder and grant access. The app keeps a persistent
permission only for that folder and maintains one file named
`jewellery-bill-autosync.json`. Bills/drafts/settings are written as structured
JSON after local changes, and the current Drive snapshot is merged at app
startup. It does not store PDFs. Internet is needed to sync; local billing
continues offline and retries when the connection returns, on a later save, or at app restart. The permission can
be removed with **Turn off auto sync** or in Android settings.

This uses the user's own Drive account and its existing storage quota through
Android's document provider; no Google API key, server, or separate API fee is
needed. The snapshot counts against available Drive storage; charges may apply
if the account's storage limit is exceeded. Keep one device editing at a time:
this is a lightweight backup sync, not a real-time multi-user database. Manual
**Save backup to Drive / files** and **Restore from Drive / files** remain
available. Browser builds keep manual JSON export/import; automatic Drive sync
is Android-only.

### Status bar and safe areas

Android 15 (API 35) forces every app that targets SDK 35 to draw edge-to-edge,
so the WebView runs under the status and navigation bars and the app's topbar
ended up behind the clock. Two settings keep the content clear of them:

- `capacitor.config.json` sets `android.adjustMarginsForEdgeToEdge` to `auto`,
  which makes Capacitor margin the WebView in by the system-bar and
  display-cutout insets on API 35+ and consume those insets, so nothing is
  drawn underneath the bars.
- `index.html` declares `viewport-fit=cover` and `css/app.css` pads the topbar,
  sidebar, sticky summary, mobile total bar and toasts with
  `env(safe-area-inset-*)`. That is what protects the same layout in a phone
  browser and on iOS; inside the Android app the insets are already consumed,
  so these resolve to `0px` and no padding is applied twice.

The strips left behind the now-transparent bars show the window background from
`android/app/src/main/res/values/styles.xml` (`@color/systemBarBackground`,
white, matching the topbar), with `windowLightStatusBar` /
`windowLightNavigationBar` keeping the system icons dark so they stay readable.
`Window.setStatusBarColor()` and the old `overlaysWebView` escape hatch are
no-ops for apps targeting SDK 35, and Android 16 removed the
`windowOptOutEdgeToEdgeEnforcement` opt-out, so the insets are handled rather
than avoided.

## Project layout

```
index.html         App shell (editor, preview, history, rates, settings)
css/app.css        Application UI styles
css/invoice.css    Invoice document styles (screen + print, 3 templates)
js/utils.js        Formatting, currency, dates, amount-in-words
js/calc.js         Pricing engine (pure functions — no DOM)
js/store.js        localStorage persistence, numbering, backup/restore
js/invoice.js      Invoice HTML renderer + text summary
js/app.js          UI controller
tests/             Node test-suite for the engine and a jsdom integration run
android/           Native Android Studio/Gradle project
capacitor.config.json  Native wrapper configuration
scripts/copy-web.js    Stages web assets before Capacitor sync
.github/workflows/android.yml  CI APK build
```

## Pricing model

For each line item:

```
net weight        = gross − less (stones / thread / lac)
wastage weight    = net × wastage %
metal value       = (net + wastage) × rate per gram
making            = per-gram × net | % of metal value | per piece × qty | flat
line amount       = metal value + making + stone + other − item discount
```

Bill discount is allocated across lines proportionally, then tax is applied
(or backed out, if prices are tax-inclusive). Additional charges are taxed at
their own rate. Old-metal exchange value is deducted from the grand total,
the result is rounded (optional) and payments are subtracted to give the
balance.

## Tests

```bash
npm test                    # engine tests (no dependencies; integration suite skips without jsdom)
npm i -D jsdom && npm test  # also runs the jsdom integration suite
```

## Notes

- Default rates in **Today's rates** are placeholders — update them from your
  board rate each morning.
- Because data is stored per browser, use **Settings → Backup** regularly
  and before switching devices or clearing browser data.
