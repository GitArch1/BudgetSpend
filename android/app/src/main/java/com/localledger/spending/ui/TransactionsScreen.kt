@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.localledger.spending.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.UiState
import com.localledger.spending.data.latestMonth
import com.localledger.spending.data.months
import com.localledger.spending.data.rupiah

@Composable
fun TransactionsScreen(state: UiState, vm: com.localledger.spending.AppViewModel, onPlan: (PlanTarget) -> Unit, onReview: () -> Unit, onAdd: () -> Unit = {}) {
    var changing by remember { mutableStateOf<com.localledger.spending.data.Tx?>(null) }
    var menu by remember { mutableStateOf<com.localledger.spending.data.Tx?>(null) }
    val all = months(state.txs)
    var month by rememberSaveable(all.lastOrNull()) { mutableStateOf(latestMonth(state.txs)) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    val roots = state.txs.filter { it.period == month && it.root.isNotBlank() }.groupBy { it.root }.keys.sorted()
    val shown = state.txs.filter { it.period == month }
        .filter { query.isBlank() || it.payee.contains(query, true) || it.category.contains(query, true) }
        .filter { when (filter) { "All" -> true; "To review" -> !it.reviewed; "Income" -> it.isIncome; else -> it.root == filter } }
        .sortedByDescending { it.date }
    val byDay = shown.groupBy { it.day }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            ScreenHeader("Activity", modifier = month?.let { m0 -> Modifier.swipeSteps(monthStep(m0, all, dir = -1)?.let { p -> { month = p } }, monthStep(m0, all, dir = 1)?.let { n -> { month = n } }) } ?: Modifier,
                trailing = { Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                month?.let { m0 -> MonthStepper(m0, all) { m -> month = m } }
                androidx.compose.foundation.layout.Box(Modifier.size(44.dp).clip(LLShape.Button).background(LL.Coral).clickable(onClickLabel = "Add a payment by hand", onClick = onAdd),
                    contentAlignment = androidx.compose.ui.Alignment.Center) { Glyph(LLIcons.Plus, LL.OnCoral, 22, "Add a payment") }
            } })
        }
        item { LLField(query, { query = it }, "Search payee, category or amount", Modifier.fillMaxWidth()) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("All", "To review", "Income") + roots).forEach { f -> Chip(f, f == filter, onClick = { filter = f }) }
            }
        }
        if (!state.loaded) { item { NotLoaded(state) }; return@LazyColumn }
        val pr = month?.let { com.localledger.spending.data.Periods.range(it) }
        // bills not paid yet sit in the list on their due day, greyed, until the real payment arrives
        val waiting = if (pr != null && java.time.LocalDate.now() in pr && filter != "To review" && filter != "Income")
            com.localledger.spending.data.waitingBills(state.txs, state.plan.bills, java.time.LocalDate.now(), pr)
                .filter { w -> (filter == "All" || w.bill.category.substringBefore('/') == filter) &&
                    (query.isBlank() || w.bill.name.contains(query, true) || w.bill.category.contains(query, true)) }
        else emptyList()
        val dueByDay = waiting.groupBy { it.due.toString() }
        if (filter == "To review" && shown.any { !it.reviewed }) item(key = "reviewAll") {
            LinkRow("Review all", "", onReview, badge = "${shown.count { !it.reviewed }}", icon = LLIcons.Review)
        }
        if (shown.isEmpty() && waiting.isEmpty()) item { Box(Modifier.fillMaxWidth().card()) { EmptyState(LLIcons.List, if (query.isBlank()) "Nothing here" else "Nothing matches “$query”") } }
        (byDay.keys + dueByDay.keys).distinct().sortedDescending().forEach { day ->
            val rows = byDay[day].orEmpty()
            val dueRows = dueByDay[day].orEmpty()
            item(key = "h$day") {
                Row(Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)) {
                    Label(dayLabel(day))
                    Spacer1()
                    val spent = rows.filter { it.isSpending }.sumOf { it.amount }
                    val pending = dueRows.sumOf { it.bill.amount }
                    Text(listOfNotNull(spent.takeIf { it > 0 || pending == 0L }?.let { rupiah(it) }, pending.takeIf { it > 0 }?.let { "${rupiah(it)} due" }).joinToString(" · "),
                        style = LLType.Caption, fontWeight = FontWeight.SemiBold, color = LL.Muted)
                }
            }
            items(dueRows, key = { "due${it.bill.name}" }) { w ->
                Row(Modifier.fillMaxWidth().dashed(if (w.overdue) LL.Amber else LL.Muted, 16)
                    .clickable(onClickLabel = "Open ${w.bill.name}") { onPlan(PlanTarget(PlanTab.Bills, bill = w.bill.name)) }
                    .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Dot(LL.category(w.bill.category.substringBefore('/')).copy(alpha = .5f))
                    Column(Modifier.weight(1f)) {
                        Text(w.bill.name, color = LL.Text2, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (w.overdue) "Overdue · not seen yet" else "Waiting to pay") + (w.bill.category.takeIf { it.isNotBlank() }?.let { " · " + it.replace("/", " › ") } ?: ""),
                            style = LLType.Caption, color = if (w.overdue) LL.Amber else LL.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(rupiah(w.bill.amount), color = LL.Muted, fontWeight = FontWeight.SemiBold)
                }
            }
            items(rows, key = { it.ref.ifBlank { "r${it.row}" } }) { t ->
                SwipeToDelete(t, vm) {
                Row(Modifier.fillMaxWidth().card().combinedClickable(onClickLabel = "Edit transaction", onLongClickLabel = "More actions", onLongClick = { menu = t }) { changing = t }.heightIn(min = 48.dp)
                    .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // first letter of the payee on its category colour: easier to scan than a dot
                    val tint = if (t.isIncome) LL.Pos else if (!t.reviewed) LL.Amber else LL.category(t.root)
                    Box(Modifier.size(36.dp).clip(LLShape.Small).background(tint.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                        Text(prettyPayee(t.payee).take(1).ifBlank { "·" }, color = tint, style = LLType.BodyStrong)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(prettyPayee(t.payee).ifBlank { t.payee }, color = LL.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Muted(t.category.ifBlank { "Uncategorized" }.replace("/", " › "), maxLines = 1)
                            if (!t.reviewed) Text("To review", style = LLType.Caption, color = LL.Amber, fontWeight = FontWeight.SemiBold)
                        }
                        if (t.note.isNotEmpty()) Text(t.note, style = LLType.Caption, color = LL.Text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text((if (t.isIncome) "+" else "") + rupiah(t.amount), color = if (t.isIncome) LL.Pos else LL.Text, fontWeight = FontWeight.SemiBold)
                }
                }
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(24.dp)) } // room above the + button
    }
    changing?.let { t -> ChangeCategorySheet(state, vm, t) { changing = null } }
    menu?.let { t -> TxActionsSheet(state, vm, t, { changing = it }) { menu = null } }
}
