package com.localledger.spending.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** One row of the Transactions tab. */
data class Tx(
    val row: Int,
    val date: String,      // "2026-11-29 18:01", as the sheet displays it
    val type: String,      // "QRIS Payment", "Transfer to BCA Account", "Income", "Transfer between wallets"…
    val payee: String,
    val category: String,  // a category path: "Food & Drink" or "Food & Drink/Coffee"
    val amount: Long,
    val ref: String,
    val reviewed: Boolean, // column G has a value
    val location: String,  // column H
    /** Goal whose pot paid this, from the "Paid from" tab; blank = the monthly budget. */
    val fromPot: String = "",
    /** Name of the Plan bill this payment settles, linked by hand in Review (blank = matched by payee, or not a bill). */
    val paysBill: String = "",   // [NOT_A_BILL] = you unlinked it, so it never matches a bill by payee either
    /** Your own note, from the "Notes" tab (blank = none). */
    val note: String = "",
) {
    val month: String get() = date.take(7)   // "2026-11", calendar month (Reports)
    val period: String get() = Periods.key(day)  // salary-to-salary period key, e.g. 24 Dec → "2027-01"
    val day: String get() = date.take(10)    // "2026-11-29"
    val root: String get() = category.substringBefore('/')
    val isIncome: Boolean get() = type.startsWith("Income")
    val isOwnTransfer: Boolean get() = type == OWN_TRANSFER
    /** Money brought back from the savings place: lowers that pot and is not income. */
    val isMoneyBack: Boolean get() = isIncome && root == SAVINGS
    /** Same rule as the sheet's Summary tab, plus manual income and moves between your own wallets. */
    val isSpending: Boolean get() = !isIncome && !isOwnTransfer && root !in NOT_SPENDING && !isIncomeCategory(category)
    /** Spending that budgets count: Reports still show what a savings pot paid for, budgets don't. */
    val countsInBudget: Boolean get() = isSpending && fromPot.isEmpty()
}

const val OWN_TRANSFER = "Transfer between wallets"
const val SAVINGS = "Savings"
/** The pot the 30% ceiling protects. */
const val EMERGENCY = "Emergency"
val NOT_SPENDING = setOf("Investment", "Transfer to People", SAVINGS)
/** Category of a goal's pot: each goal is the pot "Savings/<name>". */
fun potPath(goal: String) = "$SAVINGS/$goal"
val INCOME_CATEGORIES = listOf("Salary", "Bonus", "Gift", "Other income")
/** Income categories label money in; they never get a budget or show up among spending. */
fun isIncomeCategory(path: String): Boolean = path.substringBefore('/').let { it in INCOME_CATEGORIES || it.equals("Income", true) }

/** [category]: the spending category the bill is paid from; until it's paid, its amount is set aside in that budget. */
/** [Tx.paysBill] value for a payment you said isn't a bill (beats matching by payee). */
const val NOT_A_BILL = "-"

data class Bill(val name: String, val amount: Long, val day: Int, val remind: Boolean, val category: String = "")
data class Goal(val name: String, val target: Long, val by: String, val base: Long, val log: List<GoalEntry> = emptyList())
/** [log] with each "undo:<kind>" line cancelling one earlier line of the same day, kind and amount (the sheet is append-only). */
fun applyUndos(log: List<GoalEntry>): List<GoalEntry> {
    val out = mutableListOf<GoalEntry>()
    log.forEach { e -> if (e.kind.startsWith("undo:")) out.lastIndexOf(GoalEntry(e.day, e.kind.removePrefix("undo:"), e.amount)).takeIf { it >= 0 }?.let { out.removeAt(it) } else out += e }
    return out
}
/** Something you noted by hand on a goal: money [kind] "add"ed from elsewhere, taken "out", or its "value" today (investments go up and down). */
data class GoalEntry(val day: String, val kind: String, val amount: Long)
/**
 * A row of the Allocations tab. [from] blank: an old month-review plan (latest save per month counts).
 * [from] set: a move between envelopes (category path), pots ("pot:<goal>") or "Investment"; every move counts.
 */
data class Allocation(val month: String, val dest: String, val amount: Long, val from: String = "", val saved: String = "")
/** One row of the Budgets tab, kept in order so a period uses the budget that applied then. */
data class BudgetEntry(val path: String, val amount: Long, val updated: java.time.LocalDateTime?)

const val POT_PREFIX = "pot:"
fun potOf(endpoint: String): String? = if (endpoint.startsWith(POT_PREFIX)) endpoint.removePrefix(POT_PREFIX) else null

private val STAMP_FORMATS = listOf("yyyy-MM-dd HH:mm:ss", "M/d/yyyy H:mm:ss", "d/M/yyyy H:mm:ss", "yyyy-MM-dd")
    .map { java.time.format.DateTimeFormatter.ofPattern(it) }

/** Reads a sheet timestamp in the app's own format or the sheet locale's; null when it can't be read. */
fun parseStamp(s: String): java.time.LocalDateTime? = s.trim().let { t ->
    STAMP_FORMATS.firstNotNullOfOrNull { f ->
        runCatching { java.time.LocalDateTime.parse(t, f) }.getOrNull() ?: runCatching { LocalDate.parse(t, f).atStartOfDay() }.getOrNull()
    }
}

/** Budgets that applied on [end]: the last entry per path updated on or before it (unreadable stamps count as earliest). */
fun budgetsAt(plan: PlanData, end: LocalDate): Map<String, Long> {
    val limit = end.plusDays(1).atStartOfDay()
    val out = LinkedHashMap<String, Long>()
    plan.budgetLog.sortedBy { it.updated ?: java.time.LocalDateTime.MIN }
        .filter { it.updated == null || it.updated.isBefore(limit) }
        .forEach { out[it.path] = it.amount }
    return out.filterValues { it > 0 }
}

/** Allocations tab rows (Month, Destination, Amount, Saved, From) → allocations; see [Allocation]. */
fun parseAllocations(rows: List<List<String>>): List<Allocation> {
    fun List<String>.at(i: Int) = getOrElse(i) { "" }
    fun num(s: String) = s.toDoubleOrNull()?.toLong() ?: 0L
    val valid = rows.filter { it.at(0).isNotEmpty() }
    val (moves, plans) = valid.partition { it.at(4).isNotBlank() }
    // a month review can be saved again; only its latest save counts
    val latestSave = plans.groupBy { it.at(0) }.mapValues { (_, r) -> r.maxOf { it.at(3) } }
    return moves.map { Allocation(it.at(0), it.at(1), num(it.at(2)), it.at(4), it.at(3)) }.filter { it.amount != 0L } +
        plans.filter { it.at(3) == latestSave[it.at(0)] }.map { Allocation(it.at(0), it.at(1), num(it.at(2)), "", it.at(3)) }.filter { it.amount > 0 }
}
/** Icon name and colour ("#RRGGBB") picked for a category path, or for a goal under the key "goal:<name>". Blank = default. */
data class Look(val icon: String = "", val color: String = "")
fun goalKey(name: String) = "goal:$name"

/** Destination name used in Allocations for money added to next month's budget. */
const val CARRY_OVER = "Carry over"

/** Everything the Plan tab keeps in the sheet (each tab is append-only; the last row for a key wins). */
data class PlanData(
    val budgets: Map<String, Long> = emptyMap(),   // category path -> monthly budget
    val categories: List<String> = emptyList(),    // extra category paths you created
    val removed: Set<String> = emptySet(),         // category paths you deleted
    val order: Map<String, Int> = emptyMap(),      // category path -> position among its siblings
    val bills: List<Bill> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val debts: Map<String, String> = emptyMap(),   // transaction ref -> "lent" | "repaid"
    val allocations: List<Allocation> = emptyList(),
    val budgetLog: List<BudgetEntry> = emptyList(),
    val looks: Map<String, Look> = emptyMap(),
)

data class CategoryTotal(val name: String, val amount: Long)

data class MonthSummary(
    val month: String,
    val spent: Long,
    val income: Long,
    val invested: Long,
    val sentToPeople: Long,
    val byCategory: List<CategoryTotal>,
    val count: Int,
)

/** The month or period key a transaction counts in: salary-to-salary periods by default, calendar months for Reports. */
fun Tx.key(byPeriod: Boolean): String = if (byPeriod) period else month

fun summarize(txs: List<Tx>, month: String, byPeriod: Boolean = true): MonthSummary =
    summarizeRows(txs.filter { it.key(byPeriod) == month }, month)

/** Same figures for any dates, [from] to [to] inclusive ("yyyy-MM-dd"). */
fun summarizeRange(txs: List<Tx>, from: String, to: String): MonthSummary = summarizeRows(txs.filter { it.day in from..to }, "")

private fun summarizeRows(inMonth: List<Tx>, month: String): MonthSummary {
    val spending = inMonth.filter { it.isSpending }
    return MonthSummary(
        month = month,
        spent = spending.sumOf { it.amount },
        income = inMonth.filter { it.isIncome && !it.isMoneyBack }.sumOf { it.amount },
        invested = inMonth.filter { it.root == "Investment" }.sumOf { it.amount },
        sentToPeople = inMonth.filter { it.root == "Transfer to People" }.sumOf { it.amount },
        byCategory = spending.groupBy { it.root.ifBlank { "Uncategorized" } }
            .map { (name, rows) -> CategoryTotal(name, rows.sumOf { it.amount }) }
            .sortedByDescending { it.amount },
        count = inMonth.size,
    )
}

/**
 * Percent change of spending vs the month before, or null when that month has no data. A month still in progress
 * ([uptoDay] set) is compared with the same days of last month, so day 10 isn't measured against a whole month.
 */
fun changeVsLastMonth(txs: List<Tx>, month: String, uptoDay: Int? = null, byPeriod: Boolean = true): Int? {
    val prev = prevMonth(month)
    if (txs.none { it.key(byPeriod) == prev }) return null
    // day number within the month or period (day 1 = payday)
    fun dayIn(t: Tx, m: String) = if (!byPeriod) dayOfMonth(t) else
        runCatching { java.time.temporal.ChronoUnit.DAYS.between(Periods.range(m).start, LocalDate.parse(t.day)).toInt() + 1 }.getOrDefault(1)
    fun spent(m: String) = txs.filter { it.key(byPeriod) == m && it.isSpending && (uptoDay == null || dayIn(it, m) <= uptoDay) }.sumOf { it.amount }
    val before = spent(prev)
    if (before == 0L) return null
    return Math.round((spent(month) - before) * 100.0 / before).toInt()
}

/** Spending in [month] for a category path, including all its subcategories. */
fun spentIn(txs: List<Tx>, path: String, month: String, byPeriod: Boolean = true): Long =
    txs.filter { it.key(byPeriod) == month && it.isSpending && (it.category == path || it.category.startsWith("$path/")) }
        .sumOf { it.amount }

/**
 * Money that went to a category path in [month], subcategories included. Same as [spentIn] for spending categories,
 * but also counts Investment and Transfer to People, so those can have a monthly target in Plan.
 */
fun movedIn(txs: List<Tx>, path: String, month: String, byPeriod: Boolean = true): Long =
    // spending a savings pot paid for is the pot's, not this budget's
    txs.filter { it.key(byPeriod) == month && !it.isIncome && !it.isOwnTransfer && it.fromPot.isEmpty() && (it.category == path || it.category.startsWith("$path/")) }
        .sumOf { it.amount }

/** Newest first, so the review queue starts with the latest payment. */
fun reviewQueue(txs: List<Tx>): List<Tx> = txs.filter { !it.reviewed }.sortedByDescending { it.date }

private val MONTH = Regex("\\d{4}-(0[1-9]|1[0-2])")

/** Rows whose date isn't "yyyy-MM…" (a typo in the sheet) are left out instead of breaking the month views. */
fun latestMonth(txs: List<Tx>, byPeriod: Boolean = true): String? = months(txs, byPeriod).lastOrNull()

fun months(txs: List<Tx>, byPeriod: Boolean = true): List<String> = txs.map { it.key(byPeriod) }.filter { MONTH.matches(it) }.distinct().sorted()

/** The eye button in the top bar: amounts show as "Rp •••" (e.g. when someone looks over your shoulder). */
object Privacy { var hidden by mutableStateOf(false) }

fun rupiah(n: Long): String = if (Privacy.hidden) "Rp •••" else "Rp " + NumberFormat.getIntegerInstance(Locale.US).format(n)

/** "Rp 2.75M", "Rp 524k" for tight places. */
fun rupiahShort(n: Long): String = if (Privacy.hidden) "Rp •••" else when {
    n >= 1_000_000 -> "Rp " + "%.2f".format(Locale.US, n / 1e6).trimEnd('0').trimEnd('.') + "M"
    n >= 1_000 -> "Rp ${Math.round(n / 1e3)}k"
    else -> "Rp $n"
}

private val MONTH_NAMES = listOf("January", "February", "March", "April", "May", "June", "July",
    "August", "September", "October", "November", "December")

/** "2026-11" -> "November 2026" */
fun monthLabel(month: String): String {
    val m = month.drop(5).toIntOrNull() ?: return month
    return "${MONTH_NAMES.getOrElse(m - 1) { month }} ${month.take(4)}"
}

fun monthName(month: String): String = monthLabel(month).substringBefore(' ')

fun nextMonth(month: String): String = runCatching { YearMonth.parse(month).plusMonths(1).toString() }.getOrDefault(month)
fun prevMonth(month: String): String = runCatching { YearMonth.parse(month).minusMonths(1).toString() }.getOrDefault(month)
fun daysIn(month: String): Int = runCatching { YearMonth.parse(month).lengthOfMonth() }.getOrDefault(30)

/** Accepts a full Google Sheets link or a bare ID. */
fun sheetIdFrom(input: String): String? {
    val t = input.trim()
    Regex("/spreadsheets/d/([A-Za-z0-9_-]{20,})").find(t)?.let { return it.groupValues[1] }
    return if (Regex("^[A-Za-z0-9_-]{20,}$").matches(t)) t else null
}

// ---------- categories ----------

data class CatNode(val path: String, val depth: Int, val children: List<CatNode>) {
    val name: String get() = path.substringAfterLast('/')
}

/** Builds the category tree from every known path; parents are added for each "a/b/c". Siblings follow [order], then A–Z. */
fun categoryTree(paths: Collection<String>, order: Map<String, Int> = emptyMap()): List<CatNode> {
    val all = sortedSetOf<String>()
    paths.filter { it.isNotBlank() }.forEach { p ->
        val parts = p.split('/').map { it.trim() }.filter { it.isNotEmpty() }
        for (i in 1..parts.size) all += parts.take(i).joinToString("/")
    }
    fun build(prefix: String?, depth: Int): List<CatNode> =
        all.filter { p -> if (prefix == null) '/' !in p else p.startsWith("$prefix/") && '/' !in p.removePrefix("$prefix/") }
            .sortedBy { order[it] ?: Int.MAX_VALUE } // stable, so unordered ones stay A–Z
            .map { CatNode(it, depth, build(it, depth + 1)) }
    return build(null, 0)
}

/** True for a deleted path and everything under it. */
fun isRemoved(path: String, removed: Set<String>): Boolean = removed.any { path == it || path.startsWith("$it/") }

/** Where a deleted category's transactions go: always Uncategorized (""), so they come back to Review to be sorted again. */
@Suppress("UNUSED_PARAMETER")
fun removalTarget(path: String): String = ""

/** New category for a transaction when [removed] is deleted, or null when the transaction isn't affected. */
fun remapAfterRemoval(category: String, removed: String): String? =
    if (category == removed || category.startsWith("$removed/")) removalTarget(removed) else null

/**
 * All category paths the app knows: sheet Summary list and ones you created (minus deleted ones),
 * plus every category a transaction uses (a deleted category that's used again comes back).
 */
fun allCategories(summary: List<String>, plan: PlanData, txs: List<Tx>): List<String> =
    ((summary + plan.categories).filterNot { isRemoved(it, plan.removed) } +
        txs.filter { !it.isIncome && !it.isOwnTransfer }.map { it.category })
        .filter { it.isNotBlank() }.distinct()

// ---------- reports ----------

fun dayOfMonth(tx: Tx): Int = tx.day.takeLast(2).toIntOrNull() ?: 1

/** The calendar month [month] ("yyyy-MM") as a date range. */
fun calendarRange(month: String): ClosedRange<java.time.LocalDate> =
    runCatching { YearMonth.parse(month).let { it.atDay(1)..it.atEndOfMonth() } }.getOrElse { java.time.LocalDate.now().let { d -> d..d } }

/** How many days [range] covers. */
fun daysIn(range: ClosedRange<java.time.LocalDate>): Int =
    (java.time.temporal.ChronoUnit.DAYS.between(range.start, range.endInclusive) + 1).toInt().coerceAtLeast(1)

/** A day's place in [range], counted from 1 (its first day). */
fun dayIndex(day: String, range: ClosedRange<java.time.LocalDate>): Int =
    runCatching { java.time.temporal.ChronoUnit.DAYS.between(range.start, java.time.LocalDate.parse(day.take(10))).toInt() + 1 }.getOrDefault(1)

/**
 * Spending per week (days 1–7, 8–14 … of [range]; the last one runs to its end) or per day, optionally one top-level
 * category only. [range] defaults to the calendar month; Reports passes the pay period.
 */
fun spendingBuckets(txs: List<Tx>, month: String, byWeek: Boolean, category: String? = null, range: ClosedRange<java.time.LocalDate> = calendarRange(month)): List<Long> {
    val days = daysIn(range)
    val n = if (byWeek) (days + 6) / 7 else days
    val out = LongArray(n)
    val from = range.start.toString(); val to = range.endInclusive.toString()
    txs.filter { it.day in from..to && it.isSpending && (category == null || it.root.ifBlank { "Uncategorized" } == category) }.forEach {
        out[bucketOf(dayIndex(it.day, range), days, byWeek)] += it.amount
    }
    return out.toList()
}

/** Which bucket the [day]-th day falls in, for a span of [days] days (same rule as [spendingBuckets]). */
fun bucketOf(day: Int, days: Int, byWeek: Boolean): Int {
    val d = day.coerceIn(1, days)
    return if (byWeek) minOf((days + 6) / 7 - 1, (d - 1) / 7) else d - 1
}

/** Which bucket a day of the calendar month falls in. */
fun bucketOf(day: Int, month: String, byWeek: Boolean): Int = bucketOf(day, daysIn(month), byWeek)

// ---------- budgets ----------

enum class Period { Week, Month, Year }

/** Budgets of a category's direct subcategories: a breakdown of the parent's budget, never added on top of it. */
fun splitBudget(plan: PlanData, path: String): Long =
    plan.budgets.filterKeys { it.startsWith("$path/") && '/' !in it.removePrefix("$path/") }.values.sum()

/** Monthly budget of the top-level categories (sub-category budgets are limits inside their parent). */
fun monthBudgetTotal(plan: PlanData, month: String): Long =
    plan.budgets.filterKeys { '/' !in it && it !in NOT_SPENDING && !isIncomeCategory(it) }.values.sum() + carriedInto(plan, month)

fun carriedInto(plan: PlanData, month: String): Long =
    plan.allocations.filter { it.dest == CARRY_OVER && nextMonth(it.month) == month }.sumOf { it.amount }

fun budgetForPeriod(monthly: Long, period: Period, month: String): Long = when (period) {
    Period.Week -> monthly * 7 / daysIn(month)
    Period.Month -> monthly
    Period.Year -> monthly * 12
}

data class ReviewLine(val category: String, val spent: Long, val budget: Long) {
    val left: Long get() = budget - spent
}

/** Final budget vs actual for one month, top-level categories with a budget or spending. */
fun monthReview(txs: List<Tx>, plan: PlanData, month: String): List<ReviewLine> {
    val spent = summarize(txs.filter { it.fromPot.isEmpty() }, month).byCategory.associate { it.name to it.amount }
    val names = (plan.budgets.keys.filter { '/' !in it && it !in NOT_SPENDING && !isIncomeCategory(it) } + spent.keys).distinct()
    return names.map { ReviewLine(it, spent[it] ?: 0, plan.budgets[it] ?: 0) }.sortedByDescending { it.spent }
}

private fun inPot(t: Tx, goal: String) = potPath(goal).let { t.category == it || t.category.startsWith("$it/") }

/** A pot's balance: what it's worth after every event in [goalRun]. */
fun potBalance(goal: Goal, txs: List<Tx>): Long = goalRun(goal, txs).value

/** One line of a goal's history; [value] is what the goal is worth after it, [before] just before. */
/** [tx]: the payment behind it, if any; [entry]: the hand-noted line behind it, if any (neither = the starting amount). */
data class GoalEvent(val day: String, val kind: String, val amount: Long, val label: String, val value: Long, val before: Long, val tx: Tx? = null, val entry: GoalEntry? = null)
/** [putIn]: money you put in, shrunk in step with withdrawals so the gain % stays the same when you take some out. */
data class GoalRun(val value: Long, val putIn: Long, val events: List<GoalEvent>) {
    val gain: Long get() = value - putIn
}

/**
 * A goal's history in date order: its starting amount, transfers to it ("add"), money brought back or spent from it
 * ("out"), and what you noted by hand, including value updates that set what it's worth now.
 */
fun goalRun(goal: Goal, txs: List<Tx>): GoalRun {
    data class E(val day: String, val kind: String, val amount: Long, val label: String, val tx: Tx? = null, val entry: GoalEntry? = null)
    val es = buildList {
        if (goal.base > 0) add(E("", "add", goal.base, "Starting amount"))
        txs.filter { inPot(it, goal.name) }.forEach { add(if (it.isIncome) E(it.day, "out", it.amount, "Taken out", it) else E(it.day, "add", it.amount, "Added", it)) }
        txs.filter { it.fromPot == goal.name && !it.isIncome }.forEach { add(E(it.day, "out", it.amount, "Paid ${it.payee}".trim(), it)) }
        goal.log.forEach { add(E(it.day, it.kind, it.amount, when (it.kind) { "value" -> "Value update"; "out" -> "Taken out"; else -> "Added" }, entry = it)) }
    }.sortedBy { it.day } // stable: a starting amount ("") first, then by date
    var v = 0L; var put = 0.0
    val events = es.map { e ->
        val before = v
        when (e.kind) {
            "add" -> { v += e.amount; put += e.amount }
            "out" -> { put = if (v > 0) put * (1 - e.amount.toDouble() / v).coerceAtLeast(0.0) else 0.0; v -= e.amount }
            else -> v = e.amount
        }
        GoalEvent(e.day, e.kind, e.amount, e.label, v, before, e.tx, e.entry)
    }
    return GoalRun(v, Math.round(put), events)
}

/** Money put into [goal]'s pot (transfers out only, by period). */
fun potDeposits(goal: String, txs: List<Tx>): List<Tx> = txs.filter { !it.isIncome && !it.isOwnTransfer && inPot(it, goal) }

// ---------- time ----------

fun today(): String = LocalDate.now().toString()

/** Budget history of [old] (and its subcategories) copied under [new] with the original dates, so past periods keep their budgets after a rename. */
fun renamedBudgetRows(log: List<BudgetEntry>, old: String, new: String): List<BudgetEntry> =
    log.filter { it.path == old || it.path.startsWith("$old/") }.map { it.copy(path = new + it.path.removePrefix(old)) }
