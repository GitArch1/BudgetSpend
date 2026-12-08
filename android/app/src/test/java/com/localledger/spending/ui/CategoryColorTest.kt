package com.localledger.spending.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryColorTest {
    @Test fun everyRootGetsItsOwnColour() {
        val roots = listOf("Food & Drink", "Shopping", "Groceries", "Transport", "Bills", "Health")
        LL.assign(roots)
        assertEquals(roots.size, roots.map { LL.category(it) }.distinct().size)
    }
    @Test fun ninthAndLaterFoldIntoOther() {
        val roots = (1..10).map { "C$it" }
        LL.assign(roots)
        assertEquals(LL.Other, LL.category("C9"))
        assertEquals(8, roots.take(8).map { LL.category(it) }.distinct().size)
    }
}
