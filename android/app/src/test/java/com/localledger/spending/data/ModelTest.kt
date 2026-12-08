package com.localledger.spending.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {
    private fun tx(row: Int, date: String, cat: String, amt: Long, reviewed: Boolean = true, type: String = "QRIS Payment") =
        Tx(row, date, type, "P$row", cat, amt, "R$row", reviewed, "")

    private val txs = listOf(
        tx(2, "2026-11-01 10:21", "Food & Drink", 115_000),
        tx(3, "2026-11-20 14:20", "Investment", 24_450_000),
        tx(4, "2026-11-19 08:49", "Transfer to People", 500_000),
        tx(5, "2026-11-29 18:01", "Food & Drink/Coffee", 22_000, reviewed = false),
        tx(6, "2026-11-23 23:26", "Shopping", 568_480, reviewed = false),
        tx(7, "2026-10-31 09:00", "Shopping", 1_000),
        tx(8, "2026-11-25 09:00", "Salary", 10_000_000, type = "Income"),
        tx(9, "2026-11-26 09:00", "", 300_000, type = OWN_TRANSFER),
    )

    @Test fun `spending leaves out investments, transfers, income, own transfers and other months`() {
        val s = summarize(txs, "2026-11")
        assertEquals(705_480L, s.spent)
        assertEquals(10_000_000L, s.income)
        assertEquals(24_450_000L, s.invested)
        assertEquals(500_000L, s.sentToPeople)
        assertEquals(listOf("Shopping", "Food & Drink"), s.byCategory.map { it.name })
    }

    @Test fun `a parent category includes its subcategories`() {
        assertEquals(137_000L, spentIn(txs, "Food & Drink", "2026-11"))
        assertEquals(22_000L, spentIn(txs, "Food & Drink/Coffee", "2026-11"))
        assertEquals(0L, spentIn(txs, "Food & Drink/Coffee", "2026-10"))
    }

    @Test fun `category tree adds missing parents at any depth`() {
        val t = categoryTree(listOf("Food & Drink/Meals/Restaurants", "Shopping", "Food & Drink/Coffee"))
        assertEquals(listOf("Food & Drink", "Shopping"), t.map { it.path })
        val food = t.first()
        assertEquals(listOf("Food & Drink/Coffee", "Food & Drink/Meals"), food.children.map { it.path })
        assertEquals("Restaurants", food.children[1].children.single().name)
        assertEquals(2, food.children[1].children.single().depth)
    }

    @Test fun `month review leftover and carry over`() {
        val plan = PlanData(
            budgets = mapOf("Food & Drink" to 3_000_000, "Shopping" to 500_000, "Food & Drink/Coffee" to 100_000),
            allocations = listOf(Allocation("2026-11", CARRY_OVER, 200_000), Allocation("2026-11", "Gold", 50_000)),
            goals = listOf(Goal("Gold", 1_000_000, "2027-12", 100_000)),
        )
        val r = monthReview(txs, plan, "2026-11").associateBy { it.category }
        assertEquals(3_000_000L - 137_000L, r.getValue("Food & Drink").left)
        assertEquals(500_000L - 568_480L, r.getValue("Shopping").left)
        assertEquals(3_500_000L, monthBudgetTotal(plan, "2026-11"))           // sub-budgets don't add up twice
        assertEquals(3_700_000L, monthBudgetTotal(plan, "2026-12"))           // + carried over from November
        assertEquals(100_000L, potBalance(plan.goals.single(), txs))           // allocations no longer fill pots
        assertEquals(1_540_000L, budgetForPeriod(6_600_000, Period.Week, "2026-11"))
    }

    @Test fun `investment has its own amount for a target but never counts as spending`() {
        assertEquals(24_450_000L, movedIn(txs, "Investment", "2026-11"))
        assertEquals(0L, spentIn(txs, "Investment", "2026-11"))
        assertEquals(137_000L, movedIn(txs, "Food & Drink", "2026-11"))   // same as spentIn for spending categories
        assertEquals(0L, movedIn(txs, "Salary", "2026-11"))               // income never counts
    }

    @Test fun `change vs last month, same days when the month is in progress`() {
        val t = listOf(tx(30, "2026-10-05 10:00", "Shopping", 100_000), tx(31, "2026-10-25 10:00", "Shopping", 100_000),
            tx(32, "2026-11-04 10:00", "Shopping", 150_000))
        assertEquals(-25, changeVsLastMonth(t, "2026-11"))           // 150k vs 200k for the whole month
        assertEquals(50, changeVsLastMonth(t, "2026-11", uptoDay = 10)) // 150k vs 100k for days 1–10
        assertNull(changeVsLastMonth(t, "2026-10"))                  // no September data
    }

    @Test fun `left to spend uses main-category budgets only, subcategories are a breakdown`() {
        val plan = PlanData(budgets = mapOf("Food & Beverages" to 2_500_000, "Food & Beverages/Eating Out" to 1_500_000,
            "Food & Beverages/Coffee" to 350_000, "Transport" to 1_500_000, "Transport/Fuel" to 600_000, "Lifestyle" to 1_950_000))
        assertEquals(5_950_000L, monthBudgetTotal(plan, "2026-12"))
        assertEquals(1_850_000L, splitBudget(plan, "Food & Beverages"))
        assertEquals(0L, splitBudget(plan, "Lifestyle"))
    }

    @Test fun `review queue is unreviewed rows, newest first`() {
        assertEquals(listOf(5, 6), reviewQueue(txs).map { it.row })
    }

    @Test fun formatting() {
        assertEquals("Rp 5,542,002", rupiah(5_542_002))
        assertEquals("Rp 2.75M", rupiahShort(2_747_681))
        assertEquals("Rp 524k", rupiahShort(523_700))
        assertEquals("November 2026", monthLabel("2026-11"))
        assertEquals("2026-12", nextMonth("2026-11"))
        assertEquals("2026-11", latestMonth(txs))
    }

    @Test fun `category order wins over A to Z, deleted categories leave the list unless still used`() {
        val t = categoryTree(listOf("Shopping", "Food & Drink", "Food & Drink/Coffee", "Food & Drink/Meals"),
            mapOf("Shopping" to 0, "Food & Drink" to 1, "Food & Drink/Meals" to 0))
        assertEquals(listOf("Shopping", "Food & Drink"), t.map { it.path })
        assertEquals(listOf("Food & Drink/Meals", "Food & Drink/Coffee"), t[1].children.map { it.path })
        val plan = PlanData(categories = listOf("Health", "Health/Gym", "Travel"), removed = setOf("Health"))
        assertEquals(listOf("Travel"), allCategories(emptyList(), plan, emptyList()))
        assertEquals(listOf("Travel", "Health/Gym"), allCategories(emptyList(), plan, listOf(tx(20, "2026-11-02 10:00", "Health/Gym", 1))))
    }

    @Test fun `deleting a category sends its transactions to Uncategorized`() {
        assertEquals("", remapAfterRemoval("Food & Drink/Coffee", "Food & Drink/Coffee"))
        assertEquals("", remapAfterRemoval("Food & Drink/Coffee/Latte", "Food & Drink/Coffee"))
        assertEquals("", remapAfterRemoval("Transport/Parking", "Transport"))
        assertNull(remapAfterRemoval("Food & Drink/Coffeehouse", "Food & Drink/Coffee"))
        assertNull(remapAfterRemoval("Shopping", "Transport"))
    }

    @Test fun `chart buckets follow the pay period`() {
        val t = { d: String, amt: Long -> Tx(1, "$d 09:00", "QRIS Payment", "x", "Food", amt, "R$d", true, "") }
        val p = java.time.LocalDate.of(2026, 11, 28)..java.time.LocalDate.of(2026, 12, 27)
        val list = listOf(t("2026-11-29", 100), t("2026-12-28", 50), t("2026-11-27", 7))     // only 29 Nov is inside
        val d = spendingBuckets(list, "2026-12", byWeek = false, range = p)
        assertEquals(30, d.size); assertEquals(100L, d[1]); assertEquals(100L, d.sum())
        assertEquals(listOf(100L, 0L, 0L, 0L, 0L), spendingBuckets(list, "2026-12", byWeek = true, range = p))   // 30 days -> 5 weeks
        assertEquals(2, dayIndex("2026-11-29", p))
    }

    @Test fun `chart buckets by week and day, with a category filter`() {
        val w = spendingBuckets(txs, "2026-11", byWeek = true)
        assertEquals(listOf(115_000L, 0L, 0L, 568_480L, 22_000L), w)                 // 1–7, 8–14, 15–21, 22–28, 29–30
        assertEquals(listOf(0L, 0L, 0L, 568_480L, 0L), spendingBuckets(txs, "2026-11", true, "Shopping"))
        val d = spendingBuckets(txs, "2026-11", byWeek = false)
        assertEquals(30, d.size); assertEquals(22_000L, d[28])
        assertEquals(4, bucketOf(29, "2026-11", true)); assertEquals(4, bucketOf(31, "2026-12", true))
    }

    @Test fun `sheet id from a link or a bare id`() {
        val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789-_abcd"
        assertEquals(id, sheetIdFrom("https://docs.google.com/spreadsheets/d/$id/edit?pli=1#gid=0"))
        assertEquals(id, sheetIdFrom("  $id "))
        assertNull(sheetIdFrom("not a link"))
    }

    @Test fun summarizeByPeriodUsesSalaryCycle() {
        Periods.starts = listOf(java.time.LocalDate.of(2026, 12, 24))
        try {
            val t = listOf(Tx(1, "2026-12-26 12:00", "QRIS Payment", "Shop", "Food & Drink", 70_000, "P1", true, ""))
            assertEquals(70_000L, summarize(t, "2027-01").spent)
            assertEquals(0L, summarize(t, "2026-12").spent)
            assertEquals(70_000L, summarize(t, "2026-12", byPeriod = false).spent)
            assertEquals(listOf("2027-01"), months(t))
            assertEquals(listOf("2026-12"), months(t, byPeriod = false))
            assertEquals(70_000L, spentIn(t, "Food & Drink", "2027-01"))
        } finally { Periods.starts = emptyList() }
    }

    @Test fun changeVsLastPeriodComparesSameDaysSinceStart() {
        Periods.starts = listOf(java.time.LocalDate.of(2026, 11, 25), java.time.LocalDate.of(2026, 12, 24))
        try {
            fun t(d: String, a: Long) = Tx(1, "$d 12:00", "QRIS Payment", "Shop", "Food & Drink", a, "C$d", true, "")
            // day 3 of each period: Nov 25–27 vs Dec 24–26; Nov 30 is past day 3 and is left out
            val txs = listOf(t("2026-11-26", 100_000), t("2026-11-30", 900_000), t("2026-12-25", 150_000))
            assertEquals(50, changeVsLastMonth(txs, "2027-01", uptoDay = 3))
        } finally { Periods.starts = emptyList() }
    }
}
