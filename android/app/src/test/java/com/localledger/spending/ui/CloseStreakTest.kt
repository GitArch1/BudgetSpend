package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CloseStreakTest {
    private val today = LocalDate.parse("2026-12-08")
    private fun days(vararg back: Int) = back.map { today.minusDays(it.toLong()).toString() }.toSet()

    @Test fun countsBackFromToday() = assertEquals(3, closeStreak(days(0, 1, 2, 4), today))
    @Test fun todayStillOpenKeepsYesterdaysChain() = assertEquals(2, closeStreak(days(1, 2), today))
    @Test fun gapBreaksIt() = assertEquals(0, closeStreak(days(2, 3), today))
    @Test fun bestIsLongestRun() = assertEquals(4, bestStreak(days(0, 1, 5, 6, 7, 8)))
}
