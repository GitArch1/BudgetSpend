package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class MilestoneStepTest {
    @Test fun steps() {
        assertEquals(0, reachedStep(0, 1000))
        assertEquals(0, reachedStep(249, 1000))
        assertEquals(25, reachedStep(250, 1000))
        assertEquals(75, reachedStep(999, 1000))
        assertEquals(100, reachedStep(1000, 1000))
        assertEquals(100, reachedStep(5000, 1000))   // over target stays at 100
        assertEquals(0, reachedStep(500, 0))         // no target: never celebrates
    }
}
