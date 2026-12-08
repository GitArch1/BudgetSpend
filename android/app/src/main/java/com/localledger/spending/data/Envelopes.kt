package com.localledger.spending.data

import java.time.LocalDate
import java.time.YearMonth

// ---------- envelopes: budgets that refill on payday and keep their leftover ----------

/** One spending category's money for a period. [available] can go negative (overspent, waiting to be covered). */
data class Envelope(
    val category: String, val budget: Long, val carriedIn: Long, val movesIn: Long, val movesOut: Long,
    val spent: Long, val billsAside: Long,
) {
    val available: Long get() = budget + carriedIn + movesIn - movesOut - spent - billsAside
}

private fun isEnvelopeCategory(path: String) = '/' !in path && path !in NOT_SPENDING && !isIncomeCategory(path)

/**
 * Envelopes of period [key]: top-level spending categories with a budget then. Leftover (or overspending) of the
 * previous period carries in from [ENVELOPES_START] on; unpaid bills are set aside only in the period [today] is in.
 */
fun envelopes(txs: List<Tx>, plan: PlanData, key: String, today: LocalDate): List<Envelope> {
    val range = Periods.range(key)
    val budgets = budgetsAt(plan, range.endInclusive).filterKeys(::isEnvelopeCategory)
    val prev = YearMonth.parse(key).minusMonths(1).toString()
    val carried = if (key > ENVELOPES_START) envelopes(txs, plan, prev, today).associate { it.category to it.available } else emptyMap()
    val inPeriod = txs.filter { it.countsInBudget && it.period == key }
    val moves = plan.allocations.filter { it.from.isNotEmpty() && it.month == key }
    val waiting = if (today in range) waitingBills(txs, plan.bills, today, range) else emptyList()
    return budgets.map { (cat, budget) ->
        Envelope(
            category = cat, budget = budget, carriedIn = carried[cat] ?: 0,
            movesIn = moves.filter { it.dest == cat }.sumOf { it.amount },
            movesOut = moves.filter { it.from == cat }.sumOf { it.amount },
            spent = inPeriod.filter { it.root == cat }.sumOf { it.amount },
            billsAside = billsAsideIn(waiting, cat),
        )
    }
}

/** Home's main number: what's left across all envelopes, overspent ones included. */
fun freeToSpend(envs: List<Envelope>): Long = envs.sumOf { it.available }

/** Spending in period [key] that no envelope holds (no budget, or not categorized yet): flagged, not subtracted. */
fun unbudgetedSpent(txs: List<Tx>, envs: List<Envelope>, key: String): List<Tx> {
    val held = envs.map { it.category }.toSet()
    return txs.filter { it.countsInBudget && it.period == key && (it.root.isBlank() || it.root !in held) }
}
