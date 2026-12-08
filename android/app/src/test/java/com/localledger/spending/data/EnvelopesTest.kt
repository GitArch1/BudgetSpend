package com.localledger.spending.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class EnvelopesTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun spend(day: String, cat: String, amt: Long) = Tx(1, "$day 12:00", "QRIS Payment", "Shop", cat, amt, "Q$day$cat$amt", true, "")
    private fun plan(vararg b: Pair<String, Long>, moves: List<Allocation> = emptyList(), bills: List<Bill> = emptyList()) =
        PlanData(budgetLog = b.map { BudgetEntry(it.first, it.second, parseStamp("2026-11-01 00:00:00")) }, allocations = moves, bills = bills)
    private fun env(envs: List<Envelope>, cat: String) = envs.single { it.category == cat }
    private val later = d("2027-03-10")

    @Before fun starts() { Periods.starts = listOf(d("2026-11-25"), d("2026-12-24"), d("2027-01-24"), d("2027-02-24")) }
    @After fun reset() { Periods.starts = emptyList() }

    @Test fun leftoverCarriesIntoNextPeriod() {
        val e = envelopes(listOf(spend("2027-01-02", "Food & Drink", 1_400_000)), plan("Food & Drink" to 2_000_000), "2027-02", later)
        assertEquals(600_000L, env(e, "Food & Drink").carriedIn)
        assertEquals(2_600_000L, env(e, "Food & Drink").available)
    }

    @Test fun spendingPaidFromSavingsStaysOutOfEnvelopes() {
        val paid = spend("2027-01-02", "Shopping", 400_000).copy(ref = "P1", fromPot = "Trip")
        val txs = listOf(spend("2027-01-03", "Shopping", 100_000), paid, spend("2027-01-04", "Gifts", 50_000).copy(fromPot = "Trip"))
        val e = envelopes(txs, plan("Shopping" to 500_000), "2027-01", later)
        assertEquals(100_000L, env(e, "Shopping").spent)
        assertEquals(0, unbudgetedSpent(txs, e, "2027-01").size)
    }

    @Test fun noCarryBeforeStart() {
        val e = envelopes(listOf(spend("2026-12-02", "Food & Drink", 1_400_000)), plan("Food & Drink" to 2_000_000), "2027-01", later)
        assertEquals(0L, env(e, "Food & Drink").carriedIn)
    }

    @Test fun overspendCarriesNegative() {
        val e = envelopes(listOf(spend("2027-01-02", "Shopping", 800_000)), plan("Shopping" to 500_000), "2027-02", later)
        assertEquals(-300_000L, env(e, "Shopping").carriedIn)
    }

    @Test fun moveOutLowersEnvelopeImmediately() {
        val p = plan("Food & Drink" to 2_000_000, moves = listOf(Allocation("2027-01", "pot:Trip", 600_000, "Food & Drink")))
        assertEquals(1_400_000L, env(envelopes(emptyList(), p, "2027-01", later), "Food & Drink").available)
    }

    @Test fun moveInRaisesEnvelope() {
        val p = plan("Food & Drink" to 2_000_000, "Shopping" to 500_000, moves = listOf(Allocation("2027-01", "Shopping", 300_000, "Food & Drink")))
        val e = envelopes(emptyList(), p, "2027-01", later)
        assertEquals(800_000L, env(e, "Shopping").available)
        assertEquals(2_500_000L, freeToSpend(e))
    }

    @Test fun moveBiggerThanLeftoverGoesNegative() {
        val p = plan("Food & Drink" to 2_000_000, moves = listOf(Allocation("2027-01", "pot:Trip", 5_000_000, "Food & Drink")))
        assertEquals(-3_000_000L, env(envelopes(emptyList(), p, "2027-01", later), "Food & Drink").available)
    }

    @Test fun billDueInPeriodIsSetAside() {
        val ojek = Bill("Ojek subscription", 500_000, 5, true, "Transport")
        val txs = listOf(Tx(1, "2026-12-04 09:00", "QRIS Payment", "OJEK SUBSCRIPTION", "Transport", 500_000, "R1", true, ""))
        val e = envelopes(txs, plan("Transport" to 1_000_000, bills = listOf(ojek)), "2027-01", d("2026-12-28"))
        assertEquals(500_000L, env(e, "Transport").billsAside)
        val w = waitingBills(txs, listOf(ojek), d("2026-12-28"), d("2026-12-24")..d("2027-01-23"))
        assertEquals(d("2027-01-05"), w.single().due)
    }

    @Test fun unbudgetedIsFlaggedNotSubtracted() {
        val txs = listOf(spend("2027-01-02", "Gadgets", 450_000), spend("2027-01-03", "", 50_000), spend("2027-01-04", "Food & Drink", 100_000))
        val e = envelopes(txs, plan("Food & Drink" to 2_000_000), "2027-01", later)
        assertEquals(1_900_000L, freeToSpend(e))
        assertEquals(500_000L, unbudgetedSpent(txs, e, "2027-01").sumOf { it.amount })
    }

    @Test fun budgetChangeDoesNotRewritePastCarry() {
        val p = PlanData(budgetLog = listOf(
            BudgetEntry("Food & Drink", 2_000_000, parseStamp("2026-11-01 00:00:00")),
            BudgetEntry("Food & Drink", 3_000_000, parseStamp("2027-01-30 00:00:00"))))
        val e = envelopes(listOf(spend("2027-01-02", "Food & Drink", 1_400_000)), p, "2027-02", later)
        assertEquals(600_000L, env(e, "Food & Drink").carriedIn)
        assertEquals(3_600_000L, env(e, "Food & Drink").available)
    }
}
