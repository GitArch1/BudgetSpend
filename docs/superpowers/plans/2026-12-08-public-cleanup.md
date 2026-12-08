# Public cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the project folder safe and tidy to publish on a public GitHub repo, with one fresh commit.

**Architecture:** Scrub the three places holding personal data, delete old APKs, add README and MIT LICENSE, back up the old git history to a bundle, then re-init git with one commit.

**Tech Stack:** git, Kotlin/Gradle (unit tests), Node (Apps Script test).

**Spec:** `docs/superpowers/specs/2026-12-08-public-cleanup-design.md`

## Global Constraints
- Nothing pushed may contain the owner's Sheet ID, real BCA payees, people's names or real reference numbers.
- Commit author stays `BudgetSpend <noreply@localhost>`; never the owner's name or email.
- Do not create a GitHub repo or push.
- Keep `BudgetSpend-0.17.0.apk`, `.superpowers/`, `.impeccable/`, `november_2026_transactions.tsv` on disk (all git-ignored).

## Review Focus
- The Sheet ID in a second spelling (URL-encoded, split across lines): the final search uses the ID's first 12 characters.
- Real data left in a file not named in the spec: the final search runs over every staged file, not just the three edited ones.
- The bundle being unreadable after `.git` is deleted: verify it before deleting.
- An ignored file sneaking into the first commit via `git add -f`: only plain `git add -A` is used, and the staged list is checked.
- Welcome screen with an empty link: the existing "not a link" handling must still show its message, not crash (covered by `sheetIdFrom` returning null, tested in ModelTest).

---

### Task 1: Scrub personal data

**Files:**
- Modify: `android/app/src/main/java/com/localledger/spending/ui/WelcomeScreen.kt:49`
- Modify: `android/app/src/test/java/com/localledger/spending/data/ModelTest.kt:135`
- Modify: `bca_gmail_sync.test.js:13-24`

- [ ] **Step 1:** WelcomeScreen line 49: initial value of `link` becomes `""`.
- [ ] **Step 2:** ModelTest line 135: `val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789-_abcd"` (44 chars, same shape). Assertions unchanged.
- [ ] **Step 3:** `bca_gmail_sync.test.js`: replace each case's payee, person name, amounts, dates and refs with made-up values in the same field layout. Payees must still match a `DEFAULT_RULES` key so each expected category stays the same (read `DEFAULT_RULES` in `bca_gmail_sync.gs` to pick them). Every person's name becomes made up (`BUDI SANTOSO`, `SAMPLE USER`).
- [ ] **Step 4:** Run `./gradlew :app:testDebugUnitTest -q` in `android/`. Expected: no output, exit 0.
- [ ] **Step 5:** Run `node bca_gmail_sync.test.js bca_gmail_sync.gs november_2026_transactions.tsv`. Expected: every line starts with `ok`, exit 0.

### Task 2: Tidy, README, LICENSE

**Files:**
- Delete: `BudgetSpend-0.1*.apk` except `BudgetSpend-0.17.0.apk`; `android/BudgetSpend-0.10.0.apk`, `android/BudgetSpend-0.11.0.apk`
- Modify: `.gitignore` (add `*.bundle`)
- Create: `README.md`, `LICENSE`

- [ ] **Step 1:** Delete the APKs above. Check: `ls *.apk android/*.apk` lists only `BudgetSpend-0.17.0.apk`.
- [ ] **Step 2:** Add `*.bundle` to `.gitignore`.
- [ ] **Step 3:** `LICENSE`: the standard MIT text, line `Copyright (c) 2026 BudgetSpend`.
- [ ] **Step 4:** `README.md`: what BudgetSpend is (personal Android budgeting app for BCA payments), the data flow `myBCA email → Gmail → Apps Script → your own Google Sheet ⇄ app`, build command `./gradlew :app:assembleDebug` in `android/`, pointer to `SETUP.md`, licence line "MIT; IBM Plex Sans is under the SIL Open Font License (`android/app/src/main/assets/licenses/`)". No personal details.

### Task 3: Fresh history

- [ ] **Step 1:** `git bundle create BudgetSpend-history.bundle --all`, then `git bundle verify BudgetSpend-history.bundle`. Expected: "is okay".
- [ ] **Step 2:** Delete `.git`; `git init -b main`; `git config user.name BudgetSpend`; `git config user.email noreply@localhost`.
- [ ] **Step 3:** `git add -A`; `git diff --cached --name-only`. Expected: no `.apk`, `.tsv`, `.bundle`, `local.properties`, `.superpowers/`, `.impeccable/`, `build/`.
- [ ] **Step 4:** `git grep --cached -nIE "<the Sheet ID prefix and the real payees, names and refs from the old test file>"` (the terms stay out of this file). Expected: no matches.
- [ ] **Step 5:** `git commit -m "BudgetSpend 0.17.0"`, then `git log --format="%an <%ae> %s"`. Expected: one line, `BudgetSpend <noreply@localhost> BudgetSpend 0.17.0`.
