# BudgetSpend: free to spend, envelopes and pots (design)

Date: 2026-12-04. Builds on BudgetSpend 0.7.4 (`android/`).

## Why

The owner feels guilty when spending because they don't know their real spending power. Spending comes in waves: quiet
periods, then a spike, and without knowing whether the spike was affordable it feels like failure.

They want to **spend without guilt, stay disciplined, and invest at least 30% of income.** A second problem pulls the
other way: "big money in the bank = bad", so they over-invest, and then can't tell which money is long-term investing
and which is short/mid-term savings. Over-investing leaves no cash for spikes, which brings the guilt back.

Income is a fixed monthly salary, arriving on the 24th or 25th. Investing and saving go to **different places**
(different payees), so transfers can be told apart by payee.

## Goals

1. One clear number on Home: **free to spend** this period, which carries over, so a quiet period funds a later spike.
2. Every rupiah has a job: **envelopes** (spending categories), **pots** (low-risk savings kept on purpose),
   **Investment** (long-term). Cash in a pot is "spoken for", not "idle money".
3. **30% floor and ceiling:** below 30% invested, a nudge to invest; at or above 30% while the Emergency pot is short of
   its target, a nudge that extra money goes to Emergency instead.
4. Leftover in an envelope can be **kept, moved to a pot, moved to Investment, or moved to another envelope**.
5. A spike can be **covered** from another envelope's leftover or from a pot, so it's paid by a choice instead of
   counted as a failed month.
6. **"Can I afford this?"**: type an amount (optionally a category), get a plain answer before buying.
7. Periods run **salary to salary**, not calendar month.

## Non-goals

- Recommending investment or savings products, or any "where to put your money" advice.
- Tracking balances or returns at the investment/savings places; the app only sees money leaving and returning to BCA.
- New notifications. Nudges are cards in the app (a notification can come later).
- Changing Week / Year budget views, Reports charts, Debts, Review flow beyond what periods require.

## Anti-goals (would make it a failure even if it works)

- **A payday chore.** Budgets refill themselves; nothing has to be assigned by hand each month.
- **Shame UI.** Overspending is shown as "cover it from…", never as a red failure banner.
- **Double-counted money.** The same rupiah must never appear both in free to spend and in a pot or investment.
- **Free to spend lying.** If budgets add up to more than the salary allows after the 30% and pot pace, say so.

## Approaches considered

- **A. Build on what's there:** goals become pots, Investment split into Investment and Savings, free to spend on Home.
  Smallest change, but no per-category leftover.
- **B. Full envelopes (YNAB-style):** every rupiah assigned by hand on payday. Most discipline, but a monthly chore
  and a big rewrite.
- **C. Insights only:** 30% tracker, pot labels, affordability check. Fast, but no carry-over, so spikes still look
  like failure, which is the core guilt trigger.

**Picked: A with B's envelopes, without B's chore.** Category budgets act as envelopes that refill automatically on
payday; leftover stays and can be moved. The owner chose this mix because it lets, say, extra Food money go to
savings or investing for another plan.

## Design

### Periods (salary to salary)

- A period starts on the date of the first transaction categorized **Salary** (root) dated on or after the 20th of a
  month. If none has arrived by the 26th, the period starts on the 25th.
- A period is labelled by the **calendar month it mostly covers**: the period starting 24 Dec is "January 2027",
  key `2027-01`. This keeps the existing `yyyy-MM` keys in Budgets / Allocations / month review.
- Everything that today filters by `Tx.month` (calendar) uses the period key instead: Home, Plan, month review,
  bills due, goal pace, streaks. Reports charts keep calendar months (non-goal).
- Builder's call: how to plumb this (e.g. a period calendar computed once from the transactions and consulted by a
  `periodOf(tx)` helper). About 40 call sites use calendar months today.

### Money categories

- New top-level category **Savings**; each pot is a subcategory: `Savings/Emergency`, `Savings/Trip`.
  Savings is added to `NOT_SPENDING`, like Investment.
- The owner sets up payee rules once ("Always use for this payee"): the investment place → `Investment`, the savings
  place → `Savings/<pot>`.
- Money coming **back** from the savings place to BCA (an Income-type row categorized `Savings/<pot>`) lowers that pot
  and is **not income**: it doesn't count in the 30% base or in income totals.

### Pots

- Pots are the existing **Goals** (tab unchanged): a goal named `X` is the pot `Savings/X`.
- Pot balance = goal's starting amount + `Savings/X` transfers out of BCA − `Savings/X` money back into BCA.
  (Today `goalSaved` counts month-review allocations instead; see open calls.)
- The pot named **Emergency** is the one the 30% ceiling protects.
- Milestones, streaks and pace keep working, measured on the real balance.

### Envelopes

For each top-level spending category with a budget, per period:

```
available = budget
          + carried in from last period (last period's available, positive or negative)
          + moves in − moves out          (Allocations rows, below)
          − spent this period
          − unpaid bills set aside        (from 0.7.4)
```

- Leftover **carries over by default** ("keep it"). Nothing to do on payday.
- **Chain start (builder's call):** carry-over starts at the first period after this release ships; earlier periods
  carry nothing in. Old "Carry over" allocation rows (all before the start) are therefore ignored, so nothing is
  counted twice.
- **Budget per period (builder's call):** the Budgets tab is already append-only with an Updated timestamp, so a
  period's budget for a category is its last row updated before that period ended. A budget change applies from the
  current period on and never rewrites past carry-overs. Reader change only, no new storage.
- Overspending carries over as a negative number until covered. The month review shows each negative envelope with a
  "Cover from…" action first (not a failure state).
- **Moves** are Allocations rows: `Month | Destination | Amount | Saved | From` (new column E, "From").
  From/Destination can be an envelope, `pot:<name>`, or `Investment`. Rows without From keep their old meaning
  (whole-month leftover, carry-over), so older data still reads the same.
- **Move storage (builder's call):** each move is its own appended row with From set, and all such rows are always
  summed. The existing "latest save batch per month" rule applies only to old-style rows without From, so a new move
  never wipes earlier ones. Undo = append the reverse move.
- A move takes effect in the envelope immediately (it's the plan). A move to a pot or to Investment also creates a
  **to-do**: "Transfer Rp 600k to your savings place". It's done when a matching transfer (same destination category,
  amount ≥ the move) appears in that period after the move. A move **from** a pot (covering a spike) creates
  "Transfer Rp X back from your savings place", done when the money-back row arrives.
  - This differs from what was said in conversation ("until transferred it still counts as yours"); see open calls.

### Free to spend (Home's main number)

- **Free to spend** = sum of `available` across spending envelopes (negatives included).
- **Unbudgeted spending (owner's decision: flag only).** Spending in a category with no budget, or in an
  uncategorized / unreviewed row, does **not** lower free to spend. Home shows it as a flag under the number:
  "Rp 450k spent outside your budgets this period", tapping through to those transactions (and to Review for
  uncategorized ones). The owner preferred this over a catch-all envelope, accepting that free to spend can read
  high until those payments get a budgeted category.
- Under it, three small facts: **Invested** this period as % of salary (✓ at ≥ 30%), **Emergency** % full, and open
  to-dos ("1 transfer to make").
- **Payday plan check** (Plan tab, and on Home when it fails): salary − 30% − pot pace − budgets total = unassigned.
  If negative: "Your budgets need Rp X more than your salary allows after investing" (anti-goal: free to spend lying).
  The salary figure is the last period's Salary total until this period's arrives.
- Existing category budget list stays below, now showing each envelope's `available`.

### 30% floor and ceiling

- Base = Salary-category income in the period. Invested = Investment-root transfers in the period.
- **Floor:** in the last 7 days of a period, if invested < 30%, a card: "Rp X more to reach 30% this period."
- **Ceiling:** once invested ≥ 30% and Emergency balance < its target, a card: "You've hit 30%. Emergency is 60%
  full; the next extra rupiah should go there." Also shown in the move sheet when choosing Investment.

### "Can I afford this?"

A button on Home opens a sheet: amount, optional category. Answers, first match wins:

1. Fits in that category's envelope.
2. Fits in free to spend (needs moving Rp X from <envelope with most leftover>).
3. Covered by a pot whose name you pick (planned spike, e.g. Trip).
4. Would dip into Emergency (shows how full it'd be after).
5. Not affordable this period (shows by how much, and next payday's date).

It only answers; it records nothing.

### Month review

Becomes the payday screen, opened from a Home card when a new period starts: shows each envelope's final available,
negatives first with "Cover from…", positives with Keep / → pot / → Investment / → envelope, plus the 30% result.
Optional: skipping it leaves everything carried over.

## Storage

Still all in the sheet, append-only, last row wins. Only change: Allocations gains column E "From" (header added by
`ensureTabs`, like the Categories columns before it). Goals tab unchanged. Apps Script unchanged.

## Open calls (builder's, unless the owner objects)

- **Moves take effect immediately** in envelopes; the to-do tracks the real transfer. Chosen over "counts as yours
  until transferred" because otherwise the moved money still shows in free to spend and can be spent twice.
- **Old goal allocations:** pot balances switch to real transfers, so month-review allocations to goals made before
  this release stop counting. If the owner already used them, raise each goal's starting amount once.
- **Existing Investment subcategories** that are really savings: the owner recategorizes them to `Savings/<pot>`
  (the app's existing rename-category flow).
- Salary detection relies on the Salary category; an unreviewed salary row (blank category) doesn't start a period
  until categorized, so the 25th fallback covers it.
- Old data was keyed by calendar month; after the switch, a past `2026-11` allocation is read as the period ending
  ~24 Nov. Accepted: small shift, no migration.
