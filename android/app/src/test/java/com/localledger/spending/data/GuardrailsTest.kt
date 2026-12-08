package com.localledger.spending.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class GuardrailsTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun out(day: String, cat: String, amt: Long, time: String = "12:00") = Tx(1, "$day $time", "Transfer to BCA Account", "PLACE", cat, amt, "O$day$cat$amt$time", true, "")
    private fun salary(day: String, amt: Long) = Tx(1, "$day 09:00", "Income", "EMPLOYER", "Salary", amt, "S$day", true, "")
    private val jan = d("2026-12-24")..d("2027-01-23")

    @Before fun starts() { Periods.starts = listOf(d("2026-11-25"), d("2026-12-24"), d("2027-01-24")) }
    @After fun reset() { Periods.starts = emptyList() }

    // ---- transfers to-do ----
    private fun move(dest: String, amt: Long, from: String = "Food & Drink", saved: String = "2026-12-28 10:00:00") = Allocation("2027-01", dest, amt, from, saved)

    @Test fun transferMarkedDoneByMatchingTx() {
        val plan = PlanData(allocations = listOf(move("pot:Trip", 600_000)))
        val open = transfers(emptyList(), plan, "2027-01")
        assertEquals(listOf(false), open.map { it.done })
        val done = transfers(listOf(out("2026-12-29", "Savings/Trip", 600_000)), plan, "2027-01")
        assertEquals(listOf(true), done.map { it.done })
    }

    @Test fun transferBeforeMoveDoesNotCount() {
        val plan = PlanData(allocations = listOf(move("Investment", 600_000)))
        assertEquals(listOf(false), transfers(listOf(out("2026-12-27", "Investment", 600_000)), plan, "2027-01").map { it.done })
    }

    @Test fun oneTxSatisfiesOneMove() {
        // different places: a transfer to the Trip pot can't also count as investing
        val plan = PlanData(allocations = listOf(move("pot:Trip", 300_000, "Food & Drink"), move("Investment", 300_000, "Shopping", "2026-12-28 11:00:00")))
        val t = transfers(listOf(out("2026-12-29", "Savings/Trip", 300_000)), plan, "2027-01")
        assertEquals(listOf(true, false), t.map { it.done })
    }

    @Test fun moveFromPotNeedsMoneyBack() {
        val plan = PlanData(allocations = listOf(move("Shopping", 400_000, "pot:Emergency")))
        val back = Tx(1, "2026-12-30 09:00", "Income", "PLACE", "Savings/Emergency", 400_000, "B1", true, "")
        assertEquals(listOf(false), transfers(emptyList(), plan, "2027-01").map { it.done })
        assertEquals(listOf(true), transfers(listOf(back), plan, "2027-01").map { it.done })
    }

    @Test fun undoneMoveLeavesNoTodo() {
        val plan = PlanData(allocations = listOf(move("pot:Trip", 600_000), move("pot:Trip", -600_000, saved = "2026-12-28 10:05:00")))
        assertEquals(emptyList<Transfer>(), transfers(emptyList(), plan, "2027-01"))
    }

    @Test fun envelopeToEnvelopeIsNoTransfer() {
        assertEquals(emptyList<Transfer>(), transfers(emptyList(), PlanData(allocations = listOf(move("Shopping", 100_000))), "2027-01"))
    }

    // ---- 30% ----
    @Test fun investStatusUsesSalaryOfPeriod() {
        val s = investStatus(listOf(salary("2026-12-24", 10_000_000), out("2026-12-26", "Investment", 3_500_000)), "2027-01")
        assertEquals(10_000_000L, s.salary); assertEquals(35, s.percent)
    }

    @Test fun salaryFallsBackToLastPeriod() {
        assertEquals(10_000_000L, investStatus(listOf(salary("2026-11-25", 10_000_000)), "2027-01").salary)
    }

    @Test fun floorInLastWeekOnly() {
        val s = InvestStatus(10_000_000, 2_000_000)
        assertNull(nudge(s, null, emptyList(), d("2027-01-16"), jan))
        assertEquals(Nudge.Floor(1_000_000), nudge(s, null, emptyList(), d("2027-01-17"), jan))
    }

    @Test fun ceilingWhenEmergencyShort() {
        val s = InvestStatus(10_000_000, 3_500_000)
        val em = Goal(EMERGENCY, 10_000_000, "", 6_000_000)
        assertEquals(Nudge.Ceiling(60), nudge(s, em, emptyList(), d("2027-01-02"), jan))
        assertNull(nudge(s, em.copy(base = 10_000_000), emptyList(), d("2027-01-02"), jan))
    }

    @Test fun noSalaryHidesNudge() {
        assertNull(nudge(InvestStatus(0, 0), null, emptyList(), d("2027-01-20"), jan))
        assertEquals(0, InvestStatus(0, 0).percent)
    }

    @Test fun unassignedNegativeWhenBudgetsTooBig() {
        assertEquals(-1_000_000L, unassigned(10_000_000, PlanData(), emptyList(), d("2027-01-02"), mapOf("Food & Drink" to 8_000_000L, "Investment" to 3_000_000L)))
    }

    // ---- can I afford this? ----
    private val envs = listOf(
        Envelope("Food & Drink", 2_000_000, 0, 0, 0, 1_700_000, 0),   // 300k left
        Envelope("Transport", 1_000_000, 0, 0, 0, 200_000, 0),        // 800k left
    )
    private val goals = PlanData(goals = listOf(Goal("Trip", 5_000_000, "", 2_000_000), Goal(EMERGENCY, 10_000_000, "", 5_000_000)))
    private val payday = d("2027-01-24")

    @Test fun affordOrder() {
        assertEquals(Verdict.FitsEnvelope("Food & Drink"), afford(250_000, "Food & Drink", envs, null, goals, emptyList(), payday))
        assertEquals(Verdict.FitsFree("Transport", 200_000), afford(500_000, "Food & Drink", envs, null, goals, emptyList(), payday))
        assertEquals(Verdict.FromPot("Trip"), afford(1_500_000, "Food & Drink", envs, "Trip", goals, emptyList(), payday))
        assertEquals(Verdict.DipsEmergency(20), afford(3_000_000, "Food & Drink", envs, "Trip", goals, emptyList(), payday))
        assertEquals(Verdict.NotThisPeriod(10_900_000, payday), afford(12_000_000, null, envs, null, goals, emptyList(), payday))
    }

    @Test fun salarySplitShowsEachBudgetInvestingAndWhatsLeft() {
        val split = salarySplit(10_000_000, PlanData(), emptyList(), d("2027-01-02"),
            mapOf("Shopping" to 1_000_000L, "Food & Drink" to 3_000_000L, "Food & Drink/Coffee" to 500_000L, "Investment" to 3_000_000L))
        assertEquals(listOf("Food & Drink" to 3_000_000L, "Shopping" to 1_000_000L, "Investing" to 3_000_000L, "Not budgeted" to 3_000_000L), split)
        assertEquals(10_000_000L, split.sumOf { it.second })
    }
}
