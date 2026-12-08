# BudgetSpend UI Consistency Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Every BudgetSpend screen shares one header, one month meaning, one set of sizes and icons, and every tap lands on the exact item it names.

**Architecture:** Enforce the tokens that already exist in `ui/Theme.kt` (`LL`, `LLType`) and add shape/spacing tokens beside them. Source-scanning unit tests guard the rules so they can't drift back. Navigation gets a small `PlanTarget` passed from `App` to `PlanScreen`; Review moves from a tab to an overlay. The mockup changes first, then the app.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), JUnit 4 unit tests, Gradle. Mockup: Design-canvas `.dc.html` artboards published with `publish_files`.

**Spec:** `docs/superpowers/specs/2026-12-05-ui-consistency-design.md`

## Global Constraints

- Keep the current dark LocalLedger look: coral = the one main action, amber = needs attention. No new colours or fonts.
- Text uses only `LLType` styles: Lead 34, Title 28, Headline 22, CardTitle 17, Body 15, BodyStrong 15, Small 13, Caption 12, Micro 11.
- Corners use only `LLShape.Small` 8dp, `LLShape.Card` 16dp, `LLShape.Pill` (fully round). Gaps use only 4, 8, 12, 16, 24 dp.
- "Month" means pay period (`Periods.key` / `Tx.period`) on every screen.
- Bottom bar has four tabs: Home, Plan, Reports, Transactions.
- Tappable rows: at least 48dp tall, pressed feedback, chevron at the end. Information-only rows: no chevron, no ripple.
- No new features, and no change to what any number means.
- Release as version 0.9.0, versionCode 22. Package id stays `com.localledger.spending`.
- This folder is not a git repo: each task ends with a build-and-test check, not a commit.
- Build and test from `android/`: `./gradlew.bat testDebugUnitTest assembleDebug --console=plain -q`. The APK lands in `~/.localledger-build/app/outputs/apk/debug/app-debug.apk`.

## Review Focus

1. **A pay period that crosses a calendar month** (salary on 28 Nov): Reports, Transactions and Home show the same days for "Dec". Pinned by `trendSeriesGroupsByPeriod` and `calendarCellsFollowThePeriod` (Task 4).
2. **A period that starts mid-week**: the calendar's first cell is the period's first day, in the right weekday column, with nothing outside the period shown. Pinned by `calendarCellsFollowThePeriod` (Task 4).
3. **A notification after the Review tab is gone**: tapping it still opens Review, and Back returns to Home. Manual check in Task 5.
4. **A Home tap to a goal or bill that was renamed or deleted since**: Plan opens on the right tab with nothing highlighted, and doesn't crash. Manual check in Task 5.
5. **Android font size at 130%**: the header's month stepper wraps under the title instead of overlapping it. Manual check in Task 3.

---

### Task 1: Mockup

**Files:**
- Modify (scratchpad copies): the mockup files
- Publish: artifact `ffbff026-ef46-4e47-9506-2ed8a57572e2`, as `project/<Name>.dc.html`, mode `patch`

**Interfaces:**
- Produces: the look and the tap targets that Tasks 2–6 copy into the app.

- [ ] **Step 1:** Run `list_files` on the artifact. Compare each project file's sha256 with the local copy. If any differ, pull the live file first.
- [ ] **Step 2:** Bottom bar on every artboard that has one: remove the Review item, leaving Home, Plan, Reports, Transactions. Review stays reachable from Home's "To review" row and from the Transactions "To review" chip.
- [ ] **Step 3:** Main.dc.html taps:
  - The goal card links to `Plan.dc.html#goals:<goal>`.
  - The "bills set aside" line links to `Plan.dc.html#bills`.
  - Investment rows link to `Plan.dc.html#budget:<path>`.
  - The `{{perDay}}` chip becomes a plain `<div>` with no chevron.

  In Plan.dc.html's logic, read `location.hash` on load to choose the tab and highlight the item. If the canvas drops the hash, keep the links and say so in the hand-off message.
- [ ] **Step 4:** Headers on every artboard:
  - Title is 28px and bold.
  - The month stepper sits at the right of the title row.
  - "‹ Back" appears above the title only on Payday review, Settings and Add.
  - Main gets a "Home" title.
- [ ] **Step 5:** Sizes: snap every font-size to the nine LLType sizes and every border-radius to 8, 16 or 999px.
- [ ] **Step 6:** Replace ✓ and ○ text characters with the existing inline SVG check and circle icons.
- [ ] **Step 7:** Test the logic of each artboard you changed: `new Function('DCLogic', js + ';return Component')`, then `renderVals()`. Expected: no throw.
- [ ] **Step 8:** Publish the changed files with `publish_files` (mode `patch`, base_version = the live version), then send the mockup link.

### Task 2: Size, corner and spacing tokens

**Files:**
- Modify: `android/app/src/main/java/com/localledger/spending/ui/Theme.kt` (add tokens after `LLType`)
- Modify: every `ui/*.kt` file with a raw `fontSize = N.sp` or `RoundedCornerShape(N.dp)`
- Create: `android/app/src/test/java/com/localledger/spending/ui/UiTokensTest.kt`

**Interfaces:**
- Produces:
  - `object LLShape { val Small: Shape /*8dp*/; val Card: Shape /*16dp*/; val Pill: Shape /*RoundedCornerShape(50)*/ }`
  - `object LLSpace { val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 24.dp }`
- Test helper (file-private in UiTokensTest): `uiSources(): Map<String, String>`. It reads every `*.kt` under `src/main/java/com/localledger/spending/ui` (the Gradle unit-test working directory is the module dir) and maps file name to text.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun noRawFontSizesOutsideTheme() {
    val bad = uiSources().filterKeys { it != "Theme.kt" }
        .flatMap { (f, s) -> Regex("""fontSize\s*=\s*\d+(\.\d+)?\.sp""").findAll(s).map { "$f: ${it.value}" } }
    assertEquals(emptyList<String>(), bad)
}
@Test fun onlyTokenCornerRadii() {
    val bad = uiSources().filterKeys { it != "Theme.kt" }
        .flatMap { (f, s) -> Regex("""RoundedCornerShape\(\d+\.dp\)""").findAll(s).map { "$f: ${it.value}" } }
    assertEquals(emptyList<String>(), bad)
}
```

- [ ] **Step 2:** Run `./gradlew.bat testDebugUnitTest --tests "*UiTokensTest*" --console=plain -q`. Expected: FAIL, listing roughly 80 font sizes and about 50 radii.
- [ ] **Step 3:** Add `LLShape` and `LLSpace` to Theme.kt.
- [ ] **Step 4:** Replace each raw `fontSize` (with its weight) by the nearest `LLType` style: `style = LLType.X`, adding `.copy(fontWeight = …)` only where the weight must differ. Rounding guide:
  - 9 and 10 → Micro. For the Goals hex badge, widen the badge rather than shrinking the text.
  - 14 → Small, or Body in rows.
  - 16 → Body or BodyStrong.
  - 18 and 20 → CardTitle or Headline.
  - 24 and 26 → Headline or Lead.

  For the canvas `TextStyle(fontSize = 10.sp…)` in ReportsMore, use `LLType.Micro.copy(color = …)`.
- [ ] **Step 5:** Replace radii: 3–10 → `LLShape.Small`; 12, 16, 18, 20 → `LLShape.Card`; 999 → `LLShape.Pill`. `RoundedCornerShape(height.dp)` in `Bar` is not a literal and stays.
- [ ] **Step 6:** Snap padding and `spacedBy` values outside the set (2, 3, 6, 10, 14, 18, 20 dp) to the nearest `LLSpace` value. Hairlines (0.5–2dp borders and dividers) and component sizes (icon, ring, bar heights) are not gaps and stay.
- [ ] **Step 7:** Run the full build and test command. Expected: BUILD SUCCESSFUL, all tests pass.

### Task 3: One page header

**Files:**
- Modify: `ui/Components.kt` (add `ScreenHeader`; `Label` stays the section label)
- Modify: `ui/Home.kt`, `Plan.kt`, `Reports.kt`, `TransactionsScreen.kt`, `SettingsScreen.kt`, `MonthReviewScreen.kt`, `ReviewScreen.kt`, `AddScreen.kt`
- Modify test: `UiTokensTest.kt`

**Interfaces:**
- Consumes: `LLType.Title`, `LLSpace` (Task 2).
- Produces: `@Composable fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null)`. It draws an optional `BackButton("Back", onBack)` row, then the title with `trailing` at the right. Use `FlowRow` so the trailing content wraps under the title when it doesn't fit (Review Focus 5).

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun screensUseScreenHeader() {
    val bad = uiSources().filterKeys { it != "Components.kt" }.filterValues { Regex("""\bTitle\(""").containsMatchIn(it) }.keys
    assertEquals(emptySet<String>(), bad)
    assertTrue(!uiSources().getValue("Home.kt").contains("\"CATEGORY BUDGETS\""))
}
```

- [ ] **Step 2:** Run the UiTokensTest command. Expected: FAIL, listing the screen files.
- [ ] **Step 3:** Add `ScreenHeader`, and replace every screen's title row with it:
  - Home: `ScreenHeader("Home", trailing = { period picker })`. The existing `PeriodPicker` trigger moves into `trailing`.
  - Plan: `ScreenHeader("Plan", trailing = { MonthStepper })`.
  - Reports and Transactions: `ScreenHeader(..., trailing = { MonthStepper })`.
  - Payday review: `ScreenHeader("Payday review", onBack = onClose, trailing = { MonthStepper })`.
  - Settings and Add: `ScreenHeader(..., onBack = onClose)`.
  - Review: `ScreenHeader("Review", onBack = onClose)`. Review becomes an overlay in Task 5, so take `onClose: () -> Unit` now. Until then App passes `{ tab = Tab.Home }`.

  Home's hand-drawn "CATEGORY BUDGETS" `Text` becomes `Label(...)`.
- [ ] **Step 4:** Run the full build and test command. Expected: all pass.
- [ ] **Step 5 (manual, Review Focus 5):** On the phone, set Android font size to the largest step and open each tab. Expected: the month stepper wraps under the title and never overlaps it.

### Task 4: Pay period on every screen

**Files:**
- Modify: `data/Insights.kt` (`trendSeries`)
- Modify: `ui/Reports.kt` (Charts and Calendar), `ui/ReportsMore.kt` (Trends, movers, CashFlow), `ui/TransactionsScreen.kt`
- Test: `android/app/src/test/java/com/localledger/spending/data/InsightsTest.kt`, plus a new `android/app/src/test/java/com/localledger/spending/ui/CalendarCellsTest.kt`

**Interfaces:**
- Produces:
  - `fun trendSeries(txs: List<Tx>, gran: Gran, end: LocalDate, count: Int = 12, periodOf: (String) -> String = { it.take(7) }, keep: (Tx) -> Boolean): List<TrendBar>`. For `Gran.Month` it buckets by `periodOf(tx.day)`; each bar's key, label and name come from that key's `YearMonth`. Callers in the app pass `Periods::key`.
  - `internal fun calendarCells(range: ClosedRange<LocalDate>): List<LocalDate?>` in Reports.kt. It returns leading `null`s for the start's weekday (Monday first), then every date from start to end.

- [ ] **Step 1: Write the failing tests**

```kotlin
// InsightsTest
@Test fun trendSeriesGroupsByPeriod() {
    val txs = listOf(tx("2026-11-28 10:00", "x", 100, "Food"), tx("2026-12-03 10:00", "x", 50, "Food"))
    val periodOf = { d: String -> if (d >= "2026-11-28") "2026-12" else d.take(7) }
    val s = trendSeries(txs, Gran.Month, LocalDate.of(2026, 12, 10), 2, periodOf) { true }
    assertEquals(listOf(0L, 150L), s.map { it.amount })
}
// CalendarCellsTest
@Test fun calendarCellsFollowThePeriod() {
    val c = calendarCells(LocalDate.of(2026, 11, 28)..LocalDate.of(2026, 12, 27))   // 28 Nov 2026 is a Saturday
    assertEquals(5, c.takeWhile { it == null }.size)
    assertEquals(LocalDate.of(2026, 11, 28), c[5]); assertEquals(LocalDate.of(2026, 12, 27), c.last()); assertEquals(30 + 5, c.size)
}
```

- [ ] **Step 2:** Run `./gradlew.bat testDebugUnitTest --tests "*InsightsTest*" --tests "*CalendarCellsTest*" --console=plain -q`. Expected: FAIL. The new parameter and `calendarCells` don't exist yet.
- [ ] **Step 3:** Implement both.
- [ ] **Step 4:** Switch screens to periods:
  - Reports and Transactions use `months(state.txs)` and `latestMonth(state.txs)` (the default is byPeriod = true).
  - Every `it.month == month` filter in Reports.kt, ReportsMore.kt and TransactionsScreen.kt becomes `it.period == month`.
  - The Calendar grid uses `calendarCells(Periods.range(month))`, and its day labels use each cell's date.
  - The movers comparison (ReportsMore ~line 200) compares against the previous keys in `months(state.txs)`, not `minusMonths`.
  - Trends calls pass `periodOf = Periods::key`.
- [ ] **Step 5:** Run the full build and test command. Expected: all pass, including the existing `monthlySeriesAndSlope`.

### Task 5: Taps land on the exact thing; four tabs

**Files:**
- Create: `android/app/src/main/java/com/localledger/spending/ui/Nav.kt`
- Modify: `ui/App.kt`, `ui/Plan.kt` (move `PlanTab` out, accept a target), `ui/Home.kt`, `ui/HomeEnvelopes.kt`, `ui/TransactionsScreen.kt`, `ui/ReviewScreen.kt`
- Test: `android/app/src/test/java/com/localledger/spending/ui/NavTest.kt`

**Interfaces:**
- Consumes: `ScreenHeader` (Task 3).
- Produces (Nav.kt):
  - `enum class PlanTab { Budget, Bills, Goals }`
  - `data class PlanTarget(val tab: PlanTab, val goal: String? = null, val bill: String? = null, val category: String? = null)`
- `Tab` becomes `Home, Plan, Reports, Transactions`. `Overlay` gains `Review`.
- New signatures:
  - `PlanScreen(state, vm, target: PlanTarget?, onTargetUsed: () -> Unit, onMonthReview, onAdd)`
  - `HomeScreen(..., onReview: () -> Unit, onPlan: (PlanTarget) -> Unit, ...)`
  - `TransactionsScreen(state, vm, onPlan: (PlanTarget) -> Unit, onReview: () -> Unit)`
  - `ReviewScreen(state, vm, onClose: () -> Unit)`

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun fourTabs() = assertEquals(listOf("Home", "Plan", "Reports", "Transactions"), Tab.entries.map { it.label })
@Test fun planTargetDefaults() = assertEquals(PlanTarget(PlanTab.Goals, goal = "Car"), PlanTarget(PlanTab.Goals, "Car"))
```

- [ ] **Step 2:** Run `./gradlew.bat testDebugUnitTest --tests "*NavTest*" --console=plain -q`. Expected: FAIL to compile, because `PlanTarget` doesn't exist yet.
- [ ] **Step 3:** Wire App.kt:
  - `var planTarget by remember { mutableStateOf<PlanTarget?>(null) }`.
  - `onPlan = { planTarget = it; tab = Tab.Plan }`.
  - Opening Review sets `overlay = Overlay.Review`. That includes the `openReview` notification path, which sets `overlay = Overlay.Review` instead of `tab = Tab.Review`.
  - The Review overlay slides in from the right like Settings.
  - The bottom bar drops the Review badge.
- [ ] **Step 4:** Make Plan use the target. When `target` changes, set `tab = target.tab` and then call `onTargetUsed()`.
  - Goals: scroll that goal's card into view with `BringIntoViewRequester`, and give it a 1dp `LL.Text2` border for 1.5s.
  - Bills with `bill`: set `editingBill` to the matching bill.
  - Budget with `category`: expand its root and bring that row into view.
  - If the name matches nothing, show the tab with no highlight (Review Focus 4).
- [ ] **Step 5:** Wire the Home taps:
  - Goal card → `onPlan(PlanTarget(PlanTab.Goals, goal = ms.goal.name))`.
  - "bills still to pay is set aside" line → `onPlan(PlanTarget(PlanTab.Bills))`.
  - SavingsCard `onRow = { p -> onPlan(PlanTarget(PlanTab.Budget, category = p)) }`.
  - "Add budget" → `onPlan(PlanTarget(PlanTab.Budget))`.
  - The bar column's "Open budgets" tap → `PlanTarget(PlanTab.Budget)`.
  - The `/day` chip loses `clickable` and its chevron.
- [ ] **Step 6:** Transactions:
  - Each waiting-bill row → `onPlan(PlanTarget(PlanTab.Bills, bill = it.bill.name))`.
  - With the "To review" chip selected, show a "Review all" row at the top that calls `onReview`.
- [ ] **Step 7:** Run the full build and test command. Expected: all pass.
- [ ] **Step 8 (manual, Review Focus 3 and 4):** Install the debug APK.
  - Tap a "to review" notification. Expected: Review opens, and Back returns to Home.
  - Rename a goal in the sheet, refresh, then tap Home's goal card. Expected: Goals opens with no crash.

### Task 6: Icons, rows and empty states

**Files:**
- Modify: `ui/Components.kt` (add `EmptyState`; give `LinkRow` its pressed state and chevron), `MonthReviewScreen.kt`, `Plan.kt`, `ReviewScreen.kt`, `HomeEnvelopes.kt`, and screens that print their own empty text
- Modify test: `UiTokensTest.kt`

**Interfaces:**
- Produces: `@Composable fun EmptyState(title: String, body: String? = null)`. It is a card with `CardTitle` and a Caption line. `NotLoaded` uses it, and so does every "No transactions in your sheet yet." line.

- [ ] **Step 1: Write the failing test**

```kotlin
@Test fun noGlyphIconsOrAdHocEmptyText() {
    val glyphs = uiSources().flatMap { (f, s) -> listOf("✓", "○").filter { it in s }.map { "$f: $it" } }
    assertEquals(emptyList<String>(), glyphs)
    val empty = uiSources().filterKeys { it != "Components.kt" }.filterValues { "No transactions in your sheet yet" in it }.keys
    assertEquals(emptySet<String>(), empty)
}
```

- [ ] **Step 2:** Run the UiTokensTest command. Expected: FAIL, listing the five files that use glyphs and the files with their own empty text.
- [ ] **Step 3:** Replace the glyphs:
  - MonthReview task ticks → `Glyph(LLIcons.Check, LL.Pos)` or an empty `LL.Muted` circle icon. Add `LLIcons.Circle` in Components' stroke style.
  - The " ✓" suffixes (MonthReview title, HomeEnvelopes strip) → a trailing `Glyph(LLIcons.Check, LL.Pos, 16)` beside the text. The strip may take an optional icon per fact.
  - Goals "✓" badge → `LLIcons.Check`.
  - ReviewScreen "✓ Saved as" → a Check glyph plus the text.
  - `LinkRow`'s `badge == "✓"` branch → a `done: Boolean` parameter.
- [ ] **Step 4:** Rows. Every row with `clickable` gets `heightIn(min = 48.dp)` and a trailing `Glyph(LLIcons.ChevronRight, LL.Muted, 16)`, unless it already ends in an amount or switch. Rows without an action lose `clickable`.
- [ ] **Step 5:** Add `EmptyState` and move `NotLoaded` and the empty-text lines onto it.
- [ ] **Step 6:** Run the full build and test command. Expected: all pass.

### Task 7: Release 0.9.0

**Files:**
- Modify: `android/app/build.gradle.kts` (versionCode 22, versionName "0.9.0")
- Create: `BudgetSpend-0.9.0.apk` in the project root. Delete `BudgetSpend-0.8.0.apk` and the leftover `BudgetSpend-0.7.4.apk`.

- [ ] **Step 1:** Bump the version.
- [ ] **Step 2:** Run the full build and test command. Expected: BUILD SUCCESSFUL, all tests pass.
- [ ] **Step 3:** Copy the APK to `BudgetSpend-0.9.0.apk`, delete the older APKs, and send the new one with SendUserFile (display "attach").
