package com.localledger.spending.ui

/** How a category's payments are sorted on its detail screen. */
internal enum class SortBy(val label: String) { Date("Date"), Amount("Amount"), Payee("Payee") }
