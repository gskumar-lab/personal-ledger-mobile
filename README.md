# personal-ledger-android

Native Kotlin & Jetpack Compose (Material 3) Android port of [personal-ledger](https://github.com/gskumar-lab/personal-ledger), featuring full feature parity and schema v2 (`data.json`) compatibility for seamless Git sync with the Linux desktop & CLI app.

## Features

- **Contacts & Passbook:** Adaptive 50-50 split on tablets/foldables and master-detail navigation on phones, with `− You Gave` / `+ You Got` entries and running balance after every entry.
- **Daybook:** Cross-contact chronological timeline filterable by `You Gave` / `You Got`, date range (`Today`, `7d`, `30d`, `This month`), `#tag`, and live search, with period totals, inline `Edit`, and `Open` contact.
- **Queues, Tags & Search:** `All`, `To receive`, `To give`, `Settled`, and `Overdue` filters; `#tag` chips; live search; and persistent sort order (`Due date`, `Remaining balance`, `Name`, `Newest`).
- **Quick Entry Helpers:** `Settle full balance` and `Today` presets plus a live `AFTER THIS` preview (`SETTLES`, `FLIPS WHO OWES`).
- **Reminders & WhatsApp:** Overdue and upcoming accounts within a configurable window (`3`, `7`, `14`, `30` days), plus pre-filled, editable WhatsApp reminder messages.
- **Exports:** Single-contact **Statement PDF** and full ledger **Summary CSV**, **Entries CSV**, and **Full PDF Statement** via Android Share Sheet or Save to Device (Storage Access Framework).
- **Git Sync (JGit):** Compatible with Linux `data.json` schema v2, supporting HTTPS PAT authentication, auto-sync, **smart 3-way JSON merge**, and manual conflict resolution (`Keep local` / `Keep remote` / `Abort`).
- **Undo / Redo & Settings:** Snapshot undo/redo history, customizable currency symbol (`₹`, `$`, `€`, `£`, `¥`, or custom), reminder window, and text scaling (`85%`–`150%`).

## Building & Testing

Requires JDK 17, Android SDK (API 35), and Gradle 8.10+:

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

GitHub Actions (`.github/workflows/android.yml`) automatically runs unit tests and builds the debug APK on every push and pull request.
