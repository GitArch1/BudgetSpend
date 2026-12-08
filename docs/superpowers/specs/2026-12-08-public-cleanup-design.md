# Clean the folder for a public GitHub repo

**Why:** the owner wants to publish BudgetSpend on GitHub where anyone can see it. Nothing personal may go up, and the folder should be tidy.

**Goals**
- No personal data in anything pushed: the owner's Google Sheet ID, real BCA transactions, people's names.
- One clean first commit holding the current app (0.17.0) and its docs.
- Folder free of build clutter.

**Non-goals:** creating the GitHub repo or pushing (the owner does that, or asks later); changing how the app works.

**Anti-goal:** losing the old history. It is kept locally, never pushed.

## Approaches
- **A. Fresh history (chosen):** back up the old history to a bundle file, then start a new history whose first commit is the cleaned folder. Nothing old can leak; GitHub won't show the 22 earlier commits.
- **B. Rewrite history:** keep the commits and scrub them with git-filter-repo. Rejected: needs a new tool, and any missed spelling or file leaks.
- **Push as is:** rejected, it publishes the Sheet ID and bank data.

## What changes
1. **Personal data out of the code**
   - `WelcomeScreen.kt:49`: the sheet link field starts empty instead of the owner's sheet.
   - `ModelTest.kt:135`: the Sheet ID becomes a made-up ID of the same shape.
   - `bca_gmail_sync.test.js`: the real transactions become made-up ones in the same format (shops, people, amounts, refs). The tests must still pass.
   - A final search for the Sheet ID, the people's names and the real ref numbers must find nothing.
2. **Tidy**
   - Delete the old APKs: root 0.10.7 to 0.16.2, and `android/BudgetSpend-0.10.0.apk` and `android/BudgetSpend-0.11.0.apk`. Keep `BudgetSpend-0.17.0.apk` (git-ignored).
   - `.superpowers/`, `.impeccable/`, build folders and `november_2026_transactions.tsv` stay on disk and stay ignored.
   - Add `.gitignore` entries for the bundle file (`*.bundle`).
3. **README.md:** what the app is, how the data flows (myBCA email → Gmail → Apps Script → your own Google Sheet ⇄ app), and a pointer to SETUP.md. No personal details.
4. **Fresh history**
   - `git bundle create BudgetSpend-history.bundle --all` in the project folder (ignored), then check it with `git bundle verify`.
   - Delete the old `.git`, run `git init -b main`, keep the commit author as it is now (`BudgetSpend <noreply@localhost>`), and make one commit: "BudgetSpend 0.17.0".
   - Before committing, list the staged files and check that no APK, TSV, `local.properties` or tool folder is in it.

5. **LICENSE (owner asked for one):** MIT, my call: the shortest common licence that lets anyone reuse the code with credit. Copyright line "Copyright (c) 2026 BudgetSpend", not the owner's real name (private); they can change it to their name or GitHub handle. The bundled IBM Plex Sans keeps its own OFL licence in `android/app/src/main/assets/licenses/`, and the README says so.

## Left to the builder
The wording of the README and the made-up fixture data.
