package com.localledger.spending.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class InsightsTest {
    private fun tx(date: String, payee: String, amt: Long, cat: String = "Bills") = Tx(1, date, "QRIS Payment", payee, cat, amt, "R$date$payee", true, "")
    private val pln = Bill("PLN electricity", 450_000, 5, true)
    private val net = Bill("IndiHome internet", 385_000, 10, true)

    @Test fun billMatchesItsPayment() {
        val today = LocalDate.of(2026, 12, 8)
        val txs = listOf(tx("2026-12-04 09:00", "PT PLN (PERSERO)", 470_000))   // 4% off, 1 day early
        val w = waitingBills(txs, listOf(pln, net), today)
        assertEquals(listOf("IndiHome internet"), w.map { it.bill.name })
        assertEquals(LocalDate.of(2026, 12, 10), w[0].due)
        assertEquals(false, w[0].overdue)
    }

    @Test fun wrongAmountOrPayeeDoesNotMatch() {
        val today = LocalDate.of(2026, 12, 20)
        val txs = listOf(tx("2026-12-05 09:00", "PLN", 900_000), tx("2026-12-10 09:00", "Tokopedia", 385_000))
        val w = waitingBills(txs, listOf(pln, net), today)
        assertEquals(2, w.size)
        assertTrue(w.all { it.overdue })
    }

    @Test fun billsOutsideEnvelopesAreGroupedByCategory() {
        val w = waitingBills(emptyList(), listOf(pln.copy(category = "Bills/Electricity"), net.copy(category = ""), Bill("Ojek", 500_000, 20, true, "Transport")), LocalDate.of(2026, 12, 1))
        val out = billsOutside(w, setOf("Transport"))
        assertEquals(setOf("Bills", "Uncategorized"), out.keys)
        assertEquals(pln.amount, out["Bills"])
    }

    @Test fun waitingBillsCountInTheirCategory() {
        val w = waitingBills(emptyList(), listOf(pln.copy(category = "Bills/Electricity"), net.copy(category = "Bills/Internet"), Bill("Ojek", 500_000, 20, true, "Transport")), LocalDate.of(2026, 12, 1))
        assertEquals(835_000L, billsAsideIn(w, "Bills"))
        assertEquals(450_000L, billsAsideIn(w, "Bills/Electricity"))
        assertEquals(500_000L, billsAsideIn(w, "Transport"))
        assertEquals(0L, billsAsideIn(w, "Bill"))
    }

    @Test fun genericWordsDoNotMatch() {
        assertEquals(false, payeeMatchesBill("SHOPEE PAYMENT", "Telkomsel postpaid payment"))
        assertEquals(true, payeeMatchesBill("TELKOMSEL HALO", "Telkomsel postpaid"))
    }

    @Test fun streakCountsMonthsInARow() {
        val g = Goal("Gold", 50_000_000, "", 0)
        val plan = PlanData(goals = listOf(g))
        val txs = listOf("2026-09", "2026-10", "2026-11", "2026-07").map { tx("$it-05 09:00", "Bank", 100, "Savings/Gold") }
        assertEquals(3, goalStreak(plan, txs, LocalDate.of(2026, 12, 3)))      // nothing in Dec yet: counts Nov, Oct, Sep
        assertEquals(0, goalStreak(plan, txs, LocalDate.of(2027, 2, 1)))
    }

    @Test fun nextMilestoneIsTheClosest() {
        val a = Goal("A", 1_000, "", 490); val b = Goal("B", 10_000, "", 1_000)
        val m = nextMilestone(PlanData(goals = listOf(a, b)), emptyList())!!
        assertEquals("A", m.goal.name); assertEquals(50, m.step); assertEquals(10L, m.left)
        assertNull(nextMilestone(PlanData(goals = listOf(Goal("Done", 100, "", 100))), emptyList()))
    }

    @Test fun goalSetAsideSpreadsWhatsLeft() {
        val car = Goal("Car", 1_300, "Dec 2026", 100)      // 1,200 left over Nov+Dec -> 600 a month
        val free = Goal("Trip", 5_000, "someday", 0)       // no readable deadline: nothing set aside
        val plan = PlanData(goals = listOf(car, free))
        assertEquals(mapOf("Car" to 400L), goalSetAside(plan, listOf(tx("2026-11-03 09:00", "Bank", 200, "Savings/Car")), LocalDate.of(2026, 11, 15)))
        assertEquals(java.time.YearMonth.of(2027, 6), goalDeadline(" Jun 2027"))
    }

    @Test fun incomeCategoriesAreNeverSpending() {
        assertEquals(false, tx("2026-11-01 09:00", "PT Kantor", 5_000_000, "Salary").isSpending)
        assertEquals(true, isIncomeCategory("Income/Freelance"))
        assertEquals(false, isIncomeCategory("Food & Drink"))
        assertEquals(1_000L, monthBudgetTotal(PlanData(budgets = mapOf("Food & Drink" to 1_000, "Salary" to 9_000)), "2026-11"))
    }

    @Test fun trendSeriesGroupsByPeriod() {
        val txs = listOf(tx("2026-11-28 10:00", "x", 100, "Food"), tx("2026-12-03 10:00", "x", 50, "Food"))
        val periodOf = { d: String -> if (d >= "2026-11-28") "2026-12" else d.take(7) }
        val s = trendSeries(txs, Gran.Month, LocalDate.of(2026, 12, 10), 2, periodOf) { true }
        assertEquals(listOf(0L, 150L), s.map { it.amount })
    }

    @Test fun monthlySeriesAndSlope() {
        val txs = listOf(tx("2026-10-02 10:00", "x", 100, "Food"), tx("2026-11-02 10:00", "x", 200, "Food"), tx("2026-11-03 10:00", "x", 50, "Shopping"))
        val s = trendSeries(txs, Gran.Month, LocalDate.of(2026, 11, 30), 3) { it.root == "Food" }
        assertEquals(listOf(0L, 100L, 200L), s.map { it.amount })
        assertEquals(100.0, slope(s.map { it.amount }), 0.001)
        val w = trendSeries(txs, Gran.Week, LocalDate.of(2026, 11, 4), 2) { true }
        assertEquals(250L, w.last().amount)   // week of Mon 2 Nov
    }

    @Test fun aPaymentLinkedByHandSettlesItsBill() {
        val bill = Bill("PLN electricity", 450_000, 5, true, "Bills & Utilities")
        val today = LocalDate.parse("2026-12-06")
        val paid = Tx(1, "2026-12-04 10:00", "QRIS Payment", "TOKOPEDIA", "Bills & Utilities", 455_000, "X1", true, "", paysBill = "PLN electricity")
        assertEquals(1, waitingBills(listOf(paid.copy(paysBill = "")), listOf(bill), today).size)
        assertEquals(0, waitingBills(listOf(paid), listOf(bill), today).size)
    }

    @Test fun aLinkedPaymentBelowTheBillLeavesTheRestWaiting() {
        val bill = Bill("PLN electricity", 450_000, 5, true, "Bills & Utilities")
        val today = LocalDate.parse("2026-12-06")
        fun paid(amt: Long, day: String = "2026-12-04") = Tx(1, "$day 10:00", "QRIS Payment", "TOKOPEDIA", "Bills & Utilities", amt, "X$amt$day", true, "", paysBill = "PLN electricity")
        assertEquals(150_000L, waitingBills(listOf(paid(300_000)), listOf(bill), today).single().bill.amount)
        assertEquals(0, waitingBills(listOf(paid(600_000)), listOf(bill), today).size)          // more than the bill: settled
        assertEquals(0, waitingBills(listOf(paid(450_000, "2026-12-01")), listOf(bill), today).size) // early in the month still counts
    }

    @Test fun billPaymentsAreLinkedOrMatchedNewestFirst() {
        val bill = Bill("PLN electricity", 450_000, 5, true)
        val linked = Tx(1, "2026-12-04 10:00", "QRIS Payment", "TOKOPEDIA", "Bills", 300_000, "L", true, "", paysBill = "PLN electricity")
        val matched = Tx(1, "2026-11-05 10:00", "QRIS Payment", "PLN", "Bills", 455_000, "M", true, "")
        val other = Tx(1, "2026-11-06 10:00", "QRIS Payment", "PLN", "Bills", 455_000, "O", true, "", paysBill = "Internet")
        assertEquals(listOf("L", "M"), billPayments(listOf(matched, linked, other), bill).map { it.ref })
    }

    @Test fun aPaymentMarkedNotABillNeverMatches() {
        val bill = Bill("PLN electricity", 450_000, 5, true)
        val t = Tx(1, "2026-12-04 10:00", "QRIS Payment", "PLN", "Bills", 450_000, "N", true, "", paysBill = NOT_A_BILL)
        assertEquals(emptyList<Tx>(), billPayments(listOf(t), bill))
        assertEquals(1, waitingBills(listOf(t), listOf(bill), LocalDate.parse("2026-12-06")).size)
    }
}
