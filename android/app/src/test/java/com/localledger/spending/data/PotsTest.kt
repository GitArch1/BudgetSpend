package com.localledger.spending.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PotsTest {
    private fun out(day: String, cat: String, amt: Long) = Tx(1, "$day 10:00", "Transfer to BCA Account", "SAVINGS PLACE", cat, amt, "O$day$cat$amt", true, "")
    private fun back(day: String, cat: String, amt: Long) = Tx(1, "$day 10:00", "Income", "SAVINGS PLACE", cat, amt, "B$day$cat$amt", true, "")
    private val trip = Goal("Trip", 10_000_000, "", 1_000_000)

    @After fun reset() { Periods.starts = emptyList() }

    @Test fun potBalanceIsBasePlusOutMinusBack() {
        val txs = listOf(out("2026-12-01", "Savings/Trip", 2_000_000), back("2026-12-10", "Savings/Trip", 500_000))
        assertEquals(2_500_000L, potBalance(trip, txs))
    }

    @Test fun spendingPaidFromAPotLowersItAndSkipsTheBudget() {
        val paid = Tx(1, "2026-12-12 10:00", "QRIS Payment", "SHOP", "Shopping", 300_000, "P1", true, "", fromPot = "Trip")
        val txs = listOf(out("2026-12-01", "Savings/Trip", 2_000_000), paid)
        assertEquals(2_700_000L, potBalance(trip, txs))
        assertTrue(paid.isSpending)          // still spending in Reports
        assertFalse(paid.countsInBudget)     // but not against the monthly budget
        assertEquals(1_000_000L, potBalance(Goal("Other", 1, "", 1_000_000), txs))
    }

    @Test fun moneyBackIsNotIncome() {
        val txs = listOf(back("2026-12-24", "Salary", 10_000_000), back("2026-12-10", "Savings/Trip", 500_000))
        assertTrue(txs[1].isMoneyBack)
        assertEquals(10_000_000L, summarize(txs, "2026-12").income)
    }

    @Test fun savingsIsNotSpending() {
        val t = out("2026-12-01", "Savings/Trip", 2_000_000)
        assertFalse(t.isSpending)
        assertTrue(summarize(listOf(t), "2026-12").byCategory.isEmpty())
    }

    @Test fun streakCountsRealTransfers() {
        val plan = PlanData(goals = listOf(trip))
        val txs = listOf(out("2026-11-05", "Savings/Trip", 100_000), out("2026-12-05", "Savings/Trip", 100_000))
        assertEquals(2, goalStreak(plan, txs, LocalDate.of(2026, 12, 10)))
        assertEquals(mapOf("2026-11" to 100_000L, "2026-12" to 100_000L), goalDepositsByMonth(plan, txs))
    }

    @Test fun deletedGoalTransactionsDontCount() {
        val plan = PlanData(goals = listOf(trip))
        val txs = listOf(out("2026-12-05", "Savings/Old", 9_000_000))
        assertEquals("Trip", nextMilestone(plan, txs)?.goal?.name)
        assertNull(goalDepositsByMonth(plan, txs)["2026-12"])
    }

    @Test fun renamedGoalKeepsBalance() {
        val before = listOf(out("2026-12-01", "Savings/Trip", 2_000_000))
        val after = before.map { it.copy(category = "Savings/Bali") }
        assertEquals(potBalance(trip, before), potBalance(trip.copy(name = "Bali"), after))
    }

    @Test fun paceUsesRealBalance() {
        val plan = PlanData(goals = listOf(Goal("Trip", 3_000_000, "Feb 2027", 0)))
        val txs = listOf(out("2026-11-05", "Savings/Trip", 1_000_000))
        // Dec period: 2M left over Dec, Jan, Feb → 666,667 a period
        assertEquals(666_667L, goalSetAside(plan, txs, LocalDate.of(2026, 12, 10))["Trip"])
    }

    @Test fun valueUpdatesSetWorthAndTakingOutKeepsTheGainPercent() {
        val gold = Goal("Gold", 50_000_000, "", 0, listOf(GoalEntry("2026-07-01", "value", 12_000_000), GoalEntry("2026-08-01", "out", 6_000_000)))
        val run = goalRun(gold, listOf(out("2026-06-01", "Savings/Gold", 10_000_000)))
        assertEquals(6_000_000L, run.value)
        assertEquals(5_000_000L, run.putIn)           // half taken out, so half of what went in: still +20%
        assertEquals(listOf("Added", "Value update", "Taken out"), run.events.map { it.label })
        assertEquals(6_000_000L, potBalance(gold, listOf(out("2026-06-01", "Savings/Gold", 10_000_000))))
    }

    @Test fun anUndoLineCancelsOneMatchingEntry() {
        val v = GoalEntry("2026-07-01", "value", 12_000_000)
        assertEquals(listOf(v), applyUndos(listOf(v, v, GoalEntry("2026-07-01", "undo:value", 12_000_000))))
        assertEquals(emptyList<GoalEntry>(), applyUndos(listOf(GoalEntry("2026-07-02", "out", 5), GoalEntry("2026-07-02", "undo:out", 5))))
    }
}
