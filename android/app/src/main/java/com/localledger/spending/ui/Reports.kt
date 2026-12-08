@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.localledger.spending.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.UiState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import com.localledger.spending.data.bucketOf
import com.localledger.spending.data.dayOfMonth
import com.localledger.spending.data.daysIn
import com.localledger.spending.data.monthName
import com.localledger.spending.data.spendingBuckets
import com.localledger.spending.data.latestMonth
import com.localledger.spending.data.months
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.rupiahShort
import com.localledger.spending.data.summarize
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ReportsScreen(state: UiState, vm: com.localledger.spending.AppViewModel) {
    var menu by remember { mutableStateOf<com.localledger.spending.data.Tx?>(null) }   // long-press a row for quick actions
    var open by remember { mutableStateOf<com.localledger.spending.data.Tx?>(null) }   // tap a row to view, edit or delete it
    val all = months(state.txs)
    var month by rememberSaveable(all.lastOrNull()) { mutableStateOf(latestMonth(state.txs)) }
    var tab by rememberSaveable { mutableStateOf("Charts") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Insights", modifier = month?.let { m0 -> Modifier.swipeSteps(monthStep(m0, all, dir = -1)?.let { p -> { month = p } }, monthStep(m0, all, dir = 1)?.let { n -> { month = n } }) } ?: Modifier,
            trailing = month?.let { m0 -> { MonthStepper(m0, all) { m -> month = m } } })
        if (NotLoaded(state)) return@Column
        val m = month ?: run { NoTransactions(); return@Column }
        // plain findings first, then the charts behind them
        val pr = com.localledger.spending.data.Periods.range(m)
        val asOf = minOf(java.time.LocalDate.now(), pr.endInclusive)
        val found = remember(state.txs, state.plan, m) { worthKnowing(state.txs, m, asOf, state.plan.budgets, com.localledger.spending.data.investStatus(state.txs, m)) }
        ThisVsLast(state.txs, m, asOf)
        // joy first (The Art of Spending Money): read outside remember so a new answer in Review shows at once
        val joy = joyFindings(state.txs, Joy.ratings, m)
        if (joy.isNotEmpty()) {
            Text("Where your joy is", style = LLType.Body, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = LL.Text2, modifier = Modifier.padding(start = 2.dp, top = 4.dp))
            ListCard { InsightRows(joy, divideFirst = false) }
        }
        if (found.isNotEmpty()) {
            Text("Worth knowing", style = LLType.Body, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = LL.Text2, modifier = Modifier.padding(start = 2.dp, top = 4.dp))
            ListCard { InsightRows(found, divideFirst = false) }
        }
        Segmented(listOf("Charts", "Calendar", "Trends", "Cash flow"), tab, { it }, { tab = it })
        when (tab) {
            "Calendar" -> Calendar(state, m, { menu = it }) { open = it }
            "Trends" -> Trends(state, m)
            "Cash flow" -> CashFlow(state, m)
            else -> Charts(state, m, { menu = it }) { open = it }
        }
    }
    open?.let { t -> ChangeCategorySheet(state, vm, t) { open = null } }
    menu?.let { t -> TxActionsSheet(state, vm, t, { open = it }) { menu = null } }
}

/** Bills still to pay: plain grey, lighter than the inactive bars. */
private val DUE_GREY = LL.Held

@Composable
private fun Charts(state: UiState, month: String, onLong: (com.localledger.spending.data.Tx) -> Unit = {}, onTx: (com.localledger.spending.data.Tx) -> Unit) {
    val s = summarize(state.txs, month)
    val range = com.localledger.spending.data.Periods.range(month)   // the pay period's days
    val days = com.localledger.spending.data.daysIn(range)
    var byWeek by rememberSaveable { mutableStateOf(true) }
    var sel by rememberSaveable(month, byWeek) { mutableStateOf<Int?>(null) }   // tapped bar
    var cat by rememberSaveable(month) { mutableStateOf<String?>(null) }        // category filter
    val vals = spendingBuckets(state.txs, month, byWeek, cat, range)
    // bills from Plan still to pay this period, on their due day (overdue ones today): what's coming, drawn in grey
    val today = java.time.LocalDate.now()
    val dueBills = (if (today in range) com.localledger.spending.data.waitingBills(state.txs, state.plan.bills, today, range) else emptyList())
        .filter { cat == null || it.bill.category.substringBefore('/').ifBlank { "Uncategorized" } == cat }
        .map { w -> w to bucketOf(com.localledger.spending.data.dayIndex(maxOf(w.due, today).toString(), range), days, byWeek) }
    val est = LongArray(vals.size).also { a -> dueBills.forEach { (w, b) -> if (b in a.indices) a[b] += w.bill.amount } }
    val vmax = vals.indices.maxOfOrNull { vals[it] + est[it] }?.coerceAtLeast(1) ?: 1
    val biggest = vals.indexOf(vals.maxOrNull() ?: 0)
    val unit = if (byWeek) "week" else "day"
    fun dateAt(i: Int) = range.start.plusDays(i.toLong())   // the i-th day of the period, counted from 0
    fun dm(d: java.time.LocalDate) = "${d.dayOfMonth} ${d.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }}"
    fun label(i: Int) = if (byWeek) "${dm(dateAt(i * 7))} – ${dm(dateAt(if (i == vals.lastIndex) days - 1 else i * 7 + 6))}"
        else dateAt(i).let { "${it.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }} ${dm(it)}" }
    val spend = state.txs.filter { it.period == month && it.isSpending }
    val inSel = sel?.let { b -> spend.filter { bucketOf(com.localledger.spending.data.dayIndex(it.day, range), days, byWeek) == b } }
    // each bar is stacked by category (biggest category of the period at the bottom), so the chart reads with the "Where it went" key below
    val catOrder = spend.groupBy { it.root.ifBlank { "Uncategorized" } }.mapValues { (_, v) -> v.sumOf { it.amount } }.entries.sortedBy { it.value }.map { it.key }
    val stacks = vals.indices.map { b -> spend.filter { bucketOf(com.localledger.spending.data.dayIndex(it.day, range), days, byWeek) == b && (cat == null || it.root.ifBlank { "Uncategorized" } == cat) }
        .groupBy { it.root.ifBlank { "Uncategorized" } }.mapValues { (_, v) -> v.sumOf { it.amount } } }

    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle("Spending by $unit")
            Spacer1()
            Segmented(listOf(true, false), byWeek, { if (it) "Week" else "Day" }, { byWeek = it }, Modifier.width(124.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Muted((cat?.let { "$it · " } ?: "Total ") + rupiah(vals.sum()))
            cat?.let { c -> Row(Modifier.clip(LLShape.Pill).background(LL.Border).clickable(onClickLabel = "Show all categories") { cat = null }
                .heightIn(min = 44.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(c, style = LLType.Caption, fontWeight = FontWeight.SemiBold, color = LL.Text); Glyph(LLIcons.Close, LL.Text, 14) } }
        }
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(if (byWeek) 10.dp else 2.dp), verticalAlignment = Alignment.Bottom) {
            vals.forEachIndexed { i, v ->
                val on = sel == i
                val h by animateDpAsState((100f * v / vmax).coerceAtLeast(if (v > 0) 4f else 2f).dp, llSpring(), label = "bar")
                val e = est[i]
                Column(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "${label(i)}, ${rupiah(v)}" + if (e > 0) ", ${rupiah(e)} in bills due" else "") { sel = if (on) null else i },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text(if (byWeek || on) (if (v > 0) rupiahShort(v).removePrefix("Rp ") else "–") else "", fontSize = if (byWeek) 11.sp else 10.sp,
                        color = LL.Text2, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
                    if (e > 0 && byWeek) Text("+" + rupiahShort(e).removePrefix("Rp "), style = LLType.Micro, color = LL.Muted, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
                    // one column, one rounded outline: grey (bills still to pay) stacked on what was spent
                    Column(Modifier.padding(vertical = 4.dp).widthIn(max = 44.dp).fillMaxWidth()
                        .clip(if (byWeek) RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp) else LLShape.Small)) {
                        if (e > 0) Box(Modifier.fillMaxWidth().height((100f * e / vmax).coerceAtLeast(4f).dp).background(DUE_GREY))
                        val st = stacks[i]
                        if (st.isEmpty()) Box(Modifier.fillMaxWidth().height(h).background(LL.Track))
                        else Column(Modifier.fillMaxWidth().height(h)) {
                            catOrder.forEach { c -> st[c]?.takeIf { it > 0 }?.let { a ->
                                Box(Modifier.fillMaxWidth().weight(a.toFloat()).background(LL.category(c).copy(alpha = if (sel == null || on) 1f else .3f))) } }
                        }
                    }
                    Text(if (byWeek) "${dateAt(i * 7).dayOfMonth}" else if (i % 5 == 0) "${dateAt(i).dayOfMonth}" else "",
                        style = LLType.Micro, color = if (on) LL.Text else LL.Muted, maxLines = 1, softWrap = false, modifier = Modifier.wrapContentWidth(unbounded = true))
                }
            }
        }
        Muted(if (sel == null) "Biggest: ${label(biggest)} · ${rupiah(vals.getOrElse(biggest) { 0 })}" else label(sel ?: 0) + (est.getOrElse(sel ?: 0) { 0 }.takeIf { it > 0 }?.let { " · ${rupiah(it)} in bills due" } ?: ""))
        if (est.sum() > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(12.dp).clip(LLShape.Small).background(DUE_GREY))
            Muted("Grey: ${rupiah(est.sum())} in bills still to pay, on their due dates")
        }
    }

    // "Where it went" follows the tapped bar; tapping a category filters the chart above
    val scope = inSel ?: spend
    val scopeTotal = scope.sumOf { it.amount }.coerceAtLeast(1)
    val split = scope.groupBy { it.root.ifBlank { "Uncategorized" } }.mapValues { (_, v) -> v.sumOf { it.amount } }.toList().sortedByDescending { it.second }
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row { CardTitle("Where it went"); Spacer1(); Muted(sel?.let { label(it) } ?: monthName(month)) }
        Row(Modifier.fillMaxWidth().height(12.dp).clip(LLShape.Small), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            split.forEach { (c, a) -> Box(Modifier.weight(a.toFloat().coerceAtLeast(1f)).fillMaxHeight().background(LL.category(c).copy(alpha = if (cat != null && cat != c) .25f else 1f))) }
        }
        split.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (c, a) ->
                    val on = cat == c
                    Row(Modifier.weight(1f).heightIn(min = 44.dp).clip(LLShape.Small)
                        .background(if (on) LL.Border else Color.Transparent)
                        .then(if (on) Modifier.border(1.dp, LL.Muted, LLShape.Small) else Modifier)
                        .clickable(onClickLabel = if (on) "Show all categories" else "Show only $c") { cat = if (on) null else c }.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Dot(LL.category(c))
                        Text(c, Modifier.weight(1f), style = LLType.Small, color = if (cat != null && !on) LL.Muted else LL.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a * 100 / scopeTotal}%", style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text)
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }

    // keep the last tapped bar so the card can collapse with its content still in it
    var lastSel by remember { mutableStateOf<Int?>(null) }
    if (sel != null) lastSel = sel
    Reveal(sel != null) { lastSel?.let { b ->
        val items = spend.filter { bucketOf(com.localledger.spending.data.dayIndex(it.day, range), days, byWeek) == b }.filter { cat == null || it.root.ifBlank { "Uncategorized" } == cat }.sortedByDescending { it.amount }
        val due = dueBills.filter { it.second == b }.map { it.first }
        val total = items.sumOf { it.amount }
        val avg = vals.sum().toDouble() / (if (byWeek) days / 7.0 else days.toDouble())
        Column(Modifier.fillMaxWidth().clip(LLShape.Card).background(LL.Card).border(0.5.dp, LL.Muted, LLShape.Card)) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
                Row { CardTitle(label(b) + (cat?.let { " · $it" } ?: ""), Modifier.weight(1f)); CardTitle(rupiah(total)) }
                if (avg > 0) Muted("${Math.round(total / avg * 100)}% of average")
            }
            items.take(6).forEach { t ->
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().combinedClickable(onClickLabel = "Open ${t.payee}", onLongClickLabel = "More actions", onLongClick = { onLong(t) }) { onTx(t) }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(LL.category(t.root))
                    Column(Modifier.weight(1f)) {
                        Text(t.payee, color = LL.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Muted(t.category.ifBlank { "Uncategorized" }.replace("/", " › ") + if (byWeek) " · ${dayLabel(t.date).substringBefore(" ·")}" else "")
                    }
                    Text(rupiah(t.amount), color = LL.Text, fontWeight = FontWeight.SemiBold)
                }
            }
            // bills still to pay in this bar, in the same list, greyed and marked with their due date
            due.forEach { w ->
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(DUE_GREY)
                    Column(Modifier.weight(1f)) {
                        Text(w.bill.name, color = LL.Text2, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (w.overdue) "Overdue · was due " else "Due ") + dayLabel(w.due.toString()).substringBefore(" ·"),
                            style = LLType.Caption, color = if (w.overdue) LL.Amber else LL.Muted, maxLines = 1)
                    }
                    Text(rupiah(w.bill.amount), color = LL.Muted, fontWeight = FontWeight.SemiBold)
                }
            }
            if (items.isEmpty() && due.isEmpty()) Muted("Nothing spent", 14, Modifier.padding(start = 16.dp, bottom = 16.dp))
            if (items.size > 6) {
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Muted("+ ${items.size - 6} more in Transactions", modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
        } }

    Strip(listOf("Income" to rupiahShort(s.income), "Spending" to rupiahShort(s.spent), "Saved" to rupiahShort((s.income - s.spent).coerceAtLeast(0))))
    if (s.income == 0L) Muted("Add income with + to see savings", modifier = Modifier.padding(horizontal = 4.dp))
}

/** Calendar cells for [range]: blanks up to the start's weekday (Monday first), then every day to the end. */
internal fun calendarCells(range: ClosedRange<LocalDate>): List<LocalDate?> =
    List(range.start.dayOfWeek.value - 1) { null } +
        generateSequence(range.start) { it.plusDays(1) }.takeWhile { it <= range.endInclusive }.toList()

@Composable
private fun Calendar(state: UiState, month: String, onLong: (com.localledger.spending.data.Tx) -> Unit = {}, onTx: (com.localledger.spending.data.Tx) -> Unit) {
    // the pay period's own days, which can start mid-month and cross into the next
    val range = com.localledger.spending.data.Periods.range(month)
    val spend = state.txs.filter { it.period == month && it.isSpending }
    val byDay = spend.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.amount } }
    val dmax = (byDay.values.maxOrNull() ?: 0).coerceAtLeast(1)
    var day by rememberSaveable(month) { mutableStateOf(byDay.keys.maxOrNull() ?: range.start.toString()) }
    var wholeMonth by rememberSaveable { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf("Amount") }
    var asc by rememberSaveable { mutableStateOf(false) }
    val waiting = if (LocalDate.now() in range) com.localledger.spending.data.waitingBills(state.txs, state.plan.bills, LocalDate.now(), range).associateBy { it.due.toString() } else emptyMap()
    Column(Modifier.fillMaxWidth().card().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { Text(it, Modifier.weight(1f), style = LLType.Micro, color = LL.Muted, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        calendarCells(range).chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { date ->
                    if (date == null) Box(Modifier.weight(1f).height(48.dp)) else {
                        val d = date.toString()
                        val amt = byDay[d] ?: 0
                        val a = if (amt > 0) 0.22f + 0.78f * amt / dmax else 0f
                        val bill = waiting[d]
                        Column(
                            Modifier.weight(1f).height(48.dp).clip(LLShape.Small)
                                .background(if (amt > 0) LL.Total.copy(alpha = a) else if (bill != null) DUE_GREY else LL.Fill)
                                .then(if (d == day) Modifier.border(2.dp, LL.Text, LLShape.Small) else Modifier)
                                .clickable { day = d; wholeMonth = false },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text("${date.dayOfMonth}", style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text)
                            if (amt > 0) Text(rupiahShort(amt).removePrefix("Rp "), style = LLType.Micro, color = LL.Text2)
                            else if (bill != null) Text(rupiahShort(bill.bill.amount).removePrefix("Rp "), style = LLType.Micro, color = LL.Muted)
                        }
                    }
                }
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
    // sortable table: the tapped day or the whole month; tap a header to sort, again to flip
    val items = spend.filter { wholeMonth || it.day == day }.let { list ->
        val sorted = when (sortBy) {
            "Date" -> list.sortedWith(compareBy({ it.date }, { -it.amount }))
            "Payee" -> list.sortedBy { it.payee.lowercase() }
            "Category" -> list.sortedWith(compareBy({ it.category.lowercase() }, { -it.amount }))
            else -> list.sortedBy { it.amount }
        }
        if (asc) sorted else sorted.reversed()
    }
    ListCard {
        Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle(if (wholeMonth) "All of ${monthName(month)}" else LocalDate.parse(day).let { "${it.dayOfWeek.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }} ${it.dayOfMonth} ${it.month.name.lowercase().replaceFirstChar { c -> c.uppercase() }}" })
                Muted("${items.size} payments · ${rupiah(items.sumOf { it.amount })}")
            }
            Segmented(listOf(false, true), wholeMonth, { if (it) "Month" else "Day" }, { wholeMonth = it }, Modifier.width(124.dp))
        }
        Row(Modifier.fillMaxWidth().background(LL.Fill).padding(horizontal = 8.dp)) {
            listOf("Date" to 0.45f, "Payee" to 1f, "Category" to 0.8f, "Amount" to 0.95f).forEach { (c, w) ->
                val on = sortBy == c
                Text(c + if (on) (if (asc) " ↑" else " ↓") else "", Modifier.weight(w).clickable(onClickLabel = "Sort by ${c.lowercase()}") {
                    if (on) asc = !asc else { sortBy = c; asc = c == "Payee" || c == "Category" }
                }.padding(horizontal = 8.dp, vertical = 16.dp), style = LLType.Caption, fontWeight = FontWeight.SemiBold,
                    color = if (on) LL.Text else LL.Muted, maxLines = 1, softWrap = false,
                    textAlign = if (c == "Amount") androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start)
            }
        }
        if (items.isEmpty()) Muted(if (wholeMonth) "Nothing spent this month." else "Nothing spent this day.", 14, Modifier.padding(16.dp))
        items.forEach { t ->
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).combinedClickable(onClickLabel = "Open ${t.payee}", onLongClickLabel = "More actions", onLongClick = { onLong(t) }) { onTx(t) }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${t.day.takeLast(2).trimStart('0')}", Modifier.weight(0.45f).padding(horizontal = 8.dp), style = LLType.Small, color = LL.Muted)
                Text(t.payee, Modifier.weight(1f).padding(horizontal = 8.dp), style = LLType.Small, color = LL.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.weight(0.8f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(LL.category(t.root))
                    Text(t.category.ifBlank { "Uncategorized" }.substringAfterLast('/'), style = LLType.Small, color = LL.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(rupiah(t.amount), Modifier.weight(0.95f).padding(horizontal = 8.dp), style = LLType.Small, color = LL.Text, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        // bills still to pay on the day (or this month), in the same table, greyed and marked as due
        waiting.values.filter { wholeMonth || it.due.toString() == day }.sortedBy { it.due }.forEach { w ->
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${w.due.dayOfMonth}", Modifier.weight(0.45f).padding(horizontal = 8.dp), style = LLType.Small, color = LL.Muted)
                Text(w.bill.name, Modifier.weight(1f).padding(horizontal = 8.dp), style = LLType.Small, color = LL.Text2, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.weight(0.8f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Dot(DUE_GREY)
                    Text(if (w.overdue) "Overdue" else "Due", style = LLType.Small, color = if (w.overdue) LL.Amber else LL.Muted, maxLines = 1)
                }
                Text(rupiah(w.bill.amount), Modifier.weight(0.95f).padding(horizontal = 8.dp), style = LLType.Small, color = LL.Muted, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}
