package com.localledger.spending.ui

import com.localledger.spending.data.Periods
import com.localledger.spending.data.Tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WorthKnowingTest {
    private fun tx(day: LocalDate, amount: Long, payee: String = "WARUNG", cat: String = "Food & Drink") =
        Tx(0, "$day 12:00", "QRIS Payment", payee, cat, amount, "r", true, "")

    private val today = LocalDate.of(2026, 12, 7)

    @Test fun weekAndUsualDay() {
        val txs = listOf(tx(today, 96_000), tx(today.minusDays(3), 410_000)) +
            (7 until 35).map { tx(today.minusDays(it.toLong()), 150_000) }
        val w = lastWeek(txs, today)
        assertEquals(listOf(0L, 0L, 0L, 410_000L, 0L, 0L, 96_000L), w.days)
        assertEquals(150_000L, w.usualDay)
        assertEquals(1_050_000L, w.usualWeek)
    }

    @Test fun smallPaymentsAndRepeatPayee() {
        val key = Periods.key(today.toString())
        val start = Periods.range(key).start
        val txs = (0 until 6).map { tx(start.plusDays(it.toLong()), 20_000) } +
            (0 until 3).map { tx(start.plusDays(it.toLong()), 200_000, "PT TOKOPEDIA / TOKOPEDIA", "Shopping") }
        val found = worthKnowing(txs, key, today, mapOf("Shopping" to 1_000_000), null)
        val small = found.first { it.kind == Insight.Kind.Small }
        assertTrue(small.text, small.text.startsWith("6 payments under Rp 100k"))
        val repeat = found.first { it.kind == Insight.Kind.Repeat }
        assertTrue(repeat.text, repeat.text.startsWith("Warung: 6 payments") || repeat.text.startsWith("Tokopedia"))
    }

    @Test fun nothingToSayStaysQuiet() {
        val key = Periods.key(today.toString())
        assertTrue(worthKnowing(emptyList(), key, today, emptyMap(), null).isEmpty())
    }

    @Test fun payeeNames() {
        assertEquals("Tokopedia", prettyPayee("PT TOKOPEDIA / TOKOPEDIA"))
        assertEquals("Warung Sample", prettyPayee("WARUNG SAMPLE"))
    }

    @Test fun runningTotalPerDay() {
        val key = Periods.key(today.toString())
        val start = Periods.range(key).start
        val txs = listOf(tx(start, 10_000), tx(start.plusDays(2), 5_000), tx(start.minusDays(1), 99_000))   // the last one is last period
        assertEquals(listOf(10_000L, 10_000L, 15_000L), runningByDay(txs, key, 3))
    }
}
