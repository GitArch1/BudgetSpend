package com.localledger.spending.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.EMERGENCY
import com.localledger.spending.data.Envelope
import com.localledger.spending.data.MonthSummary
import com.localledger.spending.data.Nudge
import com.localledger.spending.data.budgetsAt
import com.localledger.spending.data.investStatus
import com.localledger.spending.data.nudge
import com.localledger.spending.data.potBalance
import com.localledger.spending.data.prevMonth
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.rupiahShort
import com.localledger.spending.data.transfers
import com.localledger.spending.data.unassigned
import com.localledger.spending.data.unbudgetedSpent
import java.time.LocalDate

/**
 * Home's hero: one ring (spent coral, held for bills grey, free green) with what's left inside.
 * Tapping the ring opens the breakdown bar, with a mark for where spending would be by today on budget pace.
 */
@Composable
fun FreeToSpendCard(budget: Long, spent: Long, held: Long, left: Long, daysLeft: Int?, ideal: Float?, onExplain: () -> Unit, onBudgets: () -> Unit,
                    period: (@Composable () -> Unit)? = null) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val over = left < 0
    val b = budget.coerceAtLeast(1).toFloat()
    // animate*AsState starts at its first value, so the arcs only move when the numbers change (month, refresh, a payment), not on launch
    val fSpent by androidx.compose.animation.core.animateFloatAsState((spent / b).coerceIn(0f, 1f), llSpring(), label = "spent")
    val fHeld by androidx.compose.animation.core.animateFloatAsState((held / b).coerceIn(0f, 1f), llSpring(), label = "held")
    val spentColor by androidx.compose.animation.animateColorAsState(if (over) LL.Amber else LL.Spent, llTween(200), label = "spentColor")
    val heldColor = LL.Held
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (period != null) period() else Text("Free to spend", style = LLType.BodyStrong, color = LL.Text)
            Spacer1()
            if (daysLeft != null) Muted(if (daysLeft == 1) "1 day to payday" else "$daysLeft days to payday")
            Box(Modifier.size(40.dp).clip(LLShape.Small).clickable(onClickLabel = "What free to spend means", onClick = onExplain), contentAlignment = Alignment.Center) { Glyph(LLIcons.Info, LL.Muted, 16) }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(208.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .clickable(onClickLabel = if (open) "Hide the breakdown" else "Show the breakdown") { open = !open }, contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val w = 9.dp.toPx()
                    val tl = androidx.compose.ui.geometry.Offset(w / 2, w / 2)
                    val sz = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
                    fun arc(c: androidx.compose.ui.graphics.Color, from: Float, sweep: Float) {
                        if (sweep > 0f) drawArc(c, -90f + 360f * from, 360f * sweep, false, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                    }
                    arc(if (over) LL.Sub else LL.Pos, 0f, 1f)
                    arc(spentColor, 0f, fSpent)
                    arc(heldColor, fSpent, fHeld.coerceAtMost(1f - fSpent))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Muted(if (over) "over budget" else "free to spend")
                    val fadeIn = llTween<Float>(200); val fadeOut = llTween<Float>(120)
                    androidx.compose.animation.AnimatedContent(rupiahShort(kotlin.math.abs(left)), label = "left", transitionSpec = {
                        androidx.compose.animation.fadeIn(fadeIn) togetherWith androidx.compose.animation.fadeOut(fadeOut)
                    }) { Text(it, style = LLType.Lead, color = if (over) LL.Amber else LL.Pos, maxLines = 1) }
                    Text(if (over) "of ${rupiahShort(budget)} budget" else "${(left * 100 / budget.coerceAtLeast(1))}% of ${rupiahShort(budget)}", style = LLType.Caption, color = LL.Text2)
                }
            }
            Muted(if (over) (if (open) "Tap the ring to hide" else "Tap the ring for the breakdown") else "Guilt-free: bills are already held back. Tap for the breakdown.", 13)
        }
        if (over) Muted("Move money in from a budget that has some left, under Category budgets.", 13)
        Reveal(open) {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Open budgets", onClick = onBudgets).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ideal != null) Box(Modifier.fillMaxWidth()) {
                    Text("Ideal by today: ${rupiahShort((budget * ideal).toLong())}", style = LLType.Micro, color = LL.Text, maxLines = 1,
                        modifier = Modifier.align(androidx.compose.ui.BiasAlignment((ideal * 2 - 1).coerceIn(-1f, 1f), 0f)))
                }
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                    val h = 8.dp.toPx(); val top = (size.height - h) / 2
                    val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
                    drawRoundRect(if (over) LL.Sub else LL.Pos, androidx.compose.ui.geometry.Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, h), r)
                    drawRect(heldColor, androidx.compose.ui.geometry.Offset(size.width * fSpent, top), androidx.compose.ui.geometry.Size(size.width * fHeld.coerceAtMost(1f - fSpent), h))
                    if (fSpent > 0f) drawRoundRect(spentColor, androidx.compose.ui.geometry.Offset(0f, top), androidx.compose.ui.geometry.Size(size.width * fSpent, h), r)
                    // where spending would be today on budget pace
                    if (ideal != null) drawRect(LL.Text, androidx.compose.ui.geometry.Offset(size.width * ideal - 1.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("Spent", spentColor, spent), Triple("Held for bills", heldColor, held), Triple("Free", LL.Pos, left.coerceAtLeast(0))).forEach { (label, c, v) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(c); Muted(label, maxLines = 1) }
                            Text(rupiahShort(v), style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text)
                        }
                    }
                }
            }
        }
    }
}

/** Home's category list in period mode: each envelope with what's left, then spending that has no envelope. */
@Composable
fun EnvelopeRows(state: UiState, vm: AppViewModel, key: String, envs: List<Envelope>, s: MonthSummary, waiting: List<com.localledger.spending.data.WaitingBill>, onDetail: (String?) -> Unit,
                 limit: Int? = null) {
    var covering by remember { mutableStateOf<String?>(null) }
    // limited (Home's short list): only the envelopes that matter most, nothing outside budgets
    val outside = if (limit != null) emptyList() else s.byCategory.filter { c -> envs.none { it.category == c.name } }
    // bills still to pay in categories without a budget: shown, so the whole month's spending is in one list
    val due = com.localledger.spending.data.billsOutside(waiting, envs.map { it.category }.toSet())
    val dueOnly = if (limit != null) emptyMap() else due.filterKeys { k -> outside.none { it.name == k } }
    // short ones first: they are the ones that need a decision
    val sorted = envs.sortedWith(compareBy<Envelope> { it.available >= 0 }.thenByDescending { it.spent }).let { if (limit != null) it.take(limit) else it }
    sorted.forEachIndexed { i, e ->
        if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
        val funded = e.budget + e.carriedIn + e.movesIn - e.movesOut
        Row(Modifier.fillMaxWidth().tappable(onClickLabel = "Open ${e.category}") { onDetail(e.category) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BudgetRing(e.category, state.plan.looks, if (funded > 0) (e.spent + e.billsAside).toFloat() / funded else 1f)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(e.category, color = LL.Text, style = LLType.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // fades between "left" and "short" so going over budget is noticed, not just swapped
                androidx.compose.animation.Crossfade(e.available >= 0, animationSpec = llTween(200), label = "short") { ok ->
                if (ok) Text("${rupiahShort(e.spent)} spent of ${rupiahShort(funded)}" + (if (e.carriedIn > 0) " · ${rupiahShort(e.carriedIn)} carried over" else "") +
                    if (e.billsAside > 0) " · ${rupiahShort(e.billsAside)} held for bills" else "", style = LLType.Small, color = LL.Muted)
                // overspent: a choice of where the money comes from, not a failure
                else Text("${rupiahShort(-e.available)} short · Move money in", style = LLType.Small, color = LL.Amber, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClickLabel = "Cover ${e.category}") { covering = e.category }.padding(vertical = 4.dp))
                }
            }
            // the answer is what's left; spending is the line under the name
            Text((if (e.available < 0) "–" else "") + rupiahShort(kotlin.math.abs(e.available)), style = LLType.Body, fontWeight = FontWeight.SemiBold,
                color = if (e.available < 0) LL.Amber else LL.Text)
        }
    }
    outside.forEachIndexed { i, c ->
        if (i > 0 || sorted.isNotEmpty()) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().tappable(onClickLabel = "Open ${c.name}") { onDetail(c.name) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BudgetRing(c.name, state.plan.looks, null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(c.name, color = LL.Text, style = LLType.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("No budget · not in free to spend" + (due[c.name]?.let { " · ${rupiahShort(it)} bill due" } ?: ""), style = LLType.Small, color = LL.Muted)
            }
            Text(rupiahShort(c.amount), style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text)
        }
    }
    dueOnly.entries.forEachIndexed { i, (cat, amt) ->
        if (i > 0 || sorted.isNotEmpty() || outside.isNotEmpty()) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().tappable(onClickLabel = "Open $cat") { onDetail(cat) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BudgetRing(cat, state.plan.looks, null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(cat, color = LL.Text, style = LLType.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Bill due · not paid yet", style = LLType.Small, color = LL.Muted)
            }
            Text(rupiahShort(amt), style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Muted)
        }
    }
    covering?.let { MoveSheet(state, vm, key, from = null, to = it) { covering = null } }
}
