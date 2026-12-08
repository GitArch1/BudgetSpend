package com.localledger.spending.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class StorageTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun budgetChangeAppliesFromItsDate() {
        val plan = PlanData(budgetLog = listOf(
            BudgetEntry("Food", 2_000_000, parseStamp("2026-11-01 00:00:00")),
            BudgetEntry("Food", 3_000_000, parseStamp("2026-12-30 08:00:00"))))
        assertEquals(2_000_000L, budgetsAt(plan, d("2026-12-23"))["Food"])
        assertEquals(3_000_000L, budgetsAt(plan, d("2027-01-24"))["Food"])
    }

    @Test fun unparseableStampCountsAsEarliest() {
        assertNull(parseStamp("garbage"))
        val plan = PlanData(budgetLog = listOf(
            BudgetEntry("Food", 2_000_000, parseStamp("2026-11-01 00:00:00")),
            BudgetEntry("Food", 1_000_000, parseStamp("garbage"))))
        assertEquals(2_000_000L, budgetsAt(plan, d("2026-12-23"))["Food"])
    }

    @Test fun zeroBudgetDropsCategory() {
        val plan = PlanData(budgetLog = listOf(
            BudgetEntry("Food", 2_000_000, parseStamp("2026-11-01 00:00:00")),
            BudgetEntry("Food", 0, parseStamp("2026-11-02 00:00:00"))))
        assertNull(budgetsAt(plan, d("2026-12-23"))["Food"])
    }

    @Test fun localeStampParses() {
        assertEquals(LocalDateTime.of(2026, 12, 4, 23, 0), parseStamp("12/4/2026 23:00:00"))
        assertEquals(LocalDateTime.of(2026, 12, 4, 0, 0), parseStamp("2026-12-04"))
    }

    @Test fun movesAreAllKept() {
        val rows = listOf(
            listOf("2027-01", "pot:Trip", "600000", "2027-01-02 10:00:00", "Food"),
            listOf("2027-01", "Investment", "200000", "2027-01-03 10:00:00", "Food"),
            listOf("2027-01", "Trip", "100", "2027-01-01 10:00:00"),
            listOf("2027-01", "Trip", "300", "2027-01-05 10:00:00"),
        )
        val a = parseAllocations(rows)
        assertEquals(listOf("pot:Trip", "Investment"), a.filter { it.from.isNotEmpty() }.map { it.dest })
        assertEquals(listOf(300L), a.filter { it.from.isEmpty() }.map { it.amount })
        assertEquals("2027-01-02 10:00:00", a.first().saved)
    }

    @Test fun reverseMoveIsNegativeAllowed() {
        val a = parseAllocations(listOf(listOf("2027-01", "pot:Trip", "-600000", "2027-01-04 10:00:00", "Food")))
        assertEquals(-600_000L, a.single().amount)
    }

    @Test fun potEndpoint() {
        assertEquals("Trip", potOf("pot:Trip"))
        assertNull(potOf("Food"))
    }
}
