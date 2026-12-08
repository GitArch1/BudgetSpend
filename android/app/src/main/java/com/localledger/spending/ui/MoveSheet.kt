package com.localledger.spending.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Allocation
import com.localledger.spending.data.EMERGENCY
import com.localledger.spending.data.Nudge
import com.localledger.spending.data.POT_PREFIX
import com.localledger.spending.data.Periods
import com.localledger.spending.data.envelopes
import com.localledger.spending.data.investStatus
import com.localledger.spending.data.nudge
import com.localledger.spending.data.potBalance
import com.localledger.spending.data.potOf
import com.localledger.spending.data.rupiah

/** How a move end reads: an envelope's name, a pot's name, or "Investment". */
fun endpointLabel(e: String): String = potOf(e)?.let { "$it pot" } ?: e

/**
 * Moves money in period [key]: from [from] (an envelope's leftover) or to [to] (an envelope to cover); the owner
 * picks the other end among envelopes, pots and Investment. Saves one move; real transfers show as to-dos.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoveSheet(state: UiState, vm: AppViewModel, key: String, from: String?, to: String?, onDismiss: () -> Unit) {
    val today = java.time.LocalDate.now()
    val envs = remember(state.txs, state.plan, key) { envelopes(state.txs, state.plan, key, today) }
    val left = envs.firstOrNull { it.category == from }?.available ?: 0
    val short = envs.firstOrNull { it.category == to }?.available?.let { -it } ?: 0
    var amount by remember(key, from, to) { mutableStateOf((if (from != null) left else short).coerceAtLeast(0).toString()) }
    var other by remember(key, from, to) { mutableStateOf<String?>(null) }
    val pots = state.plan.goals.map { POT_PREFIX + it.name }
    val options = if (from != null) envs.map { it.category }.filter { it != from } + pots + "Investment"
        else envs.filter { it.category != to && it.available > 0 }.map { it.category } + pots
    val amt = amount.toLongOrNull() ?: 0
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LL.Card) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Headline(if (from != null) "Move from $from" else "Cover ${to.orEmpty()}")
            Muted(if (from != null) "${rupiah(left)} left in $from" else "${rupiah(short)} over budget", 14)
            Label(if (from != null) "To" else "From")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { o ->
                    val extra = potOf(o)?.let { p -> state.plan.goals.firstOrNull { it.name == p }?.let { " · " + rupiah(potBalance(it, state.txs)) } }.orEmpty()
                    Chip(endpointLabel(o) + extra, other == o, onClick = { other = o })
                }
            }
            LLField(amount, { amount = it.filter(Char::isDigit) }, "Amount", Modifier.fillMaxWidth(), number = true, label = "Amount")
            // the 30% ceiling: past 30% invested, extra money belongs in Emergency first
            if (other == "Investment") {
                val n = nudge(investStatus(state.txs, key), state.plan.goals.firstOrNull { it.name == EMERGENCY }, state.txs, today, Periods.range(key))
                if (n is Nudge.Ceiling) Muted("You've hit 30%. Emergency is ${n.emergencyPercent}% full; the next extra rupiah should go there.", 13)
            }
            if (potOf(other.orEmpty()) != null || other == "Investment") Muted("After saving, transfer ${rupiah(amt)} from BCA yourself; it's ticked off when it shows up.", 12)
            if (potOf(other.orEmpty()) != null && to != null) Muted("Then move ${rupiah(amt)} back from your savings place to BCA.", 12)
            PrimaryButton("Save", enabled = other != null && amt > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                val o = other ?: return@PrimaryButton
                vm.saveMove(if (from != null) Allocation(key, o, amt, from) else Allocation(key, to.orEmpty(), amt, o))
                onDismiss()
            })
        }
    }
}
