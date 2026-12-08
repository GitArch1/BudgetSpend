# Free to spend, envelopes and pots: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace Home's "left in budget" with a salary-to-salary **free to spend** number built from self-refilling
category envelopes, real savings pots, and a 30% investing floor/ceiling, plus a "Can I afford this?" check.

**Architecture:** All new logic is pure Kotlin in `data/` (period calendar, envelopes, guardrails), unit-tested with
JUnit, computed from the transactions and `PlanData` the app already loads from the sheet. UI changes are in the
existing Compose screens (Home, Month review, Plan, Review). Storage stays the append-only sheet tabs; only the
Allocations tab gains column E "From", and Budgets is read with its existing Updated column.

**Tech Stack:** Kotlin, Jetpack Compose, JUnit 4.13, Gradle (Java 17), Google Sheets REST via `SheetsApi`.

**Spec:** `docs/superpowers/specs/2026-12-04-free-to-spend-design.md` (read it with this plan).

All paths below are relative to `android/app/src/` unless they start with `android/` or `docs/`.
`main` = `main/java/com/localledger/spending`, `test` = `test/java/com/localledger/spending`.

## Global Constraints

- Not a git repository: skip every "Commit" step (or `git init` first if the owner asks).
- Build with the existing setup: from `android/`, `./gradlew.bat testDebugUnitTest` and `./gradlew.bat assembleDebug`
  (Java 17 is already set in `gradle.properties`; output goes to `~/.localledger-build`).
- Keep `applicationId` `com.localledger.spending` and the package names (installs as an update, keeps sign-in).
- No new dependencies.
- Sheet tabs stay append-only, last row wins. Only storage change: Allocations column E "From".
- Carry-over chain starts at period key `2027-01` (`ENVELOPES_START`); earlier periods carry nothing in.
- Investing target: 30% of Salary-category income in the period.
- Overspending copy is never a failure banner; it says "Cover from…".
- No investment/savings product advice anywhere in copy.
- Reports tab keeps calendar months.
- Ship as version `0.8.0`, `versionCode = 21`, file `BudgetSpend-0.8.0.apk` in the project root.

## Review Focus

1. **Sheet timestamps in another locale.** Budgets "Updated" and Allocations "Saved" come back as the sheet's
   formatted string (`dateTimeRenderOption=FORMATTED_STRING`), e.g. `12/4/2026 23:00:00`, not always
   `2026-12-04 23:00:00`. Unparseable stamps must not crash; treat them as "before every period". Test in Task 3.
2. **Salary arrives early or twice.** A salary on the 19th (bank holiday) or a second Salary row (bonus labelled
   Salary) in the same month must not create two periods in one month. Test in Task 1.
3. **No Salary category used at all** (old data, or salary still unreviewed): periods fall back to the 25th and the
   30% card hides instead of showing "0% of Rp 0". Test in Tasks 1 and 5.
4. **Deleting or renaming a goal** that has `Savings/<name>` transactions: the pot balance follows the category, so a
   renamed goal with a renamed category keeps its balance; a deleted goal's transactions just stop counting.
   Test in Task 2.
5. **A move bigger than the envelope's leftover**, or from an empty pot: allowed (it can go negative), never throws,
   and shows the negative as "Cover from…". Test in Task 4.

---

### Task 1: Salary-to-salary periods

**Files:**
- Create: `main/data/Periods.kt`
- Modify: `main/data/Model.kt` (add `Tx.period`)
- Modify: `main/AppViewModel.kt` (set `Periods.starts` after each `api.load()`)
- Test: `test/data/PeriodsTest.kt`

**Interfaces:**
- Produces:
  - `fun periodStarts(txs: List<Tx>, today: LocalDate): List<LocalDate>` — sorted, one per calendar month from the
    month of the earliest transaction to today's month.
  - `fun periodKeyOf(day: LocalDate, starts: List<LocalDate>): String` — `"yyyy-MM"` = month **after** the latest
    start ≤ day; if no start ≤ day, the month after `day`'s month when day-of-month ≥ 25, else `day`'s month.
  - `fun periodRange(key: String, starts: List<LocalDate>): ClosedRange<LocalDate>` — start to (next start − 1 day);
    the next start, if not known yet, is the 25th of the key's month.
  - `object Periods { var starts: List<LocalDate> }` (default empty) and `fun Periods.key(day: String): String`
    (parses `"yyyy-MM-dd"`, falls back to `day.take(7)` on bad input).
  - `val Tx.period: String get() = Periods.key(day)` (new property on `Tx`; `Tx.month` stays calendar).
  - `const val ENVELOPES_START = "2027-01"`.

Rule for one calendar month M: start = the **earliest** Salary-root income `Tx` dated M-20 … end of M; else, if
`today ≥ M-26`, M-25; else no start for M (period not begun).

- [ ] **Step 1: Write the failing tests** in `PeriodsTest`:
  - `salaryOn24thStartsJanuaryPeriod`: Salary 2026-12-24 → `periodKeyOf(2026-12-24) == "2027-01"`,
    `periodKeyOf(2026-12-23) == "2026-12"`.
  - `noSalaryBy26thFallsBackTo25th`: no Salary in Dec, today 2026-12-26 → start 2026-12-25; today 2026-12-25 → no Dec
    start, `periodKeyOf(2026-12-25) == "2026-12"`.
  - `earlySalaryBefore20thIsIgnored`: Salary 2026-12-19 only, today 2027-01-02 → Dec start is 2026-12-25.
  - `secondSalarySameMonthMakesOnePeriod`: Salary 12-24 and 12-29 → exactly one start in Dec (12-24).
  - `noSalaryAtAll`: only spending rows Oct–Dec, today 2026-12-30 → starts are 10-25, 11-25, 12-25.
  - `rangeEndsDayBeforeNextStart`: starts 11-25, 12-24 → `periodRange("2026-12") == 2026-11-25..2026-12-23`;
    `periodRange("2027-01")` ends 2027-01-24.
- [ ] **Step 2: Run** `./gradlew.bat testDebugUnitTest --tests "*PeriodsTest*"` → FAIL (unresolved references).
- [ ] **Step 3: Implement** `Periods.kt` and `Tx.period` as above. In `AppViewModel.write`, right after
  `api.load()` returns data `d`, set `Periods.starts = periodStarts(d.txs, LocalDate.now())` before updating state.
- [ ] **Step 4: Run** the same command → PASS; then full `testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** (skipped, see constraints).

### Task 2: Savings pots on real transfers

**Files:**
- Modify: `main/data/Model.kt` (`NOT_SPENDING`, income totals, `goalSaved` → `potBalance`)
- Modify: `main/data/Insights.kt` (`goalDepositsByMonth`, `goalStreak`, `nextMilestone`, `goalSetAside`)
- Modify: callers in `main/ui/Home.kt`, `main/ui/Plan.kt`, `main/ui/MonthReviewScreen.kt`, `main/AppViewModel.kt`
  (`replaceGoal` no longer carries allocations; it renames `Savings/<old>` via the existing `renameCategory` when the
  name changes)
- Modify: `main/ui/ReviewScreen.kt:126` (income rows may also pick `Savings/…` paths)
- Modify: `main/ui/CategoryIcons.kt` (`"Savings" to` a piggy/wallet-style icon already in the set)
- Test: `test/data/PotsTest.kt`, update `test/data/InsightsTest.kt` / `ModelTest.kt` where signatures changed

**Interfaces:**
- Consumes: `Tx.period` (Task 1).
- Produces:
  - `const val SAVINGS = "Savings"`; `NOT_SPENDING = setOf("Investment", "Transfer to People", "Savings")`.
  - `fun potPath(goal: String) = "Savings/$goal"`.
  - `fun potBalance(goal: Goal, txs: List<Tx>): Long` = `goal.base` + non-income `Tx` in `potPath` (and below)
    − income-type `Tx` in `potPath` (and below).
  - `val Tx.isMoneyBack: Boolean` = `isIncome && root == SAVINGS`; `summarizeRows` income excludes it.
  - Changed signatures (add `txs`): `goalDepositsByMonth(plan, txs)` keyed by `Tx.period`,
    `goalStreak(plan, txs, today, goal)`, `nextMilestone(plan, txs)`, `goalSetAside(plan, txs, today)`.
  - `const val EMERGENCY = "Emergency"`.

- [ ] **Step 1: Write failing tests** in `PotsTest`:
  - `potBalanceIsBasePlusOutMinusBack`: goal Trip base 1M; out `Savings/Trip` 2M; money-back income `Savings/Trip`
    500k → 2.5M.
  - `moneyBackIsNotIncome`: Salary 10M + money-back 500k → `summarize(...).income == 10_000_000`.
  - `savingsIsNotSpending`: `Savings/Trip` 2M transfer → `isSpending == false`, not in `byCategory`.
  - `streakCountsRealTransfers`: `Savings/Trip` transfers in periods 2026-11 and 2026-12 → streak 2.
  - `deletedGoalTransactionsDontCount`: transactions in `Savings/Old` with no goal `Old` → no milestone for it.
  - `renamedGoalKeepsBalance`: goal renamed Trip → Bali with its rows recategorized to `Savings/Bali` →
    `potBalance(Bali) ==` the old Trip balance.
- [ ] **Step 2: Run** `--tests "*PotsTest*"` → FAIL.
- [ ] **Step 3: Implement** the interfaces; replace every `goalSaved(` caller with `potBalance(goal, state.txs)` and
  pass `state.txs` to the changed Insights functions.
- [ ] **Step 4: Run** full `testDebugUnitTest` → PASS.
- [ ] **Step 5: Commit** (skipped).

### Task 3: Sheet storage: budget history and moves

**Files:**
- Modify: `main/data/Model.kt` (`Allocation`, `PlanData`, new `BudgetEntry`)
- Modify: `main/data/SheetsApi.kt` (`load` ranges `Budgets!A2:C` and `Allocations!A2:E`; header E1 "From" in
  `ensureTabs`; new `saveMove`)
- Modify: `main/AppViewModel.kt` (`fun saveMove(m: Allocation)`)
- Test: `test/data/StorageTest.kt`

**Interfaces:**
- Produces:
  - `data class Allocation(val month: String, val dest: String, val amount: Long, val from: String = "", val saved: String = "")`
  - `data class BudgetEntry(val path: String, val amount: Long, val updated: LocalDateTime?)`;
    `PlanData.budgetLog: List<BudgetEntry>` (all rows in sheet order; `budgets` stays as today).
  - `fun parseStamp(s: String): LocalDateTime?` — accepts `yyyy-MM-dd HH:mm:ss`, `M/d/yyyy H:mm:ss`,
    `d/M/yyyy H:mm:ss`, `yyyy-MM-dd`; null otherwise.
  - `fun budgetsAt(plan: PlanData, end: LocalDate): Map<String, Long>` — last entry per path with
    `updated` on/before `end`; null-stamp entries count as earliest; zero/negative amounts drop the path.
  - `fun parseAllocations(rows: List<List<String>>): List<Allocation>` (pure, used by `load`): rows with column E
    non-blank are **moves**, all kept (amount may be any non-zero); rows with E blank keep today's "latest save per
    month" rule and `amount > 0`.
  - Move endpoints: an envelope path, `"pot:<goal>"`, or `"Investment"`. `fun potOf(endpoint: String): String?`.
  - `SheetsApi.saveMove(m: Allocation)` appends `[month, dest, amount, now(), from]`.

- [ ] **Step 1: Write failing tests** in `StorageTest`:
  - `budgetChangeAppliesFromItsDate`: Food 2M updated 2026-11-01, Food 3M updated 2026-12-30 →
    `budgetsAt(end=2026-12-23)["Food"] == 2M`, `budgetsAt(end=2027-01-24)["Food"] == 3M`.
  - `unparseableStampCountsAsEarliest`: Food 1M stamp `"garbage"`, Food 2M stamp `2026-11-01 00:00:00` →
    2M at 2026-12-23; no exception.
  - `localeStampParses`: `parseStamp("12/4/2026 23:00:00") == 2026-12-04T23:00`.
  - `movesAreAllKept`: two move rows same month (E = "Food") + one older-save plain row + one newer-save plain row →
    both moves and only the newer plain row.
  - `reverseMoveIsNegativeAllowed`: move row amount −600000 is kept.
- [ ] **Step 2: Run** `--tests "*StorageTest*"` → FAIL.
- [ ] **Step 3: Implement** the interfaces and wire `load` through `parseAllocations` and the Budgets C column.
- [ ] **Step 4: Run** full tests → PASS.
- [ ] **Step 5: Commit** (skipped).

### Task 4: Envelopes and free to spend

**Files:**
- Create: `main/data/Envelopes.kt`
- Modify: `main/data/Insights.kt` (`waitingBills` becomes period-aware)
- Test: `test/data/EnvelopesTest.kt`; update `InsightsTest` bill tests to the new signature

**Interfaces:**
- Consumes: `periodRange`, `Periods`, `Tx.period`, `ENVELOPES_START` (T1); `budgetsAt`, `Allocation.from`,
  `potOf` (T3); `NOT_SPENDING` (T2).
- Produces:
  - `fun waitingBills(txs: List<Tx>, bills: List<Bill>, today: LocalDate, range: ClosedRange<LocalDate>): List<WaitingBill>`
    — due date = the date in `range` whose day-of-month is `bill.day` (clamped to month length); same matching rule
    as today.
  - `data class Envelope(val category: String, val budget: Long, val carriedIn: Long, val movesIn: Long, val movesOut: Long, val spent: Long, val billsAside: Long) { val available: Long get() = budget + carriedIn + movesIn - movesOut - spent - billsAside }`
  - `fun envelopes(txs: List<Tx>, plan: PlanData, key: String, today: LocalDate): List<Envelope>` — top-level
    spending categories with a budget in `budgetsAt(plan, periodRange(key).endInclusive)`; `carriedIn` =
    previous key's `available` when `key > ENVELOPES_START`, else 0; `billsAside` only when `today` is inside the
    period; moves count where the envelope is `from`/`dest` and `Allocation.month == key`.
  - `fun freeToSpend(envs: List<Envelope>): Long` = sum of `available`.
  - `fun unbudgetedSpent(txs: List<Tx>, envs: List<Envelope>, key: String): List<Tx>` — period spending whose root is
    blank or has no envelope.

- [ ] **Step 1: Write failing tests** in `EnvelopesTest` (fix `Periods.starts` in each test):
  - `leftoverCarriesIntoNextPeriod`: Food 2M budget, 1.4M spent in `2027-01` → `2027-02` Food `carriedIn == 600k`.
  - `noCarryBeforeStart`: same spending in `2026-12` → `2027-01` `carriedIn == 0`.
  - `overspendCarriesNegative`: Shopping 500k, spent 800k in `2027-01` → `2027-02` carriedIn −300k.
  - `moveOutLowersEnvelopeImmediately`: move Food → `pot:Trip` 600k in `2027-01` → Food available drops 600k.
  - `moveBiggerThanLeftoverGoesNegative`: move 5M out of a 2M Food → available −3M, no exception.
  - `billDueInPeriodIsSetAside`: bill day 5, Transport, period 2026-12-24..2027-01-24, today 2026-12-28, no payment
    → Transport `billsAside == amount` (paid on 2026-12-04 must **not** count as paid).
  - `unbudgetedIsFlaggedNotSubtracted`: Food budget only; 450k in Gadgets and 50k uncategorized →
    `freeToSpend` ignores them, `unbudgetedSpent` sums to 500k.
- [ ] **Step 2: Run** `--tests "*EnvelopesTest*"` → FAIL.
- [ ] **Step 3: Implement** `Envelopes.kt` and the new `waitingBills`; update its Home caller to pass the current
  period's range.
- [ ] **Step 4: Run** full tests → PASS.
- [ ] **Step 5: Commit** (skipped).

### Task 5: Guardrails: transfers to-do, 30%, payday check, affordability

**Files:**
- Create: `main/data/Guardrails.kt`
- Test: `test/data/GuardrailsTest.kt`

**Interfaces:**
- Consumes: T1–T4.
- Produces:
  - `data class Transfer(val move: Allocation, val done: Boolean)`;
    `fun transfers(txs: List<Tx>, plan: PlanData, key: String): List<Transfer>` — moves in `key` whose dest or from is
    a pot or `Investment`. Into pot/Investment: done when a non-income `Tx` in that category (pot →
    `potPath`), `amount ≥ move.amount`, dated on/after `parseStamp(move.saved)` and in period `key`. From a pot: same
    with a money-back `Tx`. Each `Tx` satisfies at most one move.
  - `data class InvestStatus(val salary: Long, val invested: Long) { val percent: Int }`;
    `fun investStatus(txs: List<Tx>, key: String): InvestStatus` — salary = Salary-root income in `key`, else in the
    previous key; invested = `Investment`-root non-income `Tx` in `key`.
  - `sealed interface Nudge { data class Floor(val more: Long); data class Ceiling(val emergencyPercent: Int) }`;
    `fun nudge(status: InvestStatus, emergency: Goal?, txs: List<Tx>, today: LocalDate, range: ClosedRange<LocalDate>): Nudge?`
    — null when `salary == 0`; Floor when ≤ 7 days to `range.endInclusive` and percent < 30
    (`more = salary*30/100 − invested`); Ceiling when percent ≥ 30 and Emergency balance < target.
  - `fun unassigned(salary: Long, plan: PlanData, txs: List<Tx>, today: LocalDate, budgets: Map<String, Long>): Long`
    = salary − salary*30/100 − `goalSetAside(...)` sum − spending budgets total.
  - `sealed interface Verdict { FitsEnvelope(cat); FitsFree(moveFrom: String, amount: Long); FromPot(pot: String); DipsEmergency(percentAfter: Int); NotThisPeriod(short: Long, nextPayday: LocalDate) }`;
    `fun afford(amount: Long, category: String?, envs: List<Envelope>, pot: String?, plan: PlanData, txs: List<Tx>, nextPayday: LocalDate): Verdict`
    — first match in the spec's order; `pot` is the pot the owner picked (null = none).

- [ ] **Step 1: Write failing tests** in `GuardrailsTest`:
  - `transferMarkedDoneByMatchingTx`, `transferBeforeMoveDoesNotCount`, `oneTxSatisfiesOneMove`.
  - `floorInLastWeekOnly`: salary 10M, invested 2M, 8 days left → null; 7 days left → `Floor(1_000_000)`.
  - `ceilingWhenEmergencyShort`: invested 3.5M of 10M, Emergency 6M of 10M → `Ceiling(60)`; Emergency full → null.
  - `noSalaryHidesNudge`: salary 0 → null.
  - `unassignedNegativeWhenBudgetsTooBig`: salary 10M, budgets 8M → −1M (no goals).
  - `affordOrder`: fits Food envelope → `FitsEnvelope`; too big for Food but fits total → `FitsFree` naming the
    envelope with most leftover; too big for both with pot Trip covering → `FromPot("Trip")`; else Emergency →
    `DipsEmergency`; else `NotThisPeriod`.
- [ ] **Step 2: Run** `--tests "*GuardrailsTest*"` → FAIL.
- [ ] **Step 3: Implement** `Guardrails.kt`.
- [ ] **Step 4: Run** full tests → PASS.
- [ ] **Step 5: Commit** (skipped).

### Task 6: Period-based views

**Files:**
- Modify: `main/data/Model.kt` (`summarize`, `spentIn`, `movedIn`, `changeVsLastMonth`, `monthReview`, `months`,
  `latestMonth` gain `byPeriod: Boolean = true`; `byPeriod` filters on `Tx.period` instead of `Tx.month`)
- Modify: `main/ui/Reports.kt`, `main/ui/ReportsMore.kt`, `main/ui/TransactionsScreen.kt` (pass `byPeriod = false`)
- Modify: `main/ui/Home.kt` month label/stepper: a period key shows as its month name ("January"), with the date
  range ("24 Dec – 24 Jan") as muted subtitle
- Test: `test/data/ModelTest.kt`

**Interfaces:**
- Consumes: `Tx.period`, `periodRange` (T1).
- Produces: the `byPeriod` parameter on the functions listed.

- [ ] **Step 1: Write failing tests**: `summarizeByPeriodUsesSalaryCycle` (Dec 26 spend counts in `2027-01` with
  starts set; with `byPeriod = false` it counts in `2026-12`); `changeVsLastMonth` same-days comparison counts days
  since period start.
- [ ] **Step 2: Run** `--tests "*ModelTest*"` → FAIL.
- [ ] **Step 3: Implement**; check every Reports/Transactions call site passes `byPeriod = false`.
- [ ] **Step 4: Run** full tests → PASS.
- [ ] **Step 5: Commit** (skipped).

### Task 7: Home: free to spend

**Files:**
- Modify: `main/ui/Home.kt`
- Create: `main/ui/AffordSheet.kt`

**Interfaces:**
- Consumes: `envelopes`, `freeToSpend`, `unbudgetedSpent` (T4); `transfers`, `investStatus`, `nudge`, `afford` (T5).

Non-range mode only (custom date range keeps today's behaviour). Copy is fixed by the spec:

- Hero: label "Free to spend", value `rupiah(freeToSpend)`; keep the "Rp X/day for Nd" chip using days left in the
  period.
- Facts row (existing `Strip`): "Invested 32% ✓" (✓ only at ≥ 30%; hidden when salary is 0), "Emergency 60% full"
  (only when a goal named Emergency exists), "1 transfer to make" (open `transfers`, tap → Month review).
- Flag under the hero when `unbudgetedSpent` is non-empty: "Rp 450k spent outside your budgets this period"; tap →
  Transactions filtered to those rows (uncategorized ones → Review tab).
- Nudge card: Floor → "Rp X more to reach 30% this period."; Ceiling → "You've hit 30%. Emergency is 60% full; the
  next extra rupiah should go there."
- Payday card in the first 7 days of a period: "New period started. Review last period's envelopes" → Month review
  for the previous key.
- Category list rows show `available` per envelope; a negative one says "Cover from…" (opens Task 8's move sheet
  with that envelope as destination) instead of "Over by".
- "Can I afford this?" button → `AffordSheet`: amount field (existing thousands formatter), optional category picker
  (spending categories), optional pot picker; shows the `Verdict` as one plain sentence, e.g. "Fits in Food: Rp 300k
  left after.", "Fits if you move Rp 200k from Transport.", "Covered by your Trip pot.", "Would take Emergency to 45%
  full.", "Not this period: Rp 400k short. Next payday ~24 Jan." Records nothing.

- [ ] **Step 1: Implement** the above.
- [ ] **Step 2: Build** `./gradlew.bat assembleDebug` → BUILD SUCCESSFUL; full tests → PASS.
- [ ] **Step 3: Commit** (skipped).

### Task 8: Month review as payday screen, moves and covering

**Files:**
- Modify: `main/ui/MonthReviewScreen.kt`
- Create: `main/ui/MoveSheet.kt`
- Modify: `main/ui/App.kt` (Month review overlay accepts a period key and an optional "cover" target)

**Interfaces:**
- Consumes: `envelopes`, `transfers`, `investStatus`, `potBalance`, `vm.saveMove` (T2–T5).
- Produces: `@Composable fun MoveSheet(state: UiState, vm: AppViewModel, key: String, from: String?, to: String?, onDismiss: () -> Unit)`
  — pick the other endpoint (envelopes with leftover, pots, Investment), amount defaulting to the leftover or the
  shortfall; saves via `vm.saveMove(Allocation(key, dest, amount, from))`. When dest is Investment and the Ceiling
  nudge applies, show its sentence above the Save button.

Screen layout, top to bottom: the 30% result for the period; negative envelopes first, each with "Cover from…"
(`MoveSheet` with `to` = envelope); positive envelopes with **Keep** (does nothing, leftover carries), **→ pot**,
**→ Investment**, **→ envelope** (`MoveSheet` with `from` = envelope); open transfers as a checklist ("Transfer Rp
600k to your savings place" / "Transfer Rp X back from your savings place", ticked when done). Old allocation
editing (goals + Carry over) is removed from this screen; old rows stay readable in the sheet.

- [ ] **Step 1: Implement** the above.
- [ ] **Step 2: Build** → BUILD SUCCESSFUL; full tests → PASS.
- [ ] **Step 3: Commit** (skipped).

### Task 9: Plan payday check and release

**Files:**
- Modify: `main/ui/Plan.kt` (Budget tab header)
- Modify: `android/app/build.gradle.kts` (`versionCode = 21`, `versionName = "0.8.0"`)
- Copy: `~/.localledger-build\app\outputs\apk\debug\app-debug.apk` → `BudgetSpend-0.8.0.apk` (project root)

- [ ] **Step 1:** In Plan's Budget tab, show the payday plan line using `unassigned(...)` with the current
  `investStatus(...).salary`: positive → "Rp X of your salary isn't budgeted yet"; negative → "Your budgets need Rp X
  more than your salary allows after investing" (also shown on Home under the hero when negative); hidden when
  salary is 0.
- [ ] **Step 2:** Bump version, run full tests → PASS, `assembleDebug` → BUILD SUCCESSFUL, copy the APK.
- [ ] **Step 3: Commit** (skipped).
