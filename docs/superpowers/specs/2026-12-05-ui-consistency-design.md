# BudgetSpend: UI consistency pass (design)

## Why
The features are right. The app feels unprofessional because taps land on the wrong page and each screen
draws its headers, sizes and pickers its own way. Goal: every screen feels like the same app, and every tap
lands where you'd expect.

## Goals
- Taps open the exact place they name.
- One header, one month picker, one meaning of "month" on every screen.
- Every text size, corner and gap comes from a small fixed set.
- The same row, press, empty and loading behaviour everywhere.

## Non-goals
- No new features, no change to what any number means.
- No new colours, fonts or visual direction: the dark LocalLedger look (coral = main action, amber = attention) stays.

## Anti-goals (a failure even if it compiles)
- A tap that still opens a generic page instead of the item.
- Two screens showing different dates for the same month label.
- Raw `fontSize = N.sp` or one-off corner radii left in screen code.

## Approaches
- **Standardize in place (picked).** Keep today's look and enforce it. Cheapest, and keeps the family with the
  LocalLedger web app.
- Full restyle: new visual direction plus the fixes. Bigger and moves away from LocalLedger. Picked first, then dropped.
- Fix only the wrong-page taps: cheapest, but leaves the "not professional" feel.

## The design

### 1. Taps open the exact thing
Plan takes a start target (tab + optional item) instead of always opening on Budget.

| Tap (Home) | Opens |
|---|---|
| Goal milestone card | Plan › Goals, that goal open |
| "Rp X in bills still to pay is set aside" | Plan › Bills |
| Investment row (savings card) | Plan › Budget, scrolled to that category |
| "Add budget" | Plan › Budget (unchanged) |
| "Rp X/day for Nd" chip | Nothing: it's information, so no chevron and no tap |
| Waiting bill (Transactions card) | Plan › Bills, that bill's edit sheet |

Back from any of these returns to where you came from (Home), not to Plan's root.

### 2. One page header
A shared `ScreenHeader(title, back?, trailing?)`:
```
‹ Back                       (only on pages opened over a tab)
Plan                              ‹ Dec 2026 ›
[ Budget | Bills | Goals ]   (sub-tabs, when the page has them)
```
Home gets a title too. The month picker always sits at the header's right.

### 3. One month picker, one meaning
"Month" means your pay period on every screen (Home, Plan, Reports, Transactions, Payday review), because
budgets run payday to payday. One `MonthStepper` everywhere; Home's custom-dates option stays inside it.
*My call; correct me if Reports should keep calendar months.*

### 4. Fixed sets
- Text: only the `LLType` styles already in Theme.kt (Lead 34, Title 28, Headline 22, CardTitle 17, Body 15,
  BodyStrong 15, Small 13, Caption 12, Micro 11). About 80 raw `fontSize` uses get mapped onto these.
- Corners: `LLShape.Small 8`, `LLShape.Card 16`, `LLShape.Pill`. (Today: 11 different radii.)
- Gaps: 4, 8, 12, 16, 24.
- Section labels: the shared `Label()` everywhere (Home's hand-drawn "CATEGORY BUDGETS" goes).

### 5. Real icons
✓ / ○ text glyphs in Payday review and the Goals badges become icons from `LLIcons`.

### 6. Four bottom tabs
Home, Plan, Reports, Transactions. Review leaves the bar: its count shows as the existing "To review" row on
Home and a "To review" filter chip in Transactions (already exists); both open the Review flow, and the
notification still opens it directly. *My call; say if you want the Review tab kept.*

### 7. Same interaction details
- Tappable rows: at least 48dp tall, pressed feedback, chevron at the end.
- Information-only rows: no chevron, no ripple.
- Empty and "not loaded" states use one shared component with the same wording style.

## How it gets built
1. Mockup first: apply 1–7 to the Design-canvas mockup so you can tap through it.
2. Then port to the app as one release, version 0.9.0 (0.8.0 already shipped the pay-period work).

## Left to the builder
- How Plan receives its start target (a small sealed class passed from App is enough).
- Which `LLType` style each raw size maps to, when it's between two.
- Exact icon picks for ✓ / ○ and the badges.
