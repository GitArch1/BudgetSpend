package com.localledger.spending.ui

import com.localledger.spending.data.Periods
import com.localledger.spending.data.Tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HabitsTest {
    private val today = LocalDate.of(2026, 12, 8)
    private fun tx(day: LocalDate, amount: Long, ref: String = "r$day$amount", cat: String = "Food & Drink", payee: String = "WARUNG") =
        Tx(0, "$day 12:00", "QRIS Payment", payee, cat, amount, ref, true, "")

    @Test fun votesAndStreak() {
        // over two days ago, within since
        val txs = listOf(tx(today.minusDays(2), 300_000), tx(today.minusDays(1), 50_000), tx(today, 20_000))
        val v = dayVotes(txs, today, allowance = 150_000)
        assertEquals(14, v.size)
        assertEquals(false, v[11].kept)
        assertEquals(2, streak(v))
        assertTrue(habitLine(v, 150_000).startsWith("2 days in a row"))
    }

    @Test fun neverMissTwice() {
        val v = dayVotes(listOf(tx(today.minusDays(1), 400_000)), today, allowance = 150_000)
        assertTrue(habitLine(v, 150_000).startsWith("Yesterday went over. Never miss twice"))
    }

    @Test fun todayOverDoesNotBreakStreakYet() {
        val v = dayVotes(listOf(tx(today, 400_000)), today, allowance = 150_000)
        assertEquals(13, streak(v))
    }

    @Test fun joyNeedsThreeAnswers() {
        val key = Periods.key(today.toString())
        val a = tx(today, 100_000, "a"); val b = tx(today, 50_000, "b", payee = "SHOPEE"); val c = tx(today, 30_000, "c")
        assertTrue(joyFindings(listOf(a, b, c), mapOf("a" to 2, "b" to 0), key).isEmpty())
        val f = joyFindings(listOf(a, b, c), mapOf("a" to 2, "b" to 0, "c" to 1), key)
        assertEquals("You loved 1 of 3 payments you rated", f[0].text)
        assertTrue(f[1].sub, f[1].sub.startsWith("Mostly Shopee"))
    }
}
