package com.localledger.spending.data

import java.time.LocalDate
import java.time.YearMonth

// ---------- salary-to-salary periods ----------

/** First period whose envelopes take in the previous period's leftover; earlier periods carry nothing in. */
const val ENVELOPES_START = "2027-01"

private const val FALLBACK_DAY = 25

/**
 * When each period starts, one per calendar month from the first transaction's month to [today]'s: the earliest
 * Salary payment dated on or after the 20th, or the 25th once the 26th has come without one.
 */
fun periodStarts(txs: List<Tx>, today: LocalDate): List<LocalDate> {
    val days = txs.mapNotNull { runCatching { LocalDate.parse(it.day) }.getOrNull() }
    val first = days.minOrNull() ?: return emptyList()
    val salaries = txs.filter { it.isIncome && it.root == "Salary" }.mapNotNull { runCatching { LocalDate.parse(it.day) }.getOrNull() }
    val out = mutableListOf<LocalDate>()
    var m = YearMonth.from(first)
    val last = YearMonth.from(today)
    while (m <= last) {
        val paid = salaries.filter { YearMonth.from(it) == m && it.dayOfMonth >= 20 }.minOrNull()
        when {
            paid != null -> out += paid
            !today.isBefore(m.atDay(FALLBACK_DAY + 1)) -> out += m.atDay(FALLBACK_DAY)
        }
        m = m.plusMonths(1)
    }
    return out
}

/** "yyyy-MM" of the period [day] falls in: the month after its start, or [day]'s own month before any start. */
fun periodKeyOf(day: LocalDate, starts: List<LocalDate>): String {
    val start = starts.lastOrNull { !it.isAfter(day) } ?: return YearMonth.from(day).toString()
    return YearMonth.from(start).plusMonths(1).toString()
}

/** First and last day of period [key]; an unknown start or end falls back to the 25th. */
fun periodRange(key: String, starts: List<LocalDate>): ClosedRange<LocalDate> {
    val ym = runCatching { YearMonth.parse(key) }.getOrElse { YearMonth.now() }
    if (starts.isEmpty()) return ym.atDay(1)..ym.atEndOfMonth()   // no data yet: same as periodKeyOf, calendar months
    val start = starts.firstOrNull { YearMonth.from(it) == ym.minusMonths(1) } ?: ym.minusMonths(1).atDay(FALLBACK_DAY)
    val next = starts.firstOrNull { YearMonth.from(it) == ym } ?: ym.atDay(FALLBACK_DAY)
    return start..next.minusDays(1)
}

/** The period calendar for the loaded sheet; set after every load. */
object Periods {
    @Volatile var starts: List<LocalDate> = emptyList()
        set(v) { field = v; keys.clear() }
    // day → key, so envelopes over years of rows don't parse the same dates again on every recomposition
    private val keys = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun key(day: String): String = keys.getOrPut(day) { runCatching { periodKeyOf(LocalDate.parse(day), starts) }.getOrElse { day.take(7) } }
    fun range(key: String): ClosedRange<LocalDate> = periodRange(key, starts)
}
