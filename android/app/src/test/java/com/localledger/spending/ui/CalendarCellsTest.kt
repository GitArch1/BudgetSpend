package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalendarCellsTest {
    @Test fun calendarCellsFollowThePeriod() {
        val c = calendarCells(LocalDate.of(2026, 11, 28)..LocalDate.of(2026, 12, 27))   // 28 Nov 2026 is a Saturday
        assertEquals(5, c.takeWhile { it == null }.size)
        assertEquals(LocalDate.of(2026, 11, 28), c[5]); assertEquals(LocalDate.of(2026, 12, 27), c.last()); assertEquals(30 + 5, c.size)
    }
}
