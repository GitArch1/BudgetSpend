package com.localledger.spending.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Envelope
import com.localledger.spending.data.POT_PREFIX
import com.localledger.spending.data.Periods
import com.localledger.spending.data.envelopes
import com.localledger.spending.data.investStatus
import com.localledger.spending.data.months
import com.localledger.spending.data.potOf
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.transfers

/**
 * The payday screen for one period: the 30% result, overspent envelopes first (cover them), envelopes with
 * leftover (keep it, or move it to a pot, Investment or another envelope), and the transfers still to make.
 * Skipping it is fine: leftover carries over by itself.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthReviewScreen(state: UiState, vm: AppViewModel, startKey: String? = null, onClose: () -> Unit) {
    val all = months(state.txs)
    var key by rememberSaveable(startKey, all.lastOrNull()) { mutableStateOf(startKey ?: all.lastOrNull()) }
    var moving by remember { mutableStateOf<Pair<String?, String?>?>(null) }   // (from, to) for the move sheet
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Payday review", onBack = onClose, trailing = key?.let { k0 -> { MonthStepper(k0, all, current = Periods.key(java.time.LocalDate.now().toString())) { m -> key = m } } })
        if (NotLoaded(state)) return@Column
        val k = key ?: run { NoTransactions(); return@Column }
        val envs = remember(state.txs, state.plan, k) { envelopes(state.txs, state.plan, k, java.time.LocalDate.now()) }

        // the answer first: how much is left over across budgets, and what happens if you do nothing
        val leftover = envs.filter { it.available > 0 }.sumOf { it.available }
        if (envs.isNotEmpty()) Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Muted("Left over across your budgets", 13)
            Text(rupiah(leftover), style = LLType.Lead, color = if (leftover > 0) LL.Pos else LL.Text)
            Text("Decide where it goes. Anything you leave carries over in the same budget.", style = LLType.Small, color = LL.Text2)
        }
        val st = investStatus(state.txs, k)
        if (st.salary > 0) Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardTitle("Invested ${st.percent}% of salary")
                if (st.percent >= 30) Glyph(LLIcons.Check, LL.Pos, 18, description = "On target")
            }
            Muted("${rupiah(st.invested)} of ${rupiah(st.salary)} · target 30% = ${rupiah(st.salary * 30 / 100)}", 13)
        }

        val short = envs.filter { it.available < 0 }
        val spare = envs.filter { it.available > 0 }
        if (envs.isEmpty()) Muted("Set budgets in Plan to get envelopes.", 14)
        if (short.isNotEmpty()) {
            Label("To cover")
            ListCard { short.forEachIndexed { i, e -> EnvelopeLine(i, e) { Chip("Move money in", false, onClick = { moving = null to e.category }) } } }
        }
        if (spare.isNotEmpty()) {
            Label("Leftover")
            ListCard {
                spare.forEachIndexed { i, e ->
                    EnvelopeLine(i, e) {
                        Chip("Keep in budget", true, onClick = {})   // nothing to save: leftover carries over by itself
                        Chip("Move to a goal", false, onClick = { moving = e.category to null })
                        Chip("Move to investing", false, onClick = { vmMoveAllToInvestment(vm, k, e) })
                        Chip("Move to another budget", false, onClick = { moving = e.category to null })
                    }
                }
            }
            Muted("Leftover you keep carries into next month's budget.", 12)
        }

        // moves can be undone: an undo is the same move again with a minus amount
        val moves = state.plan.allocations.filter { it.month == k && it.from.isNotEmpty() }
            .groupBy { Triple(it.from, it.dest, it.saved.take(16)) }.values.map { it.first() }
            .filter { m -> m.amount > 0 && state.plan.allocations.filter { it.month == k && it.from == m.from && it.dest == m.dest }.sumOf { it.amount } > 0 }
        if (moves.isNotEmpty()) {
            Label("Moved between budgets")
            ListCard {
                moves.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${rupiah(m.amount)} · ${endpointLabel(m.from)} → ${endpointLabel(m.dest)}", color = LL.Text, style = LLType.Small, modifier = Modifier.weight(1f))
                        Chip("Undo", false, onClick = { vm.saveMove(m.copy(amount = -m.amount, saved = "")) })
                    }
                }
            }
        }

        val todo = transfers(state.txs, state.plan, k)
        if (todo.isNotEmpty()) {
            Label("Transfers")
            ListCard {
                todo.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    val back = potOf(t.move.from) != null && potOf(t.move.dest) == null && t.move.dest != "Investment"
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(if (t.done) LLIcons.Check else LLIcons.Circle, if (t.done) LL.Pos else LL.Muted, 20, description = if (t.done) "Done" else "To do", modifier = Modifier.padding(end = 12.dp))
                        Text(if (back) "Transfer ${rupiah(t.move.amount)} back from your savings place"
                            else "Transfer ${rupiah(t.move.amount)} to " + if (t.move.dest == "Investment") "your investment place" else "your savings place (${endpointLabel(t.move.dest)})",
                            color = if (t.done) LL.Muted else LL.Text, style = LLType.Small)
                    }
                }
            }
        }
    }
    moving?.let { (from, to) -> key?.let { k -> MoveSheet(state, vm, k, from, to) { moving = null } } }
}

/** One-tap: the whole leftover of [e] to Investment. */
private fun vmMoveAllToInvestment(vm: AppViewModel, key: String, e: Envelope) =
    vm.saveMove(com.localledger.spending.data.Allocation(key, "Investment", e.available, e.category))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnvelopeLine(i: Int, e: Envelope, actions: @Composable () -> Unit) {
    if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(LL.category(e.category), 10)
            Text(e.category, color = LL.Text, style = LLType.Body, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 10.dp))
            Text(if (e.available >= 0) rupiah(e.available) + " left" else rupiah(-e.available) + " short",
                color = if (e.available >= 0) LL.Text else LL.Amber, style = LLType.Body, fontWeight = FontWeight.SemiBold)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}
