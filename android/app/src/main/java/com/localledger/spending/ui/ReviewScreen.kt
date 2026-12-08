package com.localledger.spending.ui

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.reviewQueue
import com.localledger.spending.data.rupiah

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewScreen(state: UiState, vm: AppViewModel, onClose: () -> Unit) {
    var swipeLearned by remember { mutableStateOf(vm.prefs.reviewSwipeLearned) }
    fun learnSwipe() { if (!swipeLearned) { swipeLearned = true; vm.prefs.reviewSwipeLearned = true } }
    val queue = reviewQueue(state.txs)
    // this visit's list: everything that was waiting, plus new arrivals; saved ones stay so ‹ can go back to them
    var session by rememberSaveable { mutableStateOf(listOf<String>()) }
    val order = session + queue.map { it.ref }.filter { it !in session }
    LaunchedEffect(order) { if (order != session) session = order }
    val byRef = state.txs.associateBy { it.ref }
    val items = order.mapNotNull { byRef[it] }
    var index by rememberSaveable { mutableStateOf(0) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    val i = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val allSaved = items.none { !it.reviewed }
    val tx = if (items.isEmpty() || (allSaved && !browsing)) null else items[i]
    var query by rememberSaveable { mutableStateOf("") }
    var remember by remember(tx?.ref) { mutableStateOf(true) }
    // "" = the monthly budget; a goal name = that savings pot pays, so the budget doesn't
    var from by remember(tx?.ref) { mutableStateOf(tx?.fromPot.orEmpty()) }
    var confirmAll by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    fun go(to: Int) { index = to; query = "" }
    // one tap saves the category and moves on to the next transaction still waiting
    fun saveAs(c: String) {
        val t = tx ?: return
        haptics.confirm()
        vm.saveCategory(t, c, remember)
        if (!t.isIncome) vm.setPaidFrom(t, from)
        val next = items.indices.firstOrNull { it > i && !items[it].reviewed } ?: items.indices.firstOrNull { it < i && !items[it].reviewed }
        if (next != null) go(next) else { browsing = false; query = "" }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val saved = items.count { it.reviewed }
            ScreenHeader("Review", onBack = onClose, trailing = when {
                tx != null -> ({ Pill("${i + 1} of ${items.size}" + if (saved > 0) " · $saved saved" else "", LL.Amber) })
                state.loaded -> ({ Pill("Done", LL.Pos) })
                else -> null
            })
            if (NotLoaded(state)) return@Column
            if (tx != null && items.size > 1) Bar((i + 1).toFloat() / items.size, LL.Amber, height = 4)
            if (tx == null) {
                Column(Modifier.fillMaxWidth().card().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconTile(LLIcons.Check, LL.Pos, 56)
                    CardTitle("All caught up")
                    if (items.isNotEmpty()) TextButton(onClick = { browsing = true; go(items.lastIndex) }) { Text("See saved", color = LL.Muted) }
                }
                return@Column
            }
            if (tx.reviewed) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Glyph(LLIcons.Check, LL.Pos, 16)
                Text("Saved as ${tx.category.ifBlank { "Uncategorized" }.replace("/", " › ")}" + (if (tx.fromPot.isNotEmpty()) " · from ${tx.fromPot}" else ""), color = LL.Pos, style = LLType.Small, fontWeight = FontWeight.SemiBold)
            }
            if (!swipeLearned && !tx.reviewed) Muted(if (i < items.lastIndex) "Swipe right to save with the suggested category, left to skip" else "Swipe right to save with the suggested category", 13)
            val off = reduceMotion()
            androidx.compose.animation.AnimatedContent(i to tx, contentKey = { it.second.ref }, label = "tx", transitionSpec = {
                val dir = if (targetState.first >= initialState.first) 1 else -1
                if (off) androidx.compose.animation.fadeIn(androidx.compose.animation.core.snap()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.snap())
                else (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(200, easing = EaseOut)) { w -> dir * w / 8 } +
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, easing = EaseOut))) togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100, easing = EaseOut))
            }) { (k, t) ->
                // swipe right: save with the suggested category; left: skip to the next one
                SwipeCard(t.ref, t.category.takeIf { it.isNotBlank() }?.replace("/", " › "), canSkip = k < items.lastIndex,
                    onSave = { learnSwipe(); saveAs(t.category) }, onSkip = { learnSwipe(); go(k + 1) }) {
                    // the payment itself, centred: who, how much, when
                    Column(Modifier.fillMaxWidth().card().padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val tint = if (t.isIncome) LL.Pos else LL.category(t.root.ifBlank { t.payee })
                        Box(Modifier.size(52.dp).clip(LLShape.Button).background(tint.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                            Text(prettyPayee(t.payee).take(1).ifBlank { "·" }, style = LLType.Headline, color = tint)
                        }
                        Text(prettyPayee(t.payee).ifBlank { t.payee }, style = LLType.CardTitle, color = LL.Text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(rupiah(t.amount), style = LLType.Lead, color = if (t.isIncome) LL.Pos else LL.Text)
                        Muted(dayLabel(t.date) + ". " + t.type.ifBlank { "Payment" } + if (t.location.isNotBlank()) ". ${t.location}" else "", 13)
                    }
                }
            }
            // was it worth it? one tap, kept on this phone; Insights turns the answers into where your joy is
            if (!tx.isIncome && !tx.isOwnTransfer) WorthItRow(Joy.ratings[tx.ref]) { Joy.set(vm.prefs, tx.ref, it) }
            if (!tx.isIncome && state.plan.goals.isNotEmpty()) PayFrom(state, tx, from) { from = it }
            if (!tx.isIncome && !tx.isOwnTransfer && state.plan.bills.isNotEmpty()) PaysBill(state, tx) { name ->
                vm.setPaysBill(tx, name)
                // a bill picked: reconcile in one tap, saved with the bill's category (or the suggested one) and on to the next
                val cat = state.plan.bills.firstOrNull { it.name == name }?.category?.ifBlank { null } ?: tx.category
                if (name.isNotEmpty() && name != com.localledger.spending.data.NOT_A_BILL && cat.isNotBlank()) saveAs(cat)
            }
            Column(Modifier.fillMaxWidth().card().padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // why this suggestion, and what the budget keeps if you save it
                val same = state.txs.filter { it.reviewed && it.ref != tx.ref && it.payee == tx.payee }.sortedByDescending { it.date }.take(3)
                if (tx.category.isNotBlank() && same.size >= 2 && same.all { it.category == tx.category })
                    Muted("Your last ${same.size} payments to ${prettyPayee(tx.payee)} went to ${tx.category.replace("/", " › ")}.", 13)
                if (tx.category.isNotBlank() && !tx.isIncome && tx.fromPot.isEmpty()) {
                    val today = java.time.LocalDate.now()
                    val key = com.localledger.spending.data.Periods.key(today.toString())
                    val env = if (tx.period == key) com.localledger.spending.data.envelopes(state.txs, state.plan, key, today).firstOrNull { it.category == tx.root } else null
                    if (env != null) Column(Modifier.fillMaxWidth().clip(LLShape.Inner).background(LL.Sub).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (env.available >= 0) Text("${env.category} keeps ${rupiah(env.available)}", style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text)
                        else Text("${env.category} would be ${rupiah(-env.available)} short", style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Amber)
                        Muted(if (env.available >= 0) "${rupiah(env.available + tx.amount)} left before this payment" else "Cover it from another budget on Home", 13)
                    }
                }
                if (tx.category.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(LLShape.Button).background(LL.Coral)
                            .clickable(onClickLabel = "Save as ${tx.category}") { saveAs(tx.category) }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Glyph(LLIcons.Check, LL.OnCoral, 18)
                        Text("Save as " + tx.category.replace("/", " › "), Modifier.weight(1f), color = LL.OnCoral, fontWeight = FontWeight.SemiBold, style = LLType.Small,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                // categories with subcategories go last: still tappable, but the top spots go to the specific ones
                // income gets income categories; spending never sees them
                val all = (if (tx.isIncome) (com.localledger.spending.data.INCOME_CATEGORIES + state.categories.filter { com.localledger.spending.data.isIncomeCategory(it) } +
                    state.plan.goals.map { com.localledger.spending.data.potPath(it.name) }).distinct()
                    else state.categories.filterNot { com.localledger.spending.data.isIncomeCategory(it) }).filter { it.isNotBlank() }.sortedBy { c -> state.categories.any { it.startsWith("$c/") } }
                val q = query.trim()
                val hits = if (q.isEmpty()) all else all.filter { it.contains(q, ignoreCase = true) }
                hits.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c -> CategoryPick(c, state, c == tx.category, Modifier.weight(1f)) { saveAs(c) } }
                        repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
                if (q.isNotEmpty() && hits.isEmpty()) Muted("No category matches “$q”.", 14)
                LLField(query, { query = it }, "Search or add category", Modifier.fillMaxWidth())
                if (q.isNotEmpty() && all.none { it.equals(q, ignoreCase = true) }) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(LLShape.Card).border(1.dp, LL.Muted, LLShape.Card)
                            .clickable { saveAs(vm.addCategory(q)) },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) { Text("+ Create “$q” and save", color = LL.Text, fontWeight = FontWeight.SemiBold) }
                }
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                SwitchRow("Always for this payee", "", remember, LLIcons.Repeat) { remember = it }
            }
            if (queue.size > 5) TextButton(onClick = { confirmAll = true }) { Text("Mark all ${queue.size} as reviewed", color = LL.Muted) }
        }
        if (tx != null) {
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                NavButton(LLIcons.ChevronLeft, "Previous transaction", i > 0) { go(i - 1) }
                Text("${i + 1} / ${items.size}", Modifier.weight(1f), color = LL.Muted, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                NavButton(LLIcons.ChevronRight, "Next transaction", i < items.lastIndex) { go(i + 1) }
            }
        }
    }
    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Mark all ${queue.size} as reviewed?") },
            text = { Text("They keep their current categories.") },
            confirmButton = { TextButton(onClick = { vm.markAllReviewed(queue.map { it.ref }.toSet()); confirmAll = false }) { Text("Mark all") } },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } },
        )
    }
}

/**
 * Drag the card sideways: right saves it as [saveLabel] (when there is a suggestion), left skips it. The card stays under
 * the finger, a flick is enough (where the throw would land decides, not where the finger let go), and anything short of
 * the line springs back. A tick when crossing the line tells you letting go will act.
 */
@Composable
private fun SwipeCard(key: String, saveLabel: String?, canSkip: Boolean, onSave: () -> Unit, onSkip: () -> Unit, content: @Composable () -> Unit) {
    val x = remember(key) { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberHaptics()
    val still = reduceMotion()
    var width by remember { mutableStateOf(1f) }
    var armed by remember(key) { mutableStateOf(0) }
    val tracker = remember(key) { androidx.compose.ui.input.pointer.util.VelocityTracker() }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }) {
        val p = x.value / width
        // what letting go will do, revealed under the card
        if (p > 0.02f && saveLabel != null) Row(Modifier.matchParentSize().clip(LLShape.Card).background(LL.Pos.copy(alpha = .18f)).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Glyph(LLIcons.Check, LL.Pos, 20); Text(" Save as $saveLabel", color = LL.Pos, style = LLType.Small, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        if (p < -0.02f && canSkip) Row(Modifier.matchParentSize().clip(LLShape.Card).background(LL.Sub).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            Text("Skip ", color = LL.Text2, style = LLType.Small, fontWeight = FontWeight.SemiBold); Glyph(LLIcons.ChevronRight, LL.Text2, 20)
        }
        Box(
            Modifier.pointerInput(key, saveLabel, canSkip) {
                val line = width * 0.4f
                var raw = 0f   // where the finger has taken the card; kept here so no move is lost between frames
                detectHorizontalDragGestures(
                    // catch the card wherever it is, even mid-spring
                    onDragStart = { tracker.resetTracking(); raw = x.value; scope.launch { x.stop() } },
                    onDragCancel = { scope.launch { x.animateTo(0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)) } },
                    onDragEnd = {
                        val v = tracker.calculateVelocity().x
                        // Apple's momentum projection (deceleration 0.998): where a flick would come to rest
                        val landing = x.value + v / 1000f * 0.998f / (1f - 0.998f)
                        scope.launch {
                            when {
                                landing > line && saveLabel != null -> { x.animateTo(width * 1.3f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium), v); onSave() }
                                landing < -line && canSkip -> { x.animateTo(-width * 1.3f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium), v); onSkip() }
                                // back home; a little bounce only because the finger threw it
                                else -> x.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), v)
                            }
                        }
                    },
                ) { change, dx ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    raw += dx
                    val blocked = (raw > 0 && saveLabel == null) || (raw < 0 && !canSkip)
                    val next = if (blocked) rubberband(raw, width) else raw // resists more the further it goes where there's nothing to do
                    val nowArmed = when { next > line && saveLabel != null -> 1; next < -line && canSkip -> -1; else -> 0 }
                    if (nowArmed != armed && nowArmed != 0) haptics.tick()
                    armed = nowArmed
                    scope.launch { x.snapTo(next) }
                }
            }.graphicsLayer { translationX = x.value; rotationZ = if (still) 0f else x.value / width * 4f },
        ) { content() }
    }
}

/**
 * Which Plan bill this payment settles. Picking one links them, so the bill's placeholder ("waiting to pay") goes away
 * even when the payee or amount doesn't look like the bill. Bills still waiting this period come first.
 */
@Composable
internal fun PaysBill(state: UiState, tx: com.localledger.spending.data.Tx, choice: String? = null, framed: Boolean = true, onPick: (String) -> Unit) {
    val range = com.localledger.spending.data.Periods.range(tx.period)
    val waiting = com.localledger.spending.data.waitingBills(state.txs.filter { it.ref != tx.ref }, state.plan.bills, java.time.LocalDate.parse(tx.day), range).map { it.bill.name }.toSet()
    val auto = autoBill(state, tx)
    // [choice]: a pick not saved yet (the edit sheet); null = what's saved
    val picked = choice?.let { if (it == com.localledger.spending.data.NOT_A_BILL) "" else it } ?: billOf(state, tx)
    val bills = state.plan.bills.sortedBy { if (it.name in waiting || it.name == picked) 0 else 1 }
    Column(if (framed) Modifier.fillMaxWidth().card().padding(16.dp) else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (framed) Label("Pays a bill")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FromChip("Not a bill", "Just a payment", picked.isEmpty(), true, "Mark as") { onPick(com.localledger.spending.data.NOT_A_BILL) }
            bills.forEach { b ->
                FromChip(b.name, com.localledger.spending.data.rupiahShort(b.amount) + when { b.name == auto -> " · matched"; b.name in waiting -> " · waiting"; else -> " · paid" },
                    picked == b.name, true, "Settles") { onPick(b.name) }
            }
        }
        state.plan.bills.firstOrNull { it.name == picked }?.let { b ->
            val diff = tx.amount - b.amount
            Text(when {
                b.amount <= 0 || diff == 0L -> "Settles ${b.name}, so it stops showing as waiting to pay."
                diff < 0 -> "Pays ${rupiah(tx.amount)} of ${rupiah(b.amount)}. The other ${rupiah(-diff)} stays on as waiting to pay."
                else -> "Settles ${b.name}. It's ${rupiah(diff)} more than the bill; the whole ${rupiah(tx.amount)} counts as spending."
            }, style = LLType.Caption, color = LL.Muted)
        } ?: Text("Pick the bill this pays to settle it. Saves the payment with the bill's category.", style = LLType.Caption, color = LL.Muted)
    }
}

/** The bill [tx] would match by payee and amount (within 10%) if it isn't linked or marked "not a bill"; "" = none. */
internal fun autoBill(state: UiState, tx: com.localledger.spending.data.Tx): String = if (tx.paysBill.isNotEmpty()) "" else state.plan.bills.firstOrNull { b ->
    com.localledger.spending.data.payeeMatchesBill(tx.payee, b.name) && (b.amount <= 0 || kotlin.math.abs(tx.amount - b.amount) * 10 <= b.amount) }?.name.orEmpty()

/** The bill [tx] settles now: linked by hand, else matched by payee; "" = none. */
internal fun billOf(state: UiState, tx: com.localledger.spending.data.Tx): String =
    if (tx.paysBill == com.localledger.spending.data.NOT_A_BILL) "" else tx.paysBill.ifEmpty { autoBill(state, tx) }

/** Monthly budget or one of the savings pots (Plan › Goals): the pick applies when a category is tapped. */
@Composable
internal fun PayFrom(state: UiState, tx: com.localledger.spending.data.Tx, from: String, framed: Boolean = true, onPick: (String) -> Unit) {
    // a pot's balance without this transaction, so going back to a saved one doesn't count it twice
    fun balance(g: com.localledger.spending.data.Goal) = com.localledger.spending.data.potBalance(g, state.txs) + if (tx.fromPot == g.name) tx.amount else 0
    Column(if (framed) Modifier.fillMaxWidth().card().padding(16.dp) else Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (framed) Label("Pay from")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FromChip("Monthly budget", "Counts in its category", from.isEmpty(), true) { onPick("") }
            state.plan.goals.forEach { g ->
                val bal = balance(g)
                val enough = bal >= tx.amount
                FromChip(g.name, if (enough) rupiah(bal) else "Not enough", from == g.name, enough) { onPick(g.name) }
            }
        }
        val pot = state.plan.goals.firstOrNull { it.name == from }
        if (pot != null) Text("Not counted in your monthly budget. Takes ${rupiah(tx.amount)} out of ${pot.name}, leaving ${rupiah(balance(pot) - tx.amount)}.",
            color = LL.Pos, style = LLType.Caption)
        else Muted("Counts against your monthly budget, like any spending.")
    }
}

@Composable
private fun FromChip(name: String, sub: String, on: Boolean, enabled: Boolean, action: String = "Pay from", onClick: () -> Unit) {
    Column(
        Modifier.heightIn(min = 48.dp).clip(LLShape.Small).background(if (on) LL.Sub else LL.Fill)
            .border(if (on) 1.dp else 0.dp, if (on) LL.Muted else Color.Transparent, LLShape.Small)
            .clickable(enabled = enabled, onClickLabel = "$action $name", onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(name, color = if (enabled) LL.Text else LL.Disabled, style = LLType.Caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(sub, color = if (enabled) LL.Muted else LL.Disabled, style = LLType.Micro, maxLines = 1)
    }
}

/** Category tile for one-tap review: icon, name, and its parent for subcategories. */
@Composable
private fun CategoryPick(path: String, state: UiState, current: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 76.dp).clip(LLShape.Card).background(if (current) LL.Coral.copy(alpha = .16f) else LL.Fill)
            .border(if (current) 1.dp else 0.dp, if (current) LL.Coral else Color.Transparent, LLShape.Card)
            .clickable(onClickLabel = "Save as ${path.replace("/", " › ")}", onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CategoryTile(path, state.plan.looks, 28)
        Text(path.substringAfterLast('/'), color = LL.Text, style = LLType.Caption, fontWeight = FontWeight.Medium, maxLines = 2, lineHeight = 14.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if ('/' in path) Text(path.substringBeforeLast('/').substringAfterLast('/'), color = LL.Muted, style = LLType.Micro, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** 52 dp square ‹ / › button; greyed out at the first and last transaction. */
@Composable
private fun NavButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(LLShape.Card).background(LL.Sub).clickable(enabled = enabled, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Glyph(icon, if (enabled) LL.Text else LL.Disabled, 24)
    }
}
