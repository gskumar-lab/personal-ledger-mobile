# Personal Ledger (Android)

A simple, private **Khata & personal ledger app** for Android to track **who owes you** and **who you owe**—with no ads, no cloud lock-in, and full sync compatibility with the [Linux desktop & CLI app](https://github.com/gskumar-lab/personal-ledger).

## How It Works (in 10 seconds)

- **You Gave (`−`):** Money left your pocket (you lent money, or paid someone back).
- **You Got (`+`):** Money came into your pocket (someone paid you back, or you borrowed).
- **Remaining:** `Total You Gave − Total You Got`. When it hits `0`, the account is **Settled**.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshot-contacts.png" width="180" alt="Contacts list" /><br/><sub><b>Contacts & Totals</b></sub></td>
    <td align="center"><img src="docs/screenshot-passbook.png" width="180" alt="Contact passbook" /><br/><sub><b>Passbook</b></sub></td>
    <td align="center"><img src="docs/screenshot-daybook.png" width="180" alt="Daybook timeline" /><br/><sub><b>Daybook</b></sub></td>
    <td align="center"><img src="docs/screenshot-entry.png" width="180" alt="Log entry dialog" /><br/><sub><b>Log Entry</b></sub></td>
    <td align="center"><img src="docs/screenshot-undo.png" width="180" alt="Undo impact preview" /><br/><sub><b>Safe Undo Preview</b></sub></td>
  </tr>
</table>

---

## How to Install (Easy Guide)

> Works on **Android 8.0 or newer**.

### Option 1: Download & Install on Your Phone (Recommended)

1. Open [**Latest Release**](https://github.com/gskumar-lab/personal-ledger-mobile/releases/latest) in your phone's browser.
2. Tap the **`personal-ledger-v*.apk`** file to download it.
3. Open the downloaded file and tap **Install**.
   - *If Android asks, tap **Settings** → turn on **Allow from this source** ("Install unknown apps"), then go back and tap **Install**.*
4. **Future updates:** Inside the app, go to **Settings (⚙) → Check for updates → Download & Install**. Your data stays safe and updates in-place.

### Option 2: Latest Test Build (GitHub Actions)

1. Open [**Android CI runs**](https://github.com/gskumar-lab/personal-ledger-mobile/actions/workflows/android.yml) *(requires a GitHub login)*.
2. Tap the newest green run and download **`personal-ledger-debug-apk`**.
3. Unzip it and install `app-debug.apk`.

### Option 3: Build from Source (Developers)

Requires **JDK 17**, **Android SDK (API 35)**, and **Gradle 8.10+**:

```bash
git clone https://github.com/gskumar-lab/personal-ledger-mobile.git
cd personal-ledger-mobile
gradle testDebugUnitTest
gradle assembleDebug
```

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Quick Start (First 2 Minutes)

1. **Add your first contact:** Tap the gold **`+`** button. Type a name—or tap **Pick from Mobile Contacts** to fill Name & Phone automatically—enter the opening amount, and tap **Add**.
2. **Record a payment:** Open a contact and tap **`− You Gave`** or **`+ You Got`**.
   - Tap **Settle full balance** to auto-fill the exact remaining amount.
   - Check the **AFTER THIS** preview box before tapping **Record** to see the new balance.
3. **See all activity:** Switch to the **Daybook** tab to view every transaction across all contacts by date, type, or `#tag`.
4. **Send a reminder:** Open a contact and tap **WhatsApp** to send a pre-filled reminder message (you can edit it before sending).
5. **Export reports:**
   - Tap **Statement PDF** inside a contact for a single-person passbook PDF.
   - Tap the **Download (⬇)** icon in the top bar for **Summary CSV**, **Entries CSV**, or a **Full PDF Statement**.
6. **Undo / Redo safely:** Tapping **Undo** or **Redo** shows a clear preview of **what it does**, **who it affects**, **what changes**, and **the final result** before applying.

---

## Optional Features in Settings (⚙)

- **App Lock (PIN or Pattern):** Protect your ledger with a 4–6 digit PIN or 3×3 Pattern on launch, plus an option to **Require lock for confirmations** (deleting accounts, removing entries, undo/redo).
- **Daily Reminder Notifications:** Turn on **Enable notifications** and pick a time (like `9 AM`) to get a single clean summary whenever someone is overdue or due soon.
- **Currency, Reminder Window & Text Size:** Switch currency (`₹`, `$`, `€`, `£`, `¥`, or custom), due-soon window (`3`, `7`, `14`, `30` days), and text scale (`85%`–`150%`).

---

## Syncing Between Phone & Linux (Optional)

You can keep your Android phone and Linux computer in sync using a private GitHub repository:

1. Create a **private GitHub repo** (e.g., `my-ledger-data`) to store your `data.json`.
2. On GitHub, go to **Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**:
   - **Repository access:** **Only select repositories** → pick your ledger data repo.
   - **Permissions → Contents:** **Read and write**.
3. In the Android app, tap the **Cloud Sync (☁)** icon in the top bar:
   - **Remote URL:** `https://github.com/<your-username>/<your-repo>.git`
   - **Git username:** your GitHub username
   - **Personal Access Token (PAT):** paste your token
4. Tap **Save remote**, then **Use remote** (if your data is already on GitHub) or **Sync now**.
   - Concurrent edits from phone and Linux are automatically combined using **smart 3-way JSON merge**.

## License

Licensed under the [MIT License](https://github.com/gskumar-lab/personal-ledger/blob/main/LICENSE).
