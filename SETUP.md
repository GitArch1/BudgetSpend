# LocalLedger Spending: setup

How the pieces fit:

```
myBCA email → Gmail → Apps Script (bca_gmail_sync.gs) → LocalLedger Spend sheet ⇄ Android app (android/)
```

## 1. Android Studio (done)

Already installed on this PC, with:
- Android SDK (its path set as `sdk.dir` in `android/local.properties`)
- Java 17 for builds: set `org.gradle.java.home=<path to JDK 17>` in `~/.gradle/gradle.properties` (Android Studio's own Java 25 is too new for this Gradle version)
- Build output in `~/.localledger-build`, outside OneDrive so syncing doesn't lock files. The installable app is `~/.localledger-build/app/outputs/apk/debug/app-debug.apk`.

Open Android Studio → **Open** → choose the `android` folder in this project. If it asks about the SDK location, point it at your Android SDK folder. Don't accept offers to upgrade the Android Gradle plugin for now.

## 2. The app's signing fingerprint (done)

Google uses this to know the sign-in request really comes from your copy of the app. For this PC's debug key it is:

```
SHA-1: 9E:18:48:07:94:D9:B1:EC:13:75:42:7F:DA:D7:B5:4F:15:A1:DA:92
```

If you ever build on another computer, its debug key is different and needs its own Android key in step 3.

## 3. Google Cloud (once, about 15 minutes)

Go to console.cloud.google.com, signed in with the Google account that owns the LocalLedger Spend sheet.

1. **Create a project**: top bar → project picker → **New project** → name it `LocalLedger Spending` → Create.
2. **Turn on the Sheets API**: menu → *APIs & Services* → *Library* → search **Google Sheets API** → **Enable**.
3. **Sign-in screen**: *APIs & Services* → *OAuth consent screen* (or *Google Auth Platform* → *Branding*):
   - User type **External**, app name `LocalLedger Spending`, your email as support and developer contact.
   - Leave it in **Testing**. Under **Test users** (or *Audience*), add your own Google account.
   - Testing mode needs no Google review. Its one limit: you may be asked to sign in again every 7 days.
4. **Android sign-in key**: *APIs & Services* → *Credentials* → **Create credentials** → **OAuth client ID** →
   - Application type **Android**
   - Package name `com.localledger.spending`
   - SHA-1: the value from step 2
   - Create. There's nothing to copy into the app; Google matches it by package name and SHA-1.

## 4. Update the sync script

Copy the latest `bca_gmail_sync.gs` into the sheet's Apps Script editor (replace everything, save).
New rows now also get **Location** (column H). Column G **Reviewed** stays empty, so the app asks you about each one.

## 5. Put the app on your S25 Ultra

1. Phone: *Settings* → *About phone* → *Software information* → tap **Build number** 7 times → turn on **USB debugging** in *Developer options*.
2. Connect the phone with USB, allow the computer when the phone asks.
3. Android Studio: pick your phone in the device list at the top → **Run ▶**.
4. In the app: keep the prefilled sheet link → **Continue with Google** → choose your account → allow access to Google Sheets.
5. The first time, all 69 November rows show as "to review", because column G is new. On the Review tab, tap **Mark all 69 as reviewed** once; after that, only new payments land there.

## What version 0.2 does

The installable file is `LocalLedger-Spending-0.2.apk` in this folder.

- **Welcome:** connect your sheet with Google, choose alerts and the fingerprint lock.
- **Home:** month switcher, spending vs budget, income / invested / sent to people, to-review count, categories vs their budgets, **+** to add.
- **Review:** one transaction at a time, search all categories and subcategories, create a category, "Always use for this payee" (adds a rule at the top of the script's Rules tab), Skip / Save and next, mark all as reviewed.
- **Plan:** Budget (Week / Month / Year, category tree with any depth, tap a row to set its budget or add a subcategory), Bills (reminders 3 days before), Goals, Debts (mark transfers to people as loans, then paid back).
- **Month review:** final budget vs actual per category, and split what's left between goals or next month's budget.
- **Reports:** spending by week, split by category, income vs spending, and a calendar with each day's transactions.
- **Add:** expense, income or a move between your own wallets, with your own exchange rate for other currencies, monthly repeat (becomes a bill) and "this is a loan".
- **Notifications** every 15 minutes for new transactions, with a **Confirm** button that saves the suggested category without opening the app.
- **App lock** with fingerprint or PIN, after a minute away.

### Where everything is stored

All data is in the LocalLedger Spend sheet. The app adds these tabs the first time it connects:

| Tab | Holds |
|---|---|
| Budgets | category → monthly budget |
| Categories | categories and subcategories you create (e.g. `Food & Drink/Coffee`) |
| Bills | name, amount, due day, reminder on/off |
| Goals | name, target, by when, starting amount |
| Debts | which transfers were loans, and paid back |
| Allocations | each month review's plan |

These tabs only ever get new rows added; when something changes, the newest row for it counts. Transactions you add by hand go into the Transactions tab with a reference starting `M`. The phone itself keeps only settings: which sheet, the lock switch, and which notifications it already showed.
