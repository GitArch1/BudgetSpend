package com.localledger.spending.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

// ---------- bills waiting to be paid ----------

/** A bill from Plan whose payment hasn't shown up yet this month. */
data class WaitingBill(val bill: Bill, val due: LocalDate, val overdue: Boolean)

private val GENERIC = setOf("BILL", "BILLS", "PAYMENT", "MONTHLY", "THE", "AND", "FOR", "POSTPAID", "PREPAID")

/** True when a payee looks like the bill: any distinctive word of the bill's name (3+ letters) appears in it. */
fun payeeMatchesBill(payee: String, billName: String): Boolean {
    val p = payee.uppercase()
    return billName.uppercase().split(Regex("[^A-Z0-9]+")).any { it.length >= 3 && it !in GENERIC && it in p }
}

/**
 * Bills due in [today]'s month that no payment matches yet. A payment matches when its payee looks like the bill,
 * the amount is within 10% and it lands from 10 days before the due date to 20 days after. Matching needs no
 * writes: once the real payment syncs, its placeholder simply stops showing.
 */
fun waitingBills(
    txs: List<Tx>, bills: List<Bill>, today: LocalDate,
    range: ClosedRange<LocalDate> = YearMonth.from(today).let { it.atDay(1)..it.atEndOfMonth() },
): List<WaitingBill> {
    // the bill's due date inside [range]: its day in the start's month, or in the next month when that day has passed
    fun dueIn(day: Int): LocalDate {
        val m = YearMonth.from(range.start)
        val d = m.atDay(day.coerceIn(1, m.lengthOfMonth()))
        return if (d < range.start) m.plusMonths(1).let { it.atDay(day.coerceIn(1, it.lengthOfMonth())) } else d
    }
    return bills.mapNotNull { b ->
        val due = dueIn(b.day)
        val from = due.minusDays(10).toString(); val to = due.plusDays(20).toString()
        val auto = txs.any { t ->
            !t.isIncome && !t.isOwnTransfer && t.day in from..to && t.paysBill.isEmpty() && payeeMatchesBill(t.payee, b.name) &&
                (b.amount <= 0 || kotlin.math.abs(t.amount - b.amount) * 10 <= b.amount)
        }
        // linked by hand: any payment from the period's start (or 10 days before the due date) to 20 days after counts, whatever its amount
        val linkFrom = minOf(due.minusDays(10), range.start).toString()
        val linked = txs.filter { t -> !t.isIncome && t.paysBill == b.name && t.day in linkFrom..to }.sumOf { it.amount }
        val left = b.amount - linked   // paid less: the rest still waits; paid more: settled, the payment counts as it is
        when {
            auto -> null
            linked > 0 && left <= 0 -> null
            linked > 0 -> WaitingBill(b.copy(amount = left), due, today.isAfter(due))
            else -> WaitingBill(b, due, today.isAfter(due))
        }
    }.sortedBy { it.due }
}

/** Payments that paid [b], newest first: linked to it by hand, or matched by payee and amount (within 10%) when not linked elsewhere. */
fun billPayments(txs: List<Tx>, b: Bill): List<Tx> = txs.filter { t ->
    !t.isIncome && !t.isOwnTransfer && (t.paysBill == b.name || t.paysBill.isEmpty() && payeeMatchesBill(t.payee, b.name) &&
        (b.amount <= 0 || kotlin.math.abs(t.amount - b.amount) * 10 <= b.amount))
}.sortedByDescending { it.date }

/** Waiting bills whose category has no envelope, by root category ("Uncategorized" when the bill has none): still due, so Home shows them. */
fun billsOutside(waiting: List<WaitingBill>, envelopeCats: Set<String>): Map<String, Long> =
    waiting.groupBy { it.bill.category.substringBefore('/').ifBlank { "Uncategorized" } }
        .filterKeys { it !in envelopeCats }.mapValues { (_, v) -> v.sumOf { it.bill.amount } }

/** Waiting bills paid from [path] or one of its subcategories: money already spoken for in that budget. */
fun billsAsideIn(waiting: List<WaitingBill>, path: String): Long =
    waiting.filter { it.bill.category == path || it.bill.category.startsWith("$path/") }.sumOf { it.bill.amount }

// ---------- goals ----------

/** Money moved into any goal's pot per period ("yyyy-MM" -> amount). */
fun goalDepositsByMonth(plan: PlanData, txs: List<Tx>): Map<String, Long> =
    plan.goals.flatMap { potDeposits(it.name, txs) }.groupBy { it.period }.mapValues { (_, t) -> t.sumOf { it.amount } }

/** Periods in a row, ending this period (or the last one, if nothing yet this period), with money put into [goal]'s pot (null = any goal). */
fun goalStreak(plan: PlanData, txs: List<Tx>, today: LocalDate, goal: String? = null): Int {
    val names = if (goal != null) listOf(goal) else plan.goals.map { it.name }
    val periods = names.flatMap { potDeposits(it, txs) }.map { it.period }.toSet()
    var m = YearMonth.parse(Periods.key(today.toString()))
    if (m.toString() !in periods) m = m.minusMonths(1)
    var n = 0
    while (m.toString() in periods) { n++; m = m.minusMonths(1) }
    return n
}

/** The goal closest (in rupiah) to its next 25% step: goal, the step (25/50/75/100) and how much is left to it. */
data class Milestone(val goal: Goal, val step: Int, val left: Long, val progress: Float)

fun nextMilestone(plan: PlanData, txs: List<Tx>): Milestone? = milestone(plan.goals, txs)

/** The next 25% step of each goal with a target that isn't reached yet; [nextMilestone] is the closest one. */
fun milestone(goals: List<Goal>, txs: List<Tx>): Milestone? = goals.filter { it.target > 0 }.mapNotNull { g ->
    val saved = potBalance(g, txs)
    if (saved >= g.target) return@mapNotNull null
    val step = ((saved * 4 / g.target).toInt() + 1).coerceAtMost(4) * 25
    val from = g.target * (step - 25) / 100; val to = g.target * step / 100
    Milestone(g, step, to - saved, ((saved - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f))
}.minByOrNull { it.left }

/** A goal's "by" text as a month, when it reads like "Jun 2027"; null otherwise. */
fun goalDeadline(by: String): YearMonth? =
    runCatching { YearMonth.parse(by.trim(), java.time.format.DateTimeFormatter.ofPattern("MMM yyyy", java.util.Locale.US)) }.getOrNull()

/**
 * What each unfinished goal with a deadline still needs this month to stay on pace: the monthly pace (what was
 * left at the start of the month, spread over the months to the deadline) minus what already went in this month.
 * Goals without a readable deadline have no pace, so they set nothing aside.
 */
fun goalSetAside(plan: PlanData, txs: List<Tx>, today: LocalDate): Map<String, Long> {
    val ym = YearMonth.parse(Periods.key(today.toString()))
    return plan.goals.mapNotNull { g ->
        val end = goalDeadline(g.by) ?: return@mapNotNull null
        val inNow = potDeposits(g.name, txs).filter { it.period == ym.toString() }.sumOf { it.amount }
        val leftAtStart = g.target - (potBalance(g, txs) - inNow)
        if (leftAtStart <= 0) return@mapNotNull null
        val months = (java.time.temporal.ChronoUnit.MONTHS.between(ym, end) + 1).coerceAtLeast(1)
        val need = ((leftAtStart + months - 1) / months - inNow).coerceAtLeast(0)
        if (need > 0) g.name to need else null
    }.toMap()
}

// ---------- trends ----------

enum class Gran { Week, Month, Year }

/** One bar of a trend chart: a period's start date, its short label and the money in it. */
data class TrendBar(val start: LocalDate, val label: String, val name: String, val amount: Long)

/**
 * Spending that [keep] accepts, in the last [count] weeks / months (or every year with data), ending at [end].
 * Weeks start on Monday.
 */
fun trendSeries(txs: List<Tx>, gran: Gran, end: LocalDate, count: Int = 12, periodOf: (String) -> String = { it.take(7) }, keep: (Tx) -> Boolean): List<TrendBar> {
    val rows = txs.filter { it.isSpending && keep(it) }.mapNotNull { t -> runCatching { LocalDate.parse(t.day) to t.amount }.getOrNull() }
    // months are pay periods when the caller says so ("yyyy-MM" of the period's payday month)
    val byKey = rows.groupBy({ periodOf(it.first.toString()) }, { it.second })
    val mon = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    return when (gran) {
        Gran.Week -> {
            val last = end.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            (count - 1 downTo 0).map { k ->
                val s = last.minusWeeks(k.toLong()); val e = s.plusDays(6)
                TrendBar(s, "${s.dayOfMonth} ${mon[s.monthValue - 1]}", "week of ${s.dayOfMonth} ${mon[s.monthValue - 1]}", rows.filter { !it.first.isBefore(s) && !it.first.isAfter(e) }.sumOf { it.second })
            }
        }
        Gran.Month -> {
            val last = runCatching { YearMonth.parse(periodOf(end.toString())) }.getOrElse { YearMonth.from(end) }
            (count - 1 downTo 0).map { k ->
                val ym = last.minusMonths(k.toLong())
                TrendBar(ym.atDay(1), mon[ym.monthValue - 1], "${mon[ym.monthValue - 1]} ${ym.year}", byKey[ym.toString()].orEmpty().sum())
            }
        }
        Gran.Year -> {
            val first = rows.minOfOrNull { it.first.year } ?: end.year
            (minOf(first, end.year)..end.year).map { y ->
                TrendBar(LocalDate.of(y, 1, 1), "$y", if (y == end.year) "$y so far" else "$y", rows.filter { it.first.year == y }.sumOf { it.second })
            }
        }
    }
}

/** Least-squares slope (money per period) of the last [window] values. */
fun slope(values: List<Long>, window: Int = 6): Double {
    val v = values.takeLast(window)
    if (v.size < 2) return 0.0
    val mx = (v.size - 1) / 2.0; val my = v.average()
    val num = v.indices.sumOf { (it - mx) * (v[it] - my) }
    val den = v.indices.sumOf { (it - mx) * (it - mx) }
    return if (den == 0.0) 0.0 else num / den
}
