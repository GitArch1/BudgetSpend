package com.localledger.spending.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/** Plan's three tabs. */
enum class PlanTab { Budget, Goals, Bills }

/** Where a tap elsewhere wants Plan to open: a tab, and optionally the goal, bill or budget category to show. */
data class PlanTarget(val tab: PlanTab, val goal: String? = null, val bill: String? = null, val category: String? = null)

/**
 * Marks the thing a tap from elsewhere asked for: scrolls it into view and outlines it for a moment.
 * Does nothing when [on] is false.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.compose.runtime.Composable
fun androidx.compose.ui.Modifier.spotlight(on: Boolean, shape: androidx.compose.ui.graphics.Shape = LLShape.Card): androidx.compose.ui.Modifier {
    if (!on) return this
    val req = androidx.compose.runtime.remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var lit by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)   // let the tab lay out first
        req.bringIntoView()
        kotlinx.coroutines.delay(1500)
        lit = false
    }
    return this.then(androidx.compose.ui.Modifier.bringIntoViewRequester(req))
        .then(if (lit) androidx.compose.ui.Modifier.border(1.dp, LL.Text2, shape) else androidx.compose.ui.Modifier)
}
