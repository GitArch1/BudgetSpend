package com.localledger.spending.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

/**
 * A bottom sheet for editing. While [changed], swiping it down, tapping outside or Back asks "Discard changes?" first,
 * so nothing typed is lost without saying so. Its Save button calls [onDismiss] itself after saving, which closes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheet(changed: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val dirty by rememberUpdatedState(changed)
    var warn by remember { mutableStateOf(false) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { v ->
        if (v == SheetValue.Hidden && dirty) { warn = true; false } else true
    })
    ModalBottomSheet(onDismissRequest = { if (dirty) warn = true else onDismiss() }, sheetState = sheet, containerColor = LL.Card, content = content)
    if (warn) AlertDialog(
        onDismissRequest = { warn = false },
        title = { Text("Discard changes?") },
        text = { Text("You haven't saved. Tap Save changes to keep them.") },
        confirmButton = { TextButton(onClick = { warn = false; onDismiss() }) { Text("Discard", color = LL.Neg) } },
        dismissButton = { TextButton(onClick = { warn = false }) { Text("Keep editing") } },
    )
}
