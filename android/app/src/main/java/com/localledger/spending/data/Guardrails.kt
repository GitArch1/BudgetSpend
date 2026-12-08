package com.localledger.spending.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// ---------- transfers the owner still has to make ----------

/** A move to or from a pot / Investment, and whether the real transfer has shown up in BCA yet. */
data class Transfer(val move: Allocation, val done: Boolean)

private fun txTime(t: Tx): LocalDateTime? =
    runCatching { LocalDateTime.parse(t.date.take(16).replace(' ', 'T')) }.getOrNull()
        ?: runCatching { LocalDate.parse(t.day).atStartOfDay() }.getOrNull()

private fun inCategory(t: Tx, path: String) = t.category == path || t.category.startsWith("$path/")

/**
 * Moves of period [key] that need real money to move: into a pot or Investment (done when a transfer out of BCA
 * to it arrives), or out of a pot (done when the money comes back). Moves between the same two ends are netted
 * first, so an undone move leaves nothing to do. Each transaction settles at most one move.
 */
fun transfers(txs: List<Tx>, plan: PlanData, key: String): List<Transfer> {
    // one real transfer can cover several moves to the same place (or back from the same pot), so net them per place
    val moves = plan.allocations.filter { it.from.isNotEmpty() && it.month == key }
        .groupBy { if (potOf(it.dest) != null || it.dest == INVESTMENT_ROOT) "to:" + it.dest else "from:" + it.from }
        .mapNotNull { (_, ms) ->
            val net = ms.sumOf { it.amount }
            if (net <= 0) null else ms.first().copy(amount = net, saved = ms.minOf { it.saved })
        }
        .filter { potOf(it.dest) != null || it.dest == INVESTMENT_ROOT || potOf(it.from) != null }
        .sortedBy { it.saved }
    val used = mutableSetOf<String>()
    val next = YearMonth.parse(key).plusMonths(1).toString()
    return moves.map { m ->
        val after = parseStamp(m.saved)
        val pot = potOf(m.dest)
        val backFrom = if (pot == null && m.dest != INVESTMENT_ROOT) potOf(m.from) else null
        val match = txs.filter { t ->
            // the transfer often happens after payday, so the next period counts too
            t.ref !in used && (t.period == key || t.period == next) && t.amount >= m.amount &&
                (after == null || txTime(t)?.let { !it.isBefore(after) } ?: false) &&
                when {
                    backFrom != null -> t.isMoneyBack && inCategory(t, potPath(backFrom))
                    pot != null -> !t.isIncome && !t.isOwnTransfer && inCategory(t, potPath(pot))
                    else -> !t.isIncome && !t.isOwnTransfer && t.root == INVESTMENT_ROOT
                }
        }.minByOrNull { it.date }
        match?.let { used += it.ref }
        Transfer(m, match != null)
    }
}

private const val INVESTMENT_ROOT = "Investment"

// ---------- the 30% rule ----------

/** The period a salary pays for: an early salary (15th–19th, e.g. before a holiday) counts for the next period, not twice in this one. */
fun salaryKey(t: Tx): String {
    val day = runCatching { LocalDate.parse(t.day) }.getOrNull() ?: return t.period
    return if (day.dayOfMonth in 15..19) YearMonth.from(day).plusMonths(1).toString() else t.period
}

const val INVEST_TARGET_PERCENT = 30

data class InvestStatus(val salary: Long, val invested: Long) {
    val percent: Int get() = if (salary > 0) (invested * 100 / salary).toInt() else 0
}

/** Salary of period [key] (or the previous period's, until this one's arrives) and what went to Investment in [key]. */
fun investStatus(txs: List<Tx>, key: String): InvestStatus {
    fun salaryIn(k: String) = txs.filter { it.isIncome && it.root == "Salary" && salaryKey(it) == k }.sumOf { it.amount }
    val salary = salaryIn(key).takeIf { it > 0 } ?: salaryIn(YearMonth.parse(key).minusMonths(1).toString())
    val invested = txs.filter { !it.isIncome && !it.isOwnTransfer && it.root == INVESTMENT_ROOT && it.period == key }.sumOf { it.amount }
    return InvestStatus(salary, invested)
}

sealed interface Nudge {
    /** Below 30% in the last week of the period: [more] to reach it. */
    data class Floor(val more: Long) : Nudge
    /** At 30% or more while Emergency isn't full: extra money should go there. */
    data class Ceiling(val emergencyPercent: Int) : Nudge
}

fun nudge(status: InvestStatus, emergency: Goal?, txs: List<Tx>, today: LocalDate, range: ClosedRange<LocalDate>): Nudge? {
    if (status.salary <= 0) return null
    val daysLeft = ChronoUnit.DAYS.between(today, range.endInclusive) + 1
    if (status.percent < INVEST_TARGET_PERCENT) {
        return if (daysLeft <= 7) Nudge.Floor(status.salary * INVEST_TARGET_PERCENT / 100 - status.invested) else null
    }
    if (emergency == null || emergency.target <= 0) return null
    val bal = potBalance(emergency, txs)
    return if (bal < emergency.target) Nudge.Ceiling((bal * 100 / emergency.target).toInt()) else null
}

/**
 * Where the salary goes, biggest budget first: each spending budget, the 30% investing target, this month's goal pace,
 * and what's left without a job ("Not budgeted", only when positive). Shares are of the salary, or of the parts' sum when
 * budgets ask for more than the salary.
 */
fun salarySplit(salary: Long, plan: PlanData, txs: List<Tx>, today: LocalDate, budgets: Map<String, Long>): List<Pair<String, Long>> {
    val spend = budgets.filterKeys { '/' !in it && it !in NOT_SPENDING && !isIncomeCategory(it) && budgets.getValue(it) > 0 }.toList().sortedByDescending { it.second }
    val goals = goalSetAside(plan, txs, today).values.sum()
    val free = unassigned(salary, plan, txs, today, budgets)
    return spend + listOfNotNull("Investing" to salary * INVEST_TARGET_PERCENT / 100, ("Goals" to goals).takeIf { goals > 0 }, ("Not budgeted" to free).takeIf { free > 0 })
}

/** Salary not given a job yet: after 30% investing, goal pace and spending budgets. Negative = budgets need more than the salary. */
fun unassigned(salary: Long, plan: PlanData, txs: List<Tx>, today: LocalDate, budgets: Map<String, Long>): Long =
    salary - salary * INVEST_TARGET_PERCENT / 100 - goalSetAside(plan, txs, today).values.sum() -
        budgets.filterKeys { '/' !in it && it !in NOT_SPENDING && !isIncomeCategory(it) }.values.sum()

// ---------- can I afford this? ----------

sealed interface Verdict {
    data class FitsEnvelope(val category: String) : Verdict
    /** Fits overall; [amount] has to move from [moveFrom] ("" and 0 when no category was picked). */
    data class FitsFree(val moveFrom: String, val amount: Long) : Verdict
    data class FromPot(val pot: String) : Verdict
    data class DipsEmergency(val percentAfter: Int) : Verdict
    data class NotThisPeriod(val short: Long, val nextPayday: LocalDate) : Verdict
}

/** Answers in the spec's order: the category's envelope, free to spend, the picked pot, Emergency, then not this period. */
fun afford(amount: Long, category: String?, envs: List<Envelope>, pot: String?, plan: PlanData, txs: List<Tx>, nextPayday: LocalDate): Verdict {
    val own = envs.firstOrNull { it.category == category }
    if (own != null && own.available >= amount) return Verdict.FitsEnvelope(own.category)
    val free = freeToSpend(envs)
    if (free >= amount) {
        if (own == null) return Verdict.FitsFree("", 0)
        val donor = envs.filter { it.category != own.category }.maxByOrNull { it.available }
        return Verdict.FitsFree(donor?.category.orEmpty(), amount - own.available.coerceAtLeast(0))
    }
    plan.goals.firstOrNull { it.name == pot }?.let { if (potBalance(it, txs) >= amount) return Verdict.FromPot(it.name) }
    plan.goals.firstOrNull { it.name == EMERGENCY && it.target > 0 }?.let {
        val bal = potBalance(it, txs)
        if (bal >= amount) return Verdict.DipsEmergency(((bal - amount) * 100 / it.target).toInt())
    }
    return Verdict.NotThisPeriod(amount - free.coerceAtLeast(0), nextPayday)
}
