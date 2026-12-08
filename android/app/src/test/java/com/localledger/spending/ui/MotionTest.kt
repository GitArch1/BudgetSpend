package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test fun `rubber band follows less the further you pull, never past the dimension`() {
        assertEquals(0f, rubberband(0f, 64f), 0f)
        val a = rubberband(20f, 64f); val b = rubberband(200f, 64f)
        assertTrue(a > 0f && a < 20f)                 // resists from the first pixel
        assertTrue(b > a && b < 64f)                  // keeps moving, but less and less
        assertEquals(-a, rubberband(-20f, 64f), 0.001f) // same both directions
    }
}
