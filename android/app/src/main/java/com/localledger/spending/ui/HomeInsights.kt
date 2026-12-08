package com.localledger.spending.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.localledger.spending.data.Periods
import com.localledger.spending.data.Tx
import com.localledger.spending.data.rupiahShort
import com.localledger.spending.data.monthName
import com.localledger.spending.data.movedIn
import com.localledger.spending.data.investStatus
import com.localledger.spending.data.rupiah
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import java.time.DayOfWeek
import java.time.LocalDate

// ---------- what Worth knowing says (pure, tested in WorthKnowingTest) ----------

/** The last 7 days of budget spending (oldest first, today last) and what a usual day costs (average of the 28 days before them). */
data class Week(val days: List<Long>, val usualDay: Long) {
    val total get() = days.sum()
    val usualWeek get() = usualDay * 7
}

private fun spendByDay(txs: List<Tx>): Map<String, Long> =
    txs.filter { it.countsInBudget }.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.amount } }

fun lastWeek(txs: List<Tx>, today: LocalDate): Week {
    val by = spendByDay(txs)
    val days = (6 downTo 0).map { by[today.minusDays(it.toLong()).toString()] ?: 0L }
    val before = (7 until 35).map { by[today.minusDays(it.toLong()).toString()] ?: 0L }
    return Week(days, before.sum() / before.size)
}

/** One line of Worth knowing: the finding, why it matters, and which colour/icon it wears. */
data class Insight(val text: String, val sub: String, val kind: Kind) { enum class Kind { Small, Repeat, Compare, Weekday, Invest, Joy, Regret } }

const val SMALL_LIMIT = 100_000L

/**
 * Findings for period [key] up to [today], most useful first. Each one appears only when it has something to say:
 * small payments (5+ under Rp 100k), a payee paid 3+ times, this period vs the last one by the same day,
 * the dearest weekday over 8 weeks, and the share of salary invested.
 */
fun worthKnowing(txs: List<Tx>, key: String, today: LocalDate, budgets: Map<String, Long>, invest: com.localledger.spending.data.InvestStatus?): List<Insight> {
    val out = mutableListOf<Insight>()
    val now = txs.filter { it.countsInBudget && it.period == key && it.day <= today.toString() }
    val spent = now.sumOf { it.amount }

    val small = now.filter { it.amount < SMALL_LIMIT }
    if (small.size >= 5 && spent > 0)
        out += Insight("${small.size} payments under Rp 100k came to ${rupiahShort(small.sumOf { it.amount })}",
            "${small.sumOf { it.amount } * 100 / spent}% of what you've spent this month", Insight.Kind.Small)

    now.groupBy { it.payee.trim().uppercase() }.filterKeys { it.isNotBlank() }.maxByOrNull { (_, v) -> v.size * 1_000_000_000L + v.sumOf { it.amount } }
        ?.takeIf { it.value.size >= 3 }?.let { (_, v) ->
            val sum = v.sumOf { it.amount }
            val root = v.groupBy { it.root }.maxBy { it.value.size }.key
            val b = budgets[root] ?: 0
            out += Insight("${prettyPayee(v.first().payee)}: ${v.size} payments, ${rupiahShort(sum)}",
                if (b > 0) "${sum * 100 / b}% of your $root budget" else "${sum * 100 / spent.coerceAtLeast(1)}% of this month's spending", Insight.Kind.Repeat)
        }

    // same point in the previous period: as many days in as today is into this one
    val range = Periods.range(key)
    val dayN = java.time.temporal.ChronoUnit.DAYS.between(range.start, today)
    val prevKey = YearMonthKey.prev(key)
    val prevStart = Periods.range(prevKey).start
    val prev = txs.filter { it.countsInBudget && it.period == prevKey && it.day <= prevStart.plusDays(dayN).toString() }
    if (prev.isNotEmpty() && dayN >= 2) {
        val diff = spent - prev.sumOf { it.amount }
        val byCat = (now.map { it.root } + prev.map { it.root }).distinct().associateWith { c ->
            now.filter { it.root == c }.sumOf { it.amount } - prev.filter { it.root == c }.sumOf { it.amount } }
        val driver = (if (diff >= 0) byCat.maxByOrNull { it.value } else byCat.minByOrNull { it.value })?.key?.ifBlank { "Uncategorized" }
        val month = monthName(prevKey).substringBefore(' ')
        out += Insight(if (diff <= 0) "${rupiahShort(-diff)} less than this point in $month" else "${rupiahShort(diff)} more than this point in $month",
            driver?.let { "$it made most of the difference" } ?: "Same day of the month, compared", Insight.Kind.Compare)
    }

    // dearest weekday over the last 8 weeks
    val by = spendByDay(txs)
    val days = (1..56).map { today.minusDays(it.toLong()) }
    val avg = days.groupBy { it.dayOfWeek }.mapValues { (_, d) -> d.sumOf { by[it.toString()] ?: 0L } / d.size }
    val usual = days.sumOf { by[it.toString()] ?: 0L } / days.size
    avg.maxByOrNull { it.value }?.takeIf { usual > 0 && it.value * 10 >= usual * 13 }?.let { (dow, v) ->
        out += Insight("${dowName(dow)}s cost you most: ${rupiahShort(v)} on average", "${"%.1f".format(v.toDouble() / usual)}× your usual day", Insight.Kind.Weekday)
    }

    if (invest != null && invest.salary > 0 && invest.invested > 0) {
        val pct = invest.invested * 100 / invest.salary
        out += Insight("You invested $pct% of salary", if (pct >= 30) "Your rule is at least 30%. Done." else "${rupiahShort(invest.salary * 30 / 100 - invest.invested)} more reaches your 30% rule", Insight.Kind.Invest)
    }
    return out
}

/** "PT TOKOPEDIA / TOKOPEDIA" → "Tokopedia", "WARUNG SAMPLE" → "Warung Sample". */
internal fun prettyPayee(p: String): String = p.substringAfterLast(" / ").trim().removePrefix("PT ").lowercase()
    .split(' ').filter { it.isNotBlank() }.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

private fun dowName(d: DayOfWeek) = d.name.lowercase().replaceFirstChar { it.uppercase() }

private object YearMonthKey { fun prev(key: String) = java.time.YearMonth.parse(key).minusMonths(1).toString() }

// ---------- how it looks ----------

private fun Insight.Kind.look(): Pair<ImageVector, Color> = when (this) {
    Insight.Kind.Small -> LLIcons.List to LL.Amber
    Insight.Kind.Repeat -> LLIcons.Review to LL.category("Shopping")
    Insight.Kind.Compare -> LLIcons.Reports to LL.Pos
    Insight.Kind.Weekday -> LLIcons.Calendar to LL.Total
    Insight.Kind.Invest -> LLIcons.Plan to LL.category("Investment")
    Insight.Kind.Joy -> LLIcons.Check to LL.Pos
    Insight.Kind.Regret -> LLIcons.Repeat to LL.Amber
}

/** The last 7 days as bars against a dashed "usual day" line; a day with no spending is an empty green outline. */
@Composable
fun WeekStrip(w: Week, today: LocalDate, modifier: Modifier = Modifier) {
    val diff = w.total - w.usualWeek
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rupiahShort(w.total), style = LLType.Headline, color = LL.Text)
            Muted("in the last 7 days", 13, Modifier.weight(1f).padding(bottom = 3.dp))
            if (w.usualDay > 0) Text(if (diff <= 0) "${rupiahShort(-diff)} under usual" else "${rupiahShort(diff)} over usual",
                style = LLType.Small, fontWeight = FontWeight.SemiBold, color = if (diff <= 0) LL.Pos else LL.Amber, modifier = Modifier.padding(bottom = 3.dp))
        }
        val max = maxOf(w.days.max(), w.usualDay, 1L).toFloat()
        val none = w.days.count { it == 0L }
        Canvas(Modifier.fillMaxWidth().height(72.dp).semantics {
            contentDescription = "Daily spending, last 7 days. Biggest day ${rupiahShort(w.days.max())}. $none days with no spending."
        }) {
            val gap = 8.dp.toPx(); val bw = (size.width - gap * 6) / 7
            val r = CornerRadius(4.dp.toPx())
            w.days.forEachIndexed { i, v ->
                val x = i * (bw + gap) + bw * .15f; val wd = bw * .7f
                if (v == 0L) drawRoundRect(LL.Pos, Offset(x, size.height - 4.dp.toPx()), Size(wd, 4.dp.toPx()), r, style = Stroke(1.5.dp.toPx()))
                else { val h = size.height * v / max; drawRoundRect(if (v > w.usualDay) LL.Total else LL.Total.copy(alpha = .4f), Offset(x, size.height - h), Size(wd, h), r) }
            }
            if (w.usualDay > 0) { val y = size.height * (1 - w.usualDay / max)
                drawLine(LL.Text.copy(alpha = .4f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (6 downTo 0).forEach { k ->
                val d = today.minusDays(k.toLong())
                Text(if (k == 0) "Today" else dowName(d.dayOfWeek).take(3), Modifier.weight(1f), style = LLType.Micro, textAlign = TextAlign.Center,
                    color = if (k == 0) LL.Text else LL.Muted, fontWeight = if (k == 0) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
        if (w.usualDay > 0) Muted("Dashed line: your usual day, ${rupiahShort(w.usualDay)}")
    }
}

/** Insight rows inside a card, each after a hairline. */
@Composable
fun InsightRows(items: List<Insight>, divideFirst: Boolean) {
    items.forEachIndexed { i, n ->
        if (i > 0 || divideFirst) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
        val (icon, c) = n.kind.look()
        Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, c, 36)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(n.text, style = LLType.Body, fontWeight = FontWeight.Medium, color = LL.Text)
                Muted(n.sub, 13)
            }
        }
    }
}

/** Box helper so callers can stack the strip and rows in one card. */
@Composable
fun WorthKnowingCard(week: Week?, today: LocalDate, items: List<Insight>) {
    if (week == null && items.isEmpty()) return
    Box(Modifier.fillMaxWidth().card()) {
        Column {
            if (week != null) WeekStrip(week, today)
            InsightRows(items, divideFirst = week != null)
        }
    }
}

/** Home's investing card: the period's total, its share of salary against the 30% rule, and a split bar by subcategory. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun InvestSummary(state: com.localledger.spending.UiState, key: String, onOpen: () -> Unit) {
    val subs = (state.categories + state.plan.budgets.keys).filter { it.startsWith("$INVESTMENT/") && it.count { c -> c == '/' } == 1 }.distinct()
    val total = movedIn(state.txs, INVESTMENT, key)
    val parts = subs.map { it to movedIn(state.txs, it, key) }.filter { it.second > 0 }.sortedByDescending { it.second }
    val salary = investStatus(state.txs, key).salary
    val colors = listOf(LL.category(INVESTMENT), LL.category("Shopping"), LL.Amber, LL.Pos, LL.category("Transport"))
    Column(Modifier.fillMaxWidth().card().clickable(onClickLabel = "Open investing in Plan", onClick = onOpen).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Muted("Invested this month", 13)
                Text(rupiah(total), style = LLType.Headline, color = LL.Text)
            }
            if (salary > 0) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val pct = total * 100 / salary
                Text("$pct% of salary", style = LLType.Small, fontWeight = FontWeight.SemiBold, color = if (pct >= 30) LL.Pos else LL.Amber)
                Muted("rule: at least 30%")
            }
        }
        if (total > 0 && parts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                parts.forEachIndexed { i, (_, a) -> Box(Modifier.weight(a.toFloat()).height(8.dp).clip(LLShape.Tiny).background(colors[i % colors.size])) }
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                parts.forEachIndexed { i, (p, a) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Dot(colors[i % colors.size]); Text("${p.substringAfter('/')} ${rupiahShort(a)}", style = LLType.Small, color = LL.Text2)
                    }
                }
            }
        }
    }
}

/** Running total of budget spending for each day of period [key], up to [upTo] days in (day 0 = payday). */
fun runningByDay(txs: List<Tx>, key: String, upTo: Int): List<Long> {
    val start = Periods.range(key).start
    val by = spendByDay(txs.filter { it.period == key })
    var sum = 0L
    return (0 until upTo).map { sum += by[start.plusDays(it.toLong()).toString()] ?: 0L; sum }
}

/** Insights' opening card: spent so far this period, against the previous period on the same day, as two running lines. */
@Composable
fun ThisVsLast(txs: List<Tx>, key: String, asOf: LocalDate) {
    val range = Periods.range(key)
    val prevKey = YearMonthKey.prev(key)
    val total = (java.time.temporal.ChronoUnit.DAYS.between(range.start, range.endInclusive) + 1).toInt()
    val dayN = (java.time.temporal.ChronoUnit.DAYS.between(range.start, asOf) + 1).toInt().coerceIn(1, total)
    val now = runningByDay(txs, key, dayN)
    val prevLen = (java.time.temporal.ChronoUnit.DAYS.between(Periods.range(prevKey).start, Periods.range(prevKey).endInclusive) + 1).toInt()
    val prev = runningByDay(txs, prevKey, prevLen)
    if (prev.lastOrNull() == 0L && now.last() == 0L) return
    val diff = now.last() - (prev.getOrNull(dayN - 1) ?: prev.lastOrNull() ?: 0L)
    val prevName = monthName(prevKey)
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Muted("Spent by ${asOf.dayOfMonth} ${asOf.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}", 13)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(rupiahShort(now.last()), style = LLType.Lead, color = LL.Text)
            if (prev.last() > 0) Text(if (diff <= 0) "${rupiahShort(-diff)} less than $prevName" else "${rupiahShort(diff)} more than $prevName",
                style = LLType.Small, fontWeight = FontWeight.SemiBold, color = if (diff <= 0) LL.Pos else LL.Amber, modifier = Modifier.padding(bottom = 6.dp))
        }
        val max = maxOf(now.max(), prev.maxOrNull() ?: 0L, 1L).toFloat()
        Canvas(Modifier.fillMaxWidth().height(96.dp).semantics {
            contentDescription = "Running spending this month against $prevName. ${if (diff <= 0) "Below" else "Above"} $prevName so far."
        }) {
            fun pt(i: Int, v: Long) = Offset(size.width * i / (total - 1).coerceAtLeast(1), size.height * (1 - v / max))
            fun line(vals: List<Long>) = androidx.compose.ui.graphics.Path().apply { vals.forEachIndexed { i, v -> if (i == 0) moveTo(pt(i, v).x, pt(i, v).y) else lineTo(pt(i, v).x, pt(i, v).y) } }
            drawPath(line(prev.take(total)), LL.Muted, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
            drawPath(line(now), LL.Total, style = Stroke(3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            drawCircle(LL.Total, 5.dp.toPx(), pt(now.lastIndex, now.last()))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(LL.Total); Muted(monthName(key), 13) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(14.dp).height(2.dp).background(LL.Muted)); Muted("$prevName (dashed)", 13)
            }
        }
    }
}
