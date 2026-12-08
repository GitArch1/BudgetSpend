package com.localledger.spending.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.UiState
import com.localledger.spending.data.Gran
import com.localledger.spending.data.Tx
import com.localledger.spending.data.monthName
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.rupiahShort
import com.localledger.spending.data.slope
import com.localledger.spending.data.trendSeries
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Dashed rounded outline, for placeholders such as bills still waiting to be paid. */
fun Modifier.dashed(color: Color, radius: Int = 10): Modifier = drawBehind {
    drawRoundRect(color, cornerRadius = CornerRadius(radius.dp.toPx()),
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))))
}

private fun pctText(a: Long, b: Long): String? = if (b <= 0) null else ((a - b) * 100 / b).let { if (it >= 0) "▲ $it%" else "▼ ${-it}%" }

// ---------- Trends ----------

@Composable
fun Trends(state: UiState, month: String) {
    val end = minOf(com.localledger.spending.data.Periods.range(month).endInclusive, LocalDate.now())
    val periodOf: (String) -> String = { com.localledger.spending.data.Periods.key(it) }
    val roots = state.txs.filter { it.isSpending }.groupBy { it.root.ifBlank { "Uncategorized" } }
        .mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedByDescending { it.value }.map { it.key }
    var sel by rememberSaveable { mutableStateOf("All") }
    var gran by rememberSaveable { mutableStateOf(Gran.Month) }
    var compare by rememberSaveable { mutableStateOf(listOf<String>()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    fun filterOf(cat: String): (Tx) -> Boolean = { cat == "All" || it.root.ifBlank { "Uncategorized" } == cat }
    val series = trendSeries(state.txs, gran, end, 12, periodOf, filterOf(sel))
    var picked by rememberSaveable(sel, gran, month) { mutableStateOf(series.lastIndex) }
    val i = picked.coerceIn(0, series.lastIndex)
    val comp = compare.filter { it != sel }.map { c -> c to trendSeries(state.txs, gran, end, 12, periodOf, filterOf(c)) }
    val vals = series.map { it.amount }
    val full = if (vals.size > 1) vals.dropLast(1) else vals     // the latest period is still running
    val avg = if (full.isEmpty()) 0L else full.sum() / full.size

    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf("All") + roots).forEach { c -> Chip(c, sel == c, { sel = c; compare = compare - c }, dot = if (c == "All") null else LL.category(c)) }
    }
    Segmented(Gran.values().toList(), gran, { it.name }, { gran = it })

    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val cur = series.getOrNull(i)
        Muted(cur?.name.orEmpty())
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rupiah(cur?.amount ?: 0), style = LLType.Headline, fontWeight = FontWeight.SemiBold, color = LL.Text)
            val prev = series.getOrNull(i - 1)?.amount
            if (prev != null) pctText(cur?.amount ?: 0, prev)?.let { Text("$it vs before", style = LLType.Caption, color = if (it.startsWith("▲")) LL.Neg else LL.Pos) }
        }
        val all = listOf(sel to series) + comp
        val colors = all.map { (c, _) -> if (c == "All") LL.Total else LL.category(c) }
        val max = all.flatMap { it.second }.maxOfOrNull { it.amount }?.coerceAtLeast(1) ?: 1
        Canvas(Modifier.fillMaxWidth().height(160.dp).pointerInput(series.size) {
            detectTapGestures { p -> picked = (p.x / (size.width / series.size.toFloat())).toInt().coerceIn(0, series.lastIndex) }
        }) {
            val slot = size.width / series.size
            val groupW = slot * 0.7f
            val barW = groupW / all.size
            series.indices.forEach { k ->
                all.forEachIndexed { s, (_, ser) ->
                    val v = ser[k].amount
                    val h = size.height * v / max
                    val x = k * slot + (slot - groupW) / 2 + s * barW
                    val a = if (k == i) 1f else 0.45f
                    drawRoundRect(colors[s].copy(alpha = a), Offset(x, size.height - h), Size(barW * 0.9f, h.coerceAtLeast(2f)), CornerRadius(3.dp.toPx()))
                }
            }
            if (avg > 0) {
                val y = size.height - size.height * avg / max
                drawLine(LL.Muted, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            series.forEachIndexed { k, b ->
                Text(if (series.size <= 6 || k % 2 == series.lastIndex % 2) b.label else "", Modifier.weight(1f), style = LLType.Micro,
                    color = if (k == i) LL.Text else LL.Muted, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Muted("Dashed line: average ${rupiahShort(avg)}", 11)
        // compare legend
        if (comp.isNotEmpty()) {
            val base = vals.sum()
            comp.forEach { (c, ser) ->
                val t = ser.sumOf { it.amount }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(LL.category(c)); Text(c, style = LLType.Small, color = LL.Text, modifier = Modifier.weight(1f))
                    Muted(if (base <= 0) rupiahShort(t) else ((t - base) * 100 / base).let { if (it >= 0) "$it% more than $sel" else "${-it}% less than $sel" })
                }
            }
        }
        Text(if (picking) "Done" else "Compare with…", color = LL.Text, fontWeight = FontWeight.SemiBold, style = LLType.Small,
            modifier = Modifier.clickable { picking = !picking }.padding(vertical = 8.dp))
        if (picking) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            roots.filter { it != sel }.forEach { c ->
                val on = c in compare
                Chip(c, on, { compare = if (on) compare - c else if (compare.size < 3) compare + c else compare }, dot = LL.category(c))
            }
        }
    }

    // stats
    val cur = vals.getOrElse(i) { 0 }
    val hi = series.maxByOrNull { it.amount }; val lo = full.indices.minByOrNull { full[it] }?.let { series[it] }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Average", rupiahShort(avg), Modifier.weight(1f))
        StatTile("vs average", if (avg > 0) ((cur - avg) * 100 / avg).let { if (it >= 0) "+$it%" else "$it%" } else "—", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Highest", hi?.let { "${rupiahShort(it.amount)} · ${it.label}" } ?: "—", Modifier.weight(1f))
        if (gran == Gran.Year) {
            val doy = end.dayOfYear.coerceAtLeast(1)
            StatTile("Full-year forecast", rupiahShort(vals.last() * end.lengthOfYear() / doy), Modifier.weight(1f))
        } else StatTile("Lowest", lo?.let { "${rupiahShort(it.amount)} · ${it.label}" } ?: "—", Modifier.weight(1f))
    }

    // insights
    val from = series.first().start
    val inRange = state.txs.filter { it.isSpending && filterOf(sel)(it) && it.day >= from.toString() && it.day <= end.toString() }
    val notes = buildList {
        val s = slope(vals.dropLast(1).ifEmpty { vals })
        val per = gran.name.lowercase()
        add(when {
            avg > 0 && abs(s) < avg * 0.03 -> "Steady — about the same each $per."
            s > 0 -> "Rising about ${rupiahShort(s.toLong())} a $per lately."
            else -> "Falling about ${rupiahShort((-s).toLong())} a $per lately."
        })
        if (sel != "All" && gran == Gran.Month) state.plan.budgets[sel]?.takeIf { it > 0 }?.let { b ->
            val over = vals.count { it > b }
            add(if (over == 0) "Never over its ${rupiahShort(b)} budget in these months." else "Over its ${rupiahShort(b)} budget in $over of ${vals.size} months.")
        }
        val wd = inRange.mapNotNull { t -> runCatching { LocalDate.parse(t.day).dayOfWeek to t.amount }.getOrNull() }
        if (wd.isNotEmpty()) {
            val byDow = wd.groupBy { it.first }.mapValues { (_, v) -> v.sumOf { it.second } }
            val top = byDow.maxBy { it.value }.key
            val weekend = wd.filter { it.first.value >= 6 }.sumOf { it.second } * 100 / wd.sumOf { it.second }.coerceAtLeast(1)
            add("Busiest on ${top.name.lowercase().replaceFirstChar { it.uppercase() }}s; weekends take $weekend%.")
        }
        val regular = inRange.groupBy { it.payee }.filter { (_, v) -> v.map { it.period }.distinct().size >= 3 }.keys.take(3)
        if (regular.isNotEmpty()) add("Regulars: ${regular.joinToString(", ")}.")
        if (sel != "All") {
            val allIn = state.txs.filter { it.isSpending && it.day >= from.toString() && it.day <= end.toString() }.sumOf { it.amount }
            if (allIn > 0) add("$sel is ${inRange.sumOf { it.amount } * 100 / allIn}% of all your spending in this range.")
        }
    }
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardTitle("Insights")
        notes.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("•", color = LL.Spent); Text(it, style = LLType.Small, color = LL.Text2) } }
    }

    // biggest movers: latest month vs the 3 before it
    if (sel == "All") {
        val last = YearMonth.parse(com.localledger.spending.data.Periods.key(end.toString()))
        val movers = roots.map { r ->
            val now = state.txs.filter { it.isSpending && it.root == r && it.period == last.toString() }.sumOf { it.amount }
            val before = (1..3).map { k -> state.txs.filter { it.isSpending && it.root == r && it.period == last.minusMonths(k.toLong()).toString() }.sumOf { it.amount } }.average().toLong()
            Triple(r, now, now - before)
        }.filter { it.third != 0L }.sortedByDescending { abs(it.third) }.take(4)
        if (movers.isNotEmpty()) ListCard {
            CardTitle("Biggest movers · ${monthName(last.toString())} vs 3-month avg", Modifier.padding(16.dp))
            movers.forEach { (r, now, d) ->
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().clickable { sel = r }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(LL.category(r)); Text(r, Modifier.weight(1f), style = LLType.Small, color = LL.Text)
                    Text((if (d > 0) "▲ " else "▼ ") + rupiahShort(abs(d)), style = LLType.Small, color = if (d > 0) LL.Neg else LL.Pos, fontWeight = FontWeight.SemiBold)
                    Muted(rupiahShort(now))
                }
            }
        }
    }

    // top places in the picked period
    series.getOrNull(i)?.let { b ->
        val (s0, e) = when (gran) {
            Gran.Week -> b.start to b.start.plusDays(6)
            Gran.Month -> com.localledger.spending.data.Periods.range(YearMonth.from(b.start).toString()).let { it.start to it.endInclusive }
            Gran.Year -> b.start to b.start.withDayOfYear(b.start.lengthOfYear())
        }
        val places = state.txs.filter { it.isSpending && filterOf(sel)(it) && it.day >= s0.toString() && it.day <= e.toString() }
            .groupBy { it.payee }.mapValues { (_, v) -> v.sumOf { it.amount } to v.size }.entries.sortedByDescending { it.value.first }.take(5)
        if (places.isNotEmpty()) ListCard {
            CardTitle("Top places · ${b.name}", Modifier.padding(16.dp))
            places.forEach { (p, v) ->
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p, Modifier.weight(1f), style = LLType.Small, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Muted("${v.second}×  ", 12); Text(rupiahShort(v.first), style = LLType.Small, color = LL.Text, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // weekday chart
    val dows = inRange.mapNotNull { t -> runCatching { LocalDate.parse(t.day).dayOfWeek.value to t.amount }.getOrNull() }
        .groupBy { it.first }.mapValues { (_, v) -> v.sumOf { it.second } }
    if (dows.isNotEmpty()) Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardTitle("By weekday")
        val dmax = dows.values.max().coerceAtLeast(1)
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { k, d ->
            val v = dows[k + 1] ?: 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(d, style = LLType.Caption, color = LL.Muted, modifier = Modifier.padding(end = 4.dp))
                Column(Modifier.weight(1f)) { Bar(v.toFloat() / dmax, if (k >= 5) LL.Series[4] else LL.Total, height = 8) }
                Text(rupiahShort(v), style = LLType.Caption, color = LL.Text2)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.card().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Muted(label, 11)
        Text(value, style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Cash flow ----------

private data class Node(val name: String, val amount: Long, val color: Color)

@Composable
fun CashFlow(state: UiState, month: String) {
    val txs = state.txs.filter { it.period == month && !it.isOwnTransfer }
    val incomeBy = txs.filter { it.isIncome }.groupBy { it.category.substringBefore('/').ifBlank { "Income" } }
        .map { (k, v) -> Node(k, v.sumOf { it.amount }, LL.Pos) }.sortedByDescending { it.amount }
    val outs = txs.filter { !it.isIncome }.groupBy { it.root.ifBlank { "Uncategorized" } }
    val income = incomeBy.sumOf { it.amount }
    val spending = txs.filter { it.isSpending }.sumOf { it.amount }
    val people = outs["Transfer to People"]?.sumOf { it.amount } ?: 0
    val outTotal = outs.values.sumOf { v -> v.sumOf { it.amount } }
    val expenses = spending + people
    val net = income - expenses

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Income", rupiahShort(income), Modifier.weight(1f)); StatTile("Expenses", rupiahShort(expenses), Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile("Net", (if (net < 0) "−" else "") + rupiahShort(abs(net)), Modifier.weight(1f))
        StatTile("Savings rate", if (income > 0) "${net * 100 / income}%" else "—", Modifier.weight(1f))
    }
    if (income == 0L && outTotal == 0L) { Box(Modifier.fillMaxWidth().card()) { EmptyState(LLIcons.Calendar, "No money in or out in ${monthName(month)}") }; return }

    val left = incomeBy + listOfNotNull((outTotal - income).takeIf { it > 0 }?.let { Node("From savings", it, LL.Amber) })
    val mid = outs.map { (k, v) -> Node(k, v.sumOf { it.amount }, LL.category(k)) }.sortedByDescending { it.amount } +
        listOfNotNull((income - outTotal).takeIf { it > 0 }?.let { Node("Saved", it, LL.Pos) })
    var subs by rememberSaveable { mutableStateOf(false) }
    var focus by rememberSaveable(month) { mutableStateOf<String?>(null) }
    val right = if (!subs) emptyList() else mid.flatMap { m ->
        val list = outs[m.name].orEmpty().groupBy { it.category.substringAfter('/', "") }
            .map { (k, v) -> Node(if (k.isBlank()) m.name else k, v.sumOf { it.amount }, m.color) }.sortedByDescending { it.amount }
        list.ifEmpty { listOf(m) }.map { it to m.name }
    }

    Segmented(listOf(false, true), subs, { if (it) "+ Subs" else "Categories" }, { subs = it })
    val measurer = rememberTextMeasurer()
    val labelStyle = LLType.Micro.copy(color = LL.Text2)
    val rows = maxOf(left.size, mid.size, right.size)
    val hDp = (rows * 30).coerceIn(220, 640)
    var rects by androidx.compose.runtime.remember { mutableStateOf(listOf<Pair<String, Rect>>()) }
    Column(Modifier.fillMaxWidth().card().padding(12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(hDp.dp).pointerInput(rects) {
            detectTapGestures { p -> focus = rects.firstOrNull { it.second.inflate(12f).contains(p) }?.first.takeIf { it != focus } }
        }) {
            val total = maxOf(income, outTotal).toFloat().coerceAtLeast(1f)
            val gap = 4.dp.toPx(); val nodeW = 8.dp.toPx()
            fun stack(nodes: List<Node>, x: Float): List<Rect> {
                val usable = size.height - gap * (nodes.size - 1).coerceAtLeast(0)
                var y = 0f
                return nodes.map { n -> val h = (usable * n.amount / total).coerceAtLeast(2f); Rect(x, y, x + nodeW, y + h).also { y += h + gap } }
            }
            val cols = if (subs) 3 else 2
            val labelW = size.width * 0.28f
            val xs = if (cols == 2) listOf(labelW, size.width - labelW - nodeW) else listOf(labelW * 0.9f, size.width / 2 - nodeW / 2, size.width - labelW * 0.9f - nodeW)
            val lr = stack(left, xs[0]); val mr = stack(mid, xs[1]); val rr = if (subs) stack(right.map { it.first }, xs[2]) else emptyList()
            fun band(a: Rect, ay: Float, ha: Float, b: Rect, by: Float, hb: Float, c: Color) {
                val x0 = a.right; val x1 = b.left; val cx = (x0 + x1) / 2
                val p = Path().apply {
                    moveTo(x0, ay); cubicTo(cx, ay, cx, by, x1, by); lineTo(x1, by + hb); cubicTo(cx, by + hb, cx, ay + ha, x0, ay + ha); close()
                }
                drawPath(p, c)
            }
            fun dim(name: String, vararg also: String) = focus == null || focus == name || also.any { it == focus }
            // left -> mid: each source feeds every destination in proportion
            val lOff = lr.map { it.top }.toMutableList(); val mOff = mr.map { it.top }.toMutableList()
            left.forEachIndexed { li, l ->
                mid.forEachIndexed { mi, m ->
                    val ha = lr[li].height * m.amount / total; val hb = mr[mi].height * l.amount / total
                    band(lr[li], lOff[li], ha, mr[mi], mOff[mi], hb, m.color.copy(alpha = if (dim(m.name, l.name)) 0.35f else 0.08f))
                    lOff[li] += ha; mOff[mi] += hb
                }
            }
            if (subs) {
                val mo = mr.map { it.top }.toMutableList()
                right.forEachIndexed { ri, (n, parent) ->
                    val mi = mid.indexOfFirst { it.name == parent }
                    val h = rr[ri].height; val hm = mr[mi].height * n.amount / mid[mi].amount.coerceAtLeast(1)
                    band(mr[mi], mo[mi], hm, rr[ri], rr[ri].top, h, n.color.copy(alpha = if (dim(parent, n.name)) 0.35f else 0.08f))
                    mo[mi] += hm
                }
            }
            val all = mutableListOf<Pair<String, Rect>>()
            fun nodes(ns: List<Node>, rs: List<Rect>, labelLeft: Boolean) = ns.forEachIndexed { k, n ->
                val r = rs[k]
                drawRect(n.color.copy(alpha = if (dim(n.name)) 1f else 0.3f), r.topLeft, r.size)
                all += n.name to r
                if (r.height >= 9f) {
                    val t = measurer.measure("${n.name} ${rupiahShort(n.amount).removePrefix("Rp ")}", labelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = (labelW * 0.95f).toInt()))
                    val y = (r.center.y - t.size.height / 2).coerceIn(0f, size.height - t.size.height)
                    drawText(t, topLeft = Offset(if (labelLeft) r.left - 4.dp.toPx() - t.size.width else r.right + 4.dp.toPx(), y))
                }
            }
            nodes(left, lr, true)
            nodes(mid, mr, false)
            if (subs) nodes(right.map { it.first }, rr, false)
            if (all.map { it.first } != rects.map { it.first } || all.map { it.second } != rects.map { it.second }) rects = all
        }
    }

    ListCard {
        CardTitle("Where your income went", Modifier.padding(16.dp))
        mid.forEach { n ->
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().clickable { focus = n.name.takeIf { it != focus } }.heightIn(min = 48.dp).background(if (focus == n.name) LL.Fill else Color.Transparent)
                .heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Dot(n.color); Text(n.name, Modifier.weight(1f), style = LLType.Small, color = LL.Text)
                if (income > 0) Muted("${n.amount * 100 / income}%")
                Text(rupiahShort(n.amount), style = LLType.Small, color = LL.Text, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
