# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
Today: the owner, on their Android phone, managing their own money paid through BCA (Indonesian bank, amounts in rupiah).
Planned: the owner intends to share the app with other people later, so screens must make sense to someone who did not build it (no private shorthand, every budgeting term explained where it appears). Who those people are is not yet decided.

## Product Purpose
A personal budgeting app built around the pay period ("month" runs payday to payday). Its main job, confirmed by the owner, is **planning the month**: setting category budgets, bills, savings goals and investing each payday, then checking that spending stays inside that plan. Day-to-day it also answers "how much can I still spend?" and lets the owner sort new BCA payments into categories.

## Positioning
Payments arrive without manual entry: myBCA emails → Gmail → Apps Script → the owner's own Google Sheet ⇄ the app. The sheet is the single source of truth and stays the owner's property; the app keeps no transaction data of its own. Budgets work as envelopes that refill on payday and carry leftovers over; unpaid bills are held back so money is not spent twice; investing at least 30% of salary is a standing rule.

## Operating Context
- Moments of use (from the 2026-12-06 spec): quick check (seconds), sorting a payment after a BCA notification, and the payday review (a few minutes, once a month). The owner now ranks payday planning as the main job.
- Screens today: Home, Plan (Budget / Goals / Bills), Review (sorting queue), Reports, Transactions, Add transaction, Month review, Settings, Welcome/setup, app lock.
- Delivery: debug-signed APK copied to the project root as `BudgetSpend-<version>.apk`; the owner side-loads it.
- Design workflow the owner set: every change is shown and commented on in the Home mockup canvas first; app code changes only when the owner says "update the app".

## Capabilities and Constraints
- Kotlin + Jetpack Compose, Material 3, single activity; `ui/` holds all screens; `data/`, `work/` and `AppViewModel` behaviour must not change for a visual revamp.
- Google Sheets API via Google sign-in; Testing-mode OAuth (re-sign-in every 7 days).
- Currency rupiah, tabular figures; amounts can be hidden (privacy toggle).
- Dark theme only so far; light theme not decided.
- Undecided: who the future shared users are; whether sharing means each person brings their own sheet.

## Brand Commitments
- Name: BudgetSpend (package `com.localledger.spending`, origin "LocalLedger"). Existing b/s mark in `res/drawable/ic_mark`.
- Coral is the one main action; amber means "needs attention"; overspending is framed as "cover it from another budget", never as a red failure (from the free-to-spend spec).

## Evidence on Hand
- Specs and plans in `docs/superpowers/` (free-to-spend, UI consistency, 2026-12-06 revamp).
- Prior impeccable critique (27/40, 2026-12-06) and audits in `.impeccable/`.
- History: a whole-app "Quiet Dark" revamp shipped as 0.11.0–0.12.0 and was rolled back to the 0.10.7 UI (0.12.1); 0.13.0 then shipped the Home changes agreed in the mockup canvas. Treat Quiet Dark as a tried-and-rejected direction.
- No users other than the owner, no testimonials, no store listing.

## Product Principles
1. Plan first: the payday plan is the spine; every screen shows spending against that plan.
2. Answer, then detail: lead with the one figure that answers the screen's question; breakdowns on tap.
3. No shame: running short is a choice of where money comes from, not an error.
4. Explain in place: every budgeting term is understandable by someone new, right where it appears.
5. The sheet is theirs: the app reads and writes the user's sheet and never hides or holds data elsewhere.
