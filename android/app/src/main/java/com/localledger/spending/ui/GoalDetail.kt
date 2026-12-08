package com.localledger.spending.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Goal
import com.localledger.spending.data.goalRun
import com.localledger.spending.data.rupiah

private val MODES = mapOf(
    "add" to Triple("Add money", "Amount to add", "Add money"),
    "value" to Triple("Update value", "What it is worth now", "Save value"),
    "out" to Triple("Take out", "Amount to take out", "Take out"),
)

private fun signed(v: Long) = (if (v >= 0) "+" else "−") + rupiah(kotlin.math.abs(v))
private fun pct(part: Long, of: Long) = if (of > 0) String.format(java.util.Locale.US, "%.1f%%", kotlin.math.abs(part * 100.0 / of)) else "0.0%"

/** A goal's money: what it's worth now, gain or loss vs what you put in, its value over time, and every add, update and withdrawal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailSheet(state: UiState, vm: AppViewModel, g: Goal, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val run = goalRun(g, state.txs)
    var mode by remember(g.name) { mutableStateOf<String?>(null) }
    var amt by remember(g.name) { mutableStateOf("") }
    val n = amt.filter { it.isDigit() }.toLongOrNull() ?: 0
    val tooMuch = mode == "out" && n > run.value
    val haptics = rememberHaptics()
    var confirmDelete by remember(g.name) { mutableStateOf(false) }
    var openTx by remember { mutableStateOf<com.localledger.spending.data.Tx?>(null) }       // a payment row: edit or delete it
    var removing by remember { mutableStateOf<com.localledger.spending.data.GoalEntry?>(null) } // a hand-noted row: remove it
    EditSheet(amt.isNotBlank(), onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Headline(g.name, Modifier.weight(1f))
                Text("Edit goal", style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text, textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable(onClick = onEdit).heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 4.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Muted("Worth now", 13)
                Text(rupiah(run.value), style = LLType.Title, color = LL.Text)
                val up = run.gain >= 0
                Text("${signed(run.gain)} (${if (up) "+" else "−"}${pct(run.gain, run.putIn)}) vs ${rupiah(run.putIn)} put in", style = LLType.Small, fontWeight = FontWeight.SemiBold,
                    color = if (run.gain == 0L) LL.Muted else if (up) LL.Pos else LL.Neg)
            }
            val vals = run.events.map { it.value }
            if (vals.size > 1) Canvas(Modifier.fillMaxWidth().height(80.dp)) {
                val lo = vals.min(); val hi = vals.max()
                val path = Path()
                vals.forEachIndexed { k, v ->
                    val p = Offset(k * size.width / (vals.size - 1), if (hi > lo) size.height * (1 - (v - lo).toFloat() / (hi - lo)) * 0.85f + size.height * 0.075f else size.height / 2)
                    if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(path, LL.Pos, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MODES.forEach { (k, m) ->
                    val on = mode == k
                    Text(m.first, Modifier.weight(1f).clip(LLShape.Small).background(if (on) LL.Text else LL.Sub)
                        .clickable(onClickLabel = m.first) { mode = if (on) null else k; amt = "" }.heightIn(min = 48.dp).wrapContentHeight(),
                        style = LLType.Small, fontWeight = FontWeight.SemiBold, color = if (on) LL.OnCoral else LL.Text, textAlign = TextAlign.Center)
                }
            }
            mode?.let { k ->
                val m = MODES.getValue(k)
                LLField(amt, { amt = it }, "Rp 0", Modifier.fillMaxWidth(), number = true, label = m.second)
                if (k == "value") Muted("Type what the whole investment is worth today. We work out the gain or loss against what you put in.")
                if (tooMuch) Text("That's more than this goal holds", style = LLType.Small, color = LL.Amber)
                PrimaryButton(m.third, { haptics.confirm(); vm.addGoalEntry(g.name, k, n); mode = null; amt = "" }, Modifier.fillMaxWidth(), enabled = n > 0 && !tooMuch)
            }
            Label("History")
            ListCard {
                if (run.events.isEmpty()) Muted("Nothing yet.", 14, Modifier.padding(16.dp))
                run.events.reversed().forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    val ch = e.value - e.before
                    // tap: a payment opens to edit or delete; a noted line asks to remove it; the starting amount opens Edit goal
                    Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (e.tx != null) "Open payment" else if (e.entry != null) "Remove this entry" else "Edit goal") {
                        when { e.tx != null -> openTx = e.tx; e.entry != null -> removing = if (removing == e.entry) null else e.entry; else -> onEdit() }
                    }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(e.label, style = LLType.Body, fontWeight = FontWeight.Medium, color = LL.Text)
                            Muted(if (e.day.isEmpty()) "When you set the goal up" else dayLabel(e.day).substringBefore(" ·") + when { e.tx != null -> " · ${e.tx.payee}".takeIf { e.tx.payee.isNotBlank() && !e.label.contains(e.tx.payee) } ?: ""; e.entry != null -> " · noted by you"; else -> "" })
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(when (e.kind) { "add" -> "+" + rupiah(e.amount); "out" -> "−" + rupiah(e.amount); else -> rupiah(e.amount) }, style = LLType.BodyStrong, color = LL.Text)
                            Text(if (e.kind == "value") "${signed(ch)} (${if (ch >= 0) "+" else "−"}${pct(ch, e.before)})" else "Value ${rupiah(e.value)}",
                                style = LLType.Caption, color = if (e.kind != "value" || ch == 0L) LL.Muted else if (ch > 0) LL.Pos else LL.Neg)
                        }
                    }
                    if (e.entry != null && removing == e.entry) Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        DeleteRow("Remove this ${e.label.lowercase()}?", onKeep = { removing = null }) { haptics.reject(); vm.removeGoalEntry(g.name, e.entry); removing = null }
                    }
                }
            }
            // delete straight from here too, with one confirm
            if (!confirmDelete) Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Delete ${g.name}") { confirmDelete = true }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Glyph(LLIcons.Trash, LL.Neg, 18); Text("  Delete goal", style = LLType.BodyStrong, color = LL.Neg)
            } else DeleteRow("Delete “${g.name}”? Its history stays in your sheet.", onKeep = { confirmDelete = false }) { haptics.reject(); vm.deleteGoal(g); onDismiss() }
        }
    }
    openTx?.let { t -> ChangeCategorySheet(state, vm, state.txs.firstOrNull { it.ref == t.ref } ?: t) { openTx = null } }
}
