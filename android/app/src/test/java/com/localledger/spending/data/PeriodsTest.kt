package com.localledger.spending.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PeriodsTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun salary(day: String) = Tx(1, "$day 09:00", "Income", "PT EMPLOYER", "Salary", 10_000_000, "S$day", true, "")
    private fun spend(day: String) = Tx(1, "$day 12:00", "QRIS Payment", "Shop", "Food & Drink", 50_000, "Q$day", true, "")

    @Test fun salaryOn24thStartsJanuaryPeriod() {
        val starts = periodStarts(listOf(spend("2026-12-01"), salary("2026-12-24")), d("2026-12-28"))
        assertEquals("2027-01", periodKeyOf(d("2026-12-24"), starts))
        assertEquals("2026-12", periodKeyOf(d("2026-12-23"), starts))
    }

    @Test fun noSalaryBy26thFallsBackTo25th() {
        val txs = listOf(spend("2026-12-01"))
        assertEquals(listOf(d("2026-12-25")), periodStarts(txs, d("2026-12-26")))
        val early = periodStarts(txs, d("2026-12-25"))
        assertEquals(emptyList<LocalDate>(), early)
        assertEquals("2026-12", periodKeyOf(d("2026-12-25"), early))
    }

    @Test fun earlySalaryBefore20thIsIgnored() {
        val starts = periodStarts(listOf(salary("2026-12-19")), d("2027-01-02"))
        assertEquals(d("2026-12-25"), starts.first())
    }

    @Test fun secondSalarySameMonthMakesOnePeriod() {
        val starts = periodStarts(listOf(salary("2026-12-24"), salary("2026-12-29")), d("2026-12-30"))
        assertEquals(listOf(d("2026-12-24")), starts)
    }

    @Test fun noSalaryAtAll() {
        val starts = periodStarts(listOf(spend("2026-10-02"), spend("2026-11-10"), spend("2026-12-03")), d("2026-12-30"))
        assertEquals(listOf(d("2026-10-25"), d("2026-11-25"), d("2026-12-25")), starts)
    }

    @Test fun rangeEndsDayBeforeNextStart() {
        val starts = listOf(d("2026-11-25"), d("2026-12-24"))
        assertEquals(d("2026-11-25")..d("2026-12-23"), periodRange("2026-12", starts))
        assertEquals(d("2027-01-24"), periodRange("2027-01", starts).endInclusive)
    }

    @Test fun txPeriodFollowsStarts() {
        Periods.starts = listOf(d("2026-12-24"))
        assertEquals("2027-01", spend("2026-12-26").period)
        assertEquals("2026-12", spend("2026-12-26").month)
        Periods.starts = emptyList()
    }

    @Test fun noStartsMeansCalendarMonth() {
        assertEquals(d("2026-11-01")..d("2026-11-30"), periodRange("2026-11", emptyList()))
    }
}
