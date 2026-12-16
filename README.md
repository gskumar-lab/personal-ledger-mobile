# personal-ledger-mobile

Native Kotlin & Jetpack Compose (Material 3) Android port of [personal-ledger](https://github.com/gskumar-lab/personal-ledger), featuring full feature parity and schema v2 (`data.json`) compatibility for seamless Git sync with the Linux desktop & CLI app.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshot-contacts.png" width="210" alt="Contacts list" /><br/><sub><b>Contacts & Totals</b></sub></td>
    <td align="center"><img src="docs/screenshot-passbook.png" width="210" alt="Contact passbook" /><br/><sub><b>Passbook & Actions</b></sub></td>
    <td align="center"><img src="docs/screenshot-daybook.png" width="210" alt="Daybook timeline" /><br/><sub><b>Daybook Timeline</b></sub></td>
    <td align="center"><img src="docs/screenshot-entry.png" width="210" alt="Log entry dialog" /><br/><sub><b>Log Entry & Preview</b></sub></td>
  </tr>
</table>

## Download & Install

> Requires **Android 8.0 (API 26)** or newer.

### Option 1: Direct APK (GitHub Releases — Recommended)

1. Open [**Latest Release**](https://github.com/gskumar-lab/personal-ledger-mobile/releases/latest) on your Android device or computer.
2. Download the attached `personal-ledger-v*.apk` file.
3. Tap the downloaded `.apk` to install (allow **Install unknown apps** when prompted).

> Releases are signed with a persistent release key, so future updates install cleanly **in-place** without uninstalling or losing local data.

### Option 2: Latest CI Build (GitHub Actions)

If you want the latest build from `main` between releases:

- **Browser:** Open [**Android CI runs**](https://github.com/gskumar-lab/personal-ledger-mobile/actions/workflows/android.yml), pick the latest green run, and download the **`personal-ledger-debug-apk`** artifact *(requires a GitHub login)*.
- **GitHub CLI:**
  ```bash
  gh run download --repo gskumar-lab/personal-ledger-mobile --name personal-ledger-debug-apk
  ```
  Then install `app-debug.apk` via `adb install app-debug.apk` or by transferring it to your phone.

### Option 3: Build from Source

Requires **JDK 17**, **Android SDK (API 35)**, and **Gradle 8.10+**:

```bash
git clone https://github.com/gskumar-lab/personal-ledger-mobile.git
cd personal-ledger-mobile
gradle testDebugUnitTest
gradle assembleDebug
```

The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Features

- **Contacts & Passbook:** Adaptive 50-50 split on tablets/foldables and master-detail navigation on phones, with `− You Gave` / `+ You Got` entries and running balance after every entry.
- **Daybook:** Cross-contact chronological timeline filterable by `You Gave` / `You Got`, date range (`Today`, `7d`, `30d`, `This month`), `#tag`, and live search, with period totals, inline `Edit`, and `Open` contact.
- **Queues, Tags & Search:** `All`, `To receive`, `To give`, `Settled`, and `Overdue` filters; `#tag` chips; live search; and persistent sort order (`Due date`, `Remaining balance`, `Name`, `Newest`).
- **Quick Entry Helpers:** `Settle full balance` and `Today` presets plus a live `AFTER THIS` preview (`SETTLES`, `FLIPS WHO OWES`).
- **Reminders & WhatsApp:** Overdue and upcoming accounts within a configurable window (`3`, `7`, `14`, `30` days), optional daily notification digest at your chosen time with deep-link/WhatsApp actions, plus pre-filled, editable WhatsApp reminder messages.
- **Exports:** Single-contact **Statement PDF** and full ledger **Summary CSV**, **Entries CSV**, and **Full PDF Statement** via Android Share Sheet or Save to Device (Storage Access Framework).
- **Git Sync (JGit):** Compatible with Linux `data.json` schema v2, supporting HTTPS PAT authentication, auto-sync, **smart 3-way JSON merge**, and manual conflict resolution (`Keep local` / `Keep remote` / `Abort`).
- **Undo / Redo & Security:** Confirmation-protected Undo/Redo history, optional PIN or Pattern **App Lock** (with optional lock on sensitive confirmations), customizable currency symbol (`₹`, `$`, `€`, `£`, `¥`, or custom), reminder window, text scaling (`85%`–`150%`), and in-app **Check for updates** via GitHub Releases.

## Syncing with Linux `personal-ledger`

1. Create a **Fine-grained Personal Access Token** on GitHub scoped **only** to your ledger data repository with **Contents: Read and write**.
2. In the Android app, tap the **Git Sync** (cloud) icon in the top bar.
3. Enter your data repository's HTTPS URL (`https://github.com/<user>/<repo>.git`), your GitHub username, and the PAT.
4. Tap **Save remote**, then **Use remote** (to pull an existing `data.json` with a local backup) or **Sync now** (to merge and push).

## License

Licensed under the [MIT License](https://github.com/gskumar-lab/personal-ledger/blob/main/LICENSE).
