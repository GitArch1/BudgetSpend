package com.localledger.spending.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Findings of the final review, each pinned by a test. */
class ReviewFixesTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun out(day: String, cat: String, amt: Long) = Tx(1, "$day 10:00", "Transfer to BCA Account", "PLACE", cat, amt, "O$day$cat$amt", true, "")
    private fun salary(day: String, amt: Long) = Tx(1, "$day 09:00", "Income", "EMPLOYER", "Salary", amt, "S$day", true, "")

    @After fun reset() { Periods.starts = emptyList() }

    @Test fun transferMadeAfterPaydayCounts() {
        Periods.starts = listOf(d("2026-11-25"), d("2026-12-24"), d("2027-01-24"), d("2027-02-24"))
        val plan = PlanData(allocations = listOf(Allocation("2027-01", "pot:Trip", 600_000, "Food & Drink", "2027-01-25 08:00:00")))
        assertEquals(listOf(true), transfers(listOf(out("2027-01-25", "Savings/Trip", 600_000)), plan, "2027-01").map { it.done })
        // two periods later is too late to be this move's transfer
        assertEquals(listOf(false), transfers(listOf(out("2027-02-26", "Savings/Trip", 600_000)), plan, "2027-01").map { it.done })
    }

    @Test fun earlySalaryCountsForNextPeriod() {
        val txs = listOf(salary("2026-11-25", 10_000_000), salary("2026-12-18", 10_000_000))
        Periods.starts = periodStarts(txs, d("2026-12-30"))
        assertEquals(10_000_000L, investStatus(txs, "2026-12").salary)
        assertEquals(10_000_000L, investStatus(txs, "2027-01").salary)
    }

    @Test fun periodCacheClearsWhenStartsChange() {
        Periods.starts = listOf(d("2026-12-24"))
        assertEquals("2027-01", Periods.key("2026-12-26"))
        Periods.starts = listOf(d("2026-12-27"))
        assertEquals("2026-12", Periods.key("2026-12-26"))
    }

    @Test fun oneTransferSettlesMovesToSamePot() {
        Periods.starts = listOf(d("2026-11-25"), d("2026-12-24"))
        val plan = PlanData(allocations = listOf(
            Allocation("2027-01", "pot:Trip", 600_000, "Food & Drink", "2026-12-28 10:00:00"),
            Allocation("2027-01", "pot:Trip", 400_000, "Shopping", "2026-12-28 10:01:00")))
        val t = transfers(listOf(out("2026-12-29", "Savings/Trip", 1_000_000)), plan, "2027-01")
        assertTrue(t.isNotEmpty() && t.all { it.done })
        assertEquals(1_000_000L, t.sumOf { it.move.amount })
    }

    @Test fun renameKeepsBudgetHistory() {
        val log = listOf(BudgetEntry("Food", 2_000_000, parseStamp("2026-11-01 00:00:00")))
        val renamed = log + renamedBudgetRows(log, "Food", "Meals") + BudgetEntry("Food", 0, parseStamp("2027-02-01 00:00:00"))
        val plan = PlanData(budgetLog = renamed)
        assertEquals(2_000_000L, budgetsAt(plan, d("2027-01-23"))["Meals"])
        assertEquals(null, budgetsAt(plan, d("2027-02-23"))["Food"])
    }
}
