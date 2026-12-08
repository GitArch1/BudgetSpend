package com.localledger.spending.ui

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class ThousandsTest {
    @Test fun groupsDigits() {
        assertEquals("", Thousands.format(""))
        assertEquals("999", Thousands.format("999"))
        assertEquals("1,000", Thousands.format("1000"))
        assertEquals("1,500,000", Thousands.format("1500000"))
        assertEquals("12,345.5", Thousands.format("12345.5"))
    }

    @Test fun cursorMapsBothWays() {
        val t = Thousands.filter(AnnotatedString("1500000"))
        val m = t.offsetMapping
        for (o in 0..7) assertEquals(o, m.transformedToOriginal(m.originalToTransformed(o)))
        assertEquals(9, m.originalToTransformed(7))
        assertEquals(1, m.originalToTransformed(1))   // cursor stays before the comma
        assertEquals(3, m.originalToTransformed(2))
    }
}
