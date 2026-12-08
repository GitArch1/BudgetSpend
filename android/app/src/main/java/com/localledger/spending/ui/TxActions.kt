package com.localledger.spending.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Tx
import com.localledger.spending.data.rupiah

/** Swipe a row left to delete it; the Undo bar (App) brings it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDelete(t: Tx, vm: AppViewModel, content: @Composable () -> Unit) {
    val haptics = rememberHaptics()
    val box = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { haptics.confirm(); vm.deleteWithUndo(t); true } else false
    })
    SwipeToDismissBox(box, enableDismissFromStartToEnd = false, backgroundContent = {
        Box(Modifier.fillMaxSize().clip(LLShape.Card).background(LL.Neg.copy(alpha = .25f)).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
            Glyph(LLIcons.Trash, LL.Neg, 22, "Delete")
        }
    }) { content() }
}

/** Long-press menu for a transaction: edit, pay from savings, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TxActionsSheet(state: UiState, vm: AppViewModel, t0: Tx, onEdit: (Tx) -> Unit, onDismiss: () -> Unit) {
    val t = state.txs.firstOrNull { it.ref == t0.ref } ?: t0 // live copy, so a pay-from pick shows at once
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LL.Card) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Muted("${dayLabel(t.date)} · ${rupiah(t.amount)}", 13)
            Headline(t.payee.ifBlank { t.type })
            if (t.note.isNotEmpty()) Text(t.note, style = LLType.Small, color = LL.Text2)
            LinkRow("Change category or details", t.category.ifBlank { "Uncategorized" }.replace("/", " › "), { onDismiss(); onEdit(t) }, icon = LLIcons.Edit)
            if (t.isSpending && state.plan.goals.isNotEmpty()) PayFrom(state, t, t.fromPot) { vm.setPaidFrom(t, it) }
            LinkRow("Delete", "Undo shows for a few seconds", { onDismiss(); vm.deleteWithUndo(t) }, icon = LLIcons.Trash)
        }
    }
}
