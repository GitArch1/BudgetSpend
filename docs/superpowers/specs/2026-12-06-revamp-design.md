# BudgetSpend: end-to-end revamp (design)

Date: 2026-12-06. Builds on BudgetSpend 0.10.7 (`android/`, Kotlin + Jetpack Compose).
Mockups from the brainstorm: `.superpowers/brainstorm/1067-1796563943/content/` (`home-directions.html` option A,
`navigation.html` option A).

## Why

BudgetSpend exists so the owner can **spend without guilt, stay disciplined, and invest at least 30%** (see
`2026-12-04-free-to-spend-design.md`). The features are right; the app is hard to use. It shows everything it knows
instead of answering the question the owner opened it with. The last impeccable critique (27/40) found: Home
overloaded (~6 signals in the hero, then goals, review, budgets, investments), Review buried, envelope jargon
unexplained ("set aside", "Not split", "Settles", "Moves this period"), Review swipes undiscoverable.

The owner opens the app in three moments (confirmed):

| Moment | How often | What they want |
|---|---|---|
| Quick check | several times a week, ~5 s | "Can I afford this / am I OK this period?" One number, one sentence |
| Sort a payment | after a BCA payment notification, ~30 s | File the new payment in a category |
| Payday | once a month, a few minutes | Review last period, move leftovers, check budgets |

Today every screen treats all three the same, so the 5-second check costs as much as payday.

## Goals

1. The quick check takes one glance on Home: no scrolling, no reading a card.
2. Sorting a payment takes one tap per payment, on Home.
3. Payday lives off Home (Insights + Plan), and every envelope word has a plain one-line explanation where it appears.
4. A new visual and interaction approach, "Quiet Dark", applied to every screen, with motion that makes the app feel
   calm and native.
5. Each step of the build ships as an installable APK the owner uses for real.

## Non-goals

- No change to what any number means, how envelopes/pots/carry-over work, the Google Sheet sync, the Apps Script,
  or notifications.
- No new features beyond the moved/merged screens described here.
- No light theme.

## Anti-goals (a failure even if it compiles)

- Home needs a scroll, or more than one number, to answer "how much can I spend today?"
- Sorting a waiting payment needs more than one tap from Home when the suggested category is right.
- Shame UI: overspend shown as a red failure. It stays "cover it from…" (free-to-spend spec).
- Any screen still looks or behaves like the old app once its step has shipped.
- Motion that ignores Android's reduce-motion setting, or that blocks input (every animation interruptible).
- A tap that opens a generic page instead of the item it names (kept from the UI consistency spec).

## Constraints

- Build with Java 17 and the paths in `SETUP.md`; build output stays outside OneDrive.
- `AppViewModel`, `data/` and `work/` keep their behaviour; the revamp is the `ui/` package (plus `MainActivity` only if
  navigation needs it, and one UI pref in `Prefs`, see Insights).
- Kept from `2026-12-05-ui-consistency-design.md`: pay period = "month" everywhere; one `MonthStepper`; text sizes
  only from `LLType`; corners from `LLShape`; gaps 4/8/12/16/24; tappable rows ≥48dp with pressed feedback and a
  chevron; information-only rows have neither; one shared empty/not-loaded component.
- APK delivery: copy `BudgetSpend-X.apk` to the project root only.

## Approaches

1. **Rebuild screen by screen in the existing app (picked).** New design foundation first, then one screen at a time;
   each step is an installable APK. Trade-off: for a few versions, not-yet-revamped screens look old beside new ones.
2. Build a parallel new UI and switch at the end. Cleaner, but nothing to try for a long stretch and surprises land
   at the end; risky for a daily-use app.
3. Tappable browser prototype of every screen first, then 1. An extra round before anything reaches the phone; Home
   and navigation are already settled, so it would mostly confirm what's known.

## The design

### Look: Quiet Dark (owner's pick, mockup A)

Today's dark palette and coral main action, with fewer boxes and more air.
- Background `#0E0E10`, raised surface `#18181B`, chip/fill `#232327`, track `#2C2C31`, text `#ECEBE8`, secondary
  text `#A9A8AE`. Coral `#EC784E` = the one main action (the + button, selected chip). Amber = needs attention
  (waiting payments). Category colours unchanged (`LL.category`).
- Home's hero is not a card: the number sits on the page background. Cards only where a group needs a boundary
  (the new-payments card, sheets).
- The big number: ~46sp semibold, tight tracking, tabular figures (add one `LLType` style, e.g. `Hero`, for it).
- Section labels are sentence case in secondary text ("Budgets"), not uppercase.

### Navigation (owner's pick, mockup A)

Bottom bar, five slots: **Home · Plan · + · Insights · Activity**.
- **+** is a coral rounded-square button in the centre slot; it opens the Add sheet from any tab.
- The round Review button leaves the bar. Waiting payments show on Home (below) and as a "To review" filter chip in
  Activity; the BCA notification still opens the New payments flow directly (`openReview`).
- Top bar goes. Settings = gear at the top right of Home. Refresh = pull down (exists). Hide amounts = a switch in
  Settings, plus long-press on Home's big number as a shortcut.
- Back: from an overlay or sub-page, back returns to where you came from; from a non-Home tab, back goes to Home
  (today's behaviour).

### Home

Top to bottom, one screen, no scroll needed for item 1:
```
Dec period · day 12 of 31                          ⚙
Free to spend today
Rp 412.000
Rp 7,8 jt left until payday, 24 Dec. You're on track.

┌ 2 new payments                              Sort ┐
│ Kopi Kenangan                          Rp 38.000 │
│ [Food & Drink] [Groceries] [Other…]              │
└──────────────────────────────────────────────────┘
Budgets
● Food & Drink                       Rp 1,2 jt left
  ━━━━━━━━━━━──────
● Shopping …
```
1. **The answer.** "Free to spend today" = today's per-day free-to-spend figure (the existing per-day pill value).
   One sentence under it with the period's remaining free-to-spend and payday date, plus a pace word ("on track" /
   "ahead" / "a bit fast"). Tap the number → the existing free-to-spend explainer.
   The period line at top keeps the month stepper (swipe or tap to change period); when not on the current period
   the label says "Free to spend" for that period instead of "today".
   *Pace word (builder's call, settled here):* compare share of envelope budget spent with share of the period gone:
   within ±10 points = "on track", spent share lower = "ahead", higher = "a bit fast".
   **When there is no per-day figure (owner's pick: the "cover it" view):**
   - Overspent: heading "Over by Rp X this period" in amber (never red), sentence "Cover it from <envelope>'s
     leftover or a pot →"; tap opens the existing cover/move flow (`MoveSheet`).
   - Last day of the period with money left: "Rp X left for today".
   - No budgets yet: "Set a budget to see what's free →", tap opens Plan › Budget.
2. **New payments card.** Shown only when the review queue is non-empty. Shows the newest waiting payment and the
   category chips the Review flow would suggest (suggested first, coral). One tap on a chip files it, the card
   advances to the next one with a short spring. "Sort" opens the full New payments flow.
   *Filing from Home (my call):* exactly `ReviewScreen`'s save with its defaults: "Always for this payee" on, bill
   auto-link (`autoBill`) applied, no pot. Payments that need more than that (income, no suggested category, or a
   likely pot payment) show only "Sort", no chips, so a Home tap never does less than Review would.
3. **Budgets.** One row per envelope: dot, name, "Rp X left" (or "Rp X over · cover it" in amber), thin bar. Tap →
   that category page (existing `CategoryDetail`).
4. What leaves Home, and where it goes (my calls; nothing is dropped):

   | Today on Home | Goes to |
   |---|---|
   | Goals, savings/investment rows, Emergency % fact | Plan › Goals / Plan › Budget (as today's Plan shows them) |
   | Bills set aside, "Bills to pay" | Plan › Bills |
   | "Add budget" link | Plan › Budget (and the no-budget hero state above) |
   | Custom date-range picker, "Rp X spent outside your budgets", spending in categories without a budget | Insights |
   | "N transfers to make", salary-gap warning | Insights' "Review last period" card when it's showing, otherwise a one-line nudge under Budgets on Home |
   | 30% invest/Emergency nudge | One-line nudge under Budgets on Home (at most one nudge shows at a time) |

### + Add (sheet)

Bottom sheet over the current tab, draggable down to dismiss.
1. Amount first: large amount display + a big number pad (with 000 key).
2. Category chips (recent first) — one tap selects.
3. Save (coral). Note, date, location and other fields sit in a folded "More" section.
Same data and validation as today's `AddScreen`.

### New payments (Review flow)

Full-screen, one card per waiting payment, stacked. Swipe right = accept the suggested category; tap a chip to pick
another; swipe left = skip for later. First time only, a hint animates the swipe and says what each direction does.
"Mark all reviewed" stays available. Same actions as today's `ReviewScreen`.

### Plan

Same three sections (Budget, Bills, Goals) and behaviour, in Quiet Dark. Every envelope term (set aside, not split,
settles, moves this period, carried over, pot) gets a plain one-line explanation where it appears: a small ⓘ next to
the term opens a short sheet. Wording is the builder's, checked against the free-to-spend spec.

### Insights

Today's Reports plus the payday review (`MonthReviewScreen`). After a new pay period starts and until the payday
review for the previous period is done, a "Review last period" card sits at the top of Insights (and a small amber
dot on the Insights tab). Charts restyled, not redesigned. Also gets the custom date-range picker and the spending
outside budgets (see Home table).
*"Done" (my call):* the card shows during days 1–7 of a new period (today's rule, `HomeEnvelopes.kt`) and hides once
the owner opens the payday review for that period or taps "Done". Stored as one UI pref (last reviewed period key)
in `Prefs`; that one addition is the only change to `data/`.

### Activity

Today's Transactions: search field at the top, filters as chips (including "To review"), payments grouped by day with
a day header. Tap a payment → existing edit sheet; existing swipe/long-press actions kept.

### Settings and Welcome

Restyled only. Settings gains the Hide amounts switch.

### Motion and gestures (Emil)

- Sheets (Add, edit, explainers) follow the finger 1:1, dismiss on drag-down or fling, and can be caught mid-motion.
- Filing a payment: the card slides out with a soft spring; the next one rises in.
- Big number: short count-up when it changes (not on every recomposition).
- Tab switches stay instant; overlays keep today's "leave the way you came" rule.
- Reduce-motion: replace movement with short fades.
- Light haptic on filing a payment and on saving in Add.

## How it gets built (owner's pick: approach 1)

Each step ends with an APK (`BudgetSpend-0.11.x.apk`, then onward) copied to the project root.
1. Foundation: Quiet Dark tokens in `Theme.kt`, `LLType.Hero`, the new bottom bar with centre +, Settings gear, shared
   sheet/row/chip components.
2. Home.
3. + Add sheet.
4. New payments flow.
5. Activity.
6. Plan (with term explanations).
7. Insights (with payday review card).
8. Settings and Welcome.

## Left to the builder

- Exact spacing, the hero type size within ~44–48sp, chip order beyond "suggested first".
- Explanation wording for envelope terms.
- Spring values (reuse `LLMotion` where it fits).
- Which design skills to run per step: impeccable for critique/polish, ui-ux-pro-max for accessibility and
  touch-target checks, emil for motion and gestures.
