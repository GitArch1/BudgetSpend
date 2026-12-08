# BudgetSpend

A personal Android budgeting app for BCA bank payments. It shows what is free to spend until payday, keeps a budget per category, and turns your spending into a few useful insights and a daily "close today" habit.

## How the data flows

```
myBCA email  →  Gmail  →  Apps Script (bca_gmail_sync.gs)  →  your own Google Sheet  ⇄  the app
```

Your Google Sheet is the only store. The app reads and writes it with your Google account; nothing goes to any other server.

## Set up and build

See [SETUP.md](SETUP.md) for the Apps Script and Sheet setup.

To build the app, from the `android` folder:

```
./gradlew :app:assembleDebug
```

Tests: `./gradlew :app:testDebugUnitTest` for the app, and `node bca_gmail_sync.test.js bca_gmail_sync.gs` for the email parser.

## Licence

MIT, see [LICENSE](LICENSE). The bundled IBM Plex Sans font is under the SIL Open Font License (`android/app/src/main/assets/licenses/`).
