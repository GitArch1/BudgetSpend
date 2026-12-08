package com.localledger.spending.ui

import androidx.compose.ui.draw.drawBehind

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Bill
import com.localledger.spending.data.CatNode
import com.localledger.spending.data.Goal
import com.localledger.spending.data.Look
import com.localledger.spending.data.goalKey
import com.localledger.spending.data.Period
import com.localledger.spending.data.budgetForPeriod
import com.localledger.spending.data.categoryTree
import com.localledger.spending.data.potBalance
import com.localledger.spending.data.goalStreak
import com.localledger.spending.data.goalDepositsByMonth
import com.localledger.spending.data.nextMilestone
import com.localledger.spending.data.waitingBills
import com.localledger.spending.data.billsAsideIn
import com.localledger.spending.data.latestMonth
import com.localledger.spending.data.months
import com.localledger.spending.data.monthBudgetTotal
import com.localledger.spending.data.monthName
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.rupiahShort
import com.localledger.spending.data.movedIn
import com.localledger.spending.data.splitBudget
import com.localledger.spending.data.summarize
import java.time.LocalDate



@Composable
fun PlanScreen(state: UiState, vm: AppViewModel, target: PlanTarget?, onTargetUsed: () -> Unit, onMonthReview: (String) -> Unit, onAdd: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(PlanTab.Budget) }
    // a tap elsewhere (Home, Transactions) asked for a tab and maybe one goal, bill or category: open it once
    var focus by remember { mutableStateOf<PlanTarget?>(null) }
    LaunchedEffect(target) { if (target != null) { tab = target.tab; focus = target; onTargetUsed() } }
    val all = months(state.txs)
    var month by rememberSaveable(all.lastOrNull()) { mutableStateOf(latestMonth(state.txs) ?: LocalDate.now().toString().take(7)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // the month stepper only means something on Budget; the other tabs keep its 48dp height so the header never jumps
        ScreenHeader("Plan", trailing = {
            if (tab == PlanTab.Budget && all.isNotEmpty()) MonthStepper(month, all, current = com.localledger.spending.data.Periods.key(LocalDate.now().toString())) { month = it }
            else Box(Modifier.height(48.dp))
        })
        if (NotLoaded(state)) return@Column
        Segmented(PlanTab.entries, tab, { it.name }, { tab = it; focus = null })
        when (tab) {
            PlanTab.Budget -> BudgetTab(state, vm, month, focus?.category) { onMonthReview(month) }
            PlanTab.Bills -> BillsTab(state, vm, focus?.bill)
            PlanTab.Goals -> GoalsTab(state, vm, focus?.goal)
        }
    }
}

// ---------------- Budget ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetTab(state: UiState, vm: AppViewModel, month: String, focus: String?, onMonthReview: () -> Unit) {
    var period by rememberSaveable { mutableStateOf(Period.Month) }
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    // open the parents of the asked-for category so its row is on screen
    LaunchedEffect(focus) { focus?.split('/')?.let { p -> expanded = expanded + (1 until p.size).map { p.take(it).joinToString("/") } } }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }

    val monthly = monthBudgetTotal(state.plan, month)
    val budget = budgetForPeriod(monthly, period, month)
    val spent = when (period) {
        Period.Month -> summarize(state.txs.filter { it.fromPot.isEmpty() }, month).spent
        Period.Year -> state.txs.filter { it.month.startsWith(month.take(4)) && it.countsInBudget }.sumOf { it.amount }
        Period.Week -> lastWeekStart(state).let { start -> state.txs.filter { it.countsInBudget && it.day > start }.sumOf { it.amount } }
    }
    val left = budget - spent
    // the plan's spine: the salary cut into investing, goals, budgets and what has no job yet
    run {
        val sal = com.localledger.spending.data.investStatus(state.txs, month).salary
        val end = com.localledger.spending.data.budgetsAt(state.plan, com.localledger.spending.data.Periods.range(month).endInclusive).ifEmpty { state.plan.budgets }
        if (sal > 0) SalaryPlan(sal, com.localledger.spending.data.salarySplit(sal, state.plan, state.txs, LocalDate.now(), end),
            com.localledger.spending.data.unassigned(sal, state.plan, state.txs, LocalDate.now(), end))
    }
    Column(Modifier.fillMaxWidth().card().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(if (left >= 0) "Left to spend" else "Over budget")
            Spacer1()
            Segmented(Period.entries, period, { it.name }, { period = it }, Modifier.width(170.dp))
        }
        Lead(rupiah(kotlin.math.abs(left)), if (left >= 0) LL.Text else LL.Neg)
        Muted(if (budget > 0) "${rupiah(spent)} of ${rupiah(budget)} · ${spent * 100 / budget}%" else "No budget yet")
        // L1 budgets are the budget; L2+ only split them up, so they never add to this total
        Box(Modifier.padding(top = 12.dp, end = 8.dp)) { Bar(if (budget > 0) spent.toFloat() / budget else 0f, if (left >= 0) LL.Pos else LL.Neg, height = 6) }
    }
    // where the money goes: with a salary, its split (budgets, 30% investing, goals, not budgeted yet); without one, how the budgets split
    val salary = com.localledger.spending.data.investStatus(state.txs, month).salary
    val atEnd = com.localledger.spending.data.budgetsAt(state.plan, com.localledger.spending.data.Periods.range(month).endInclusive).ifEmpty { state.plan.budgets }
    if (salary > 0) {
        // shown first, above Left to spend (see SalaryPlan's call at the top)
    } else {
        val parts = atEnd.filterKeys { '/' !in it && it !in com.localledger.spending.data.NOT_SPENDING && !com.localledger.spending.data.isIncomeCategory(it) && atEnd.getValue(it) > 0 }
            .toList().sortedByDescending { it.second }
        if (parts.isNotEmpty()) {
            SalarySplit("How your budget is split · ${rupiah(parts.sumOf { it.second })}", 0, parts, 0, state.plan.looks)
            Muted("Once your salary syncs, this shows it against your salary too.", 12, Modifier.padding(horizontal = 4.dp))
        }
    }
    LinkRow("Payday review · ${monthName(month)}", "", onMonthReview, badgeColor = LL.Pos, icon = LLIcons.Review)

    // Edit mode: every move shows at once and is saved straight away (writes queue up one at a time)
    var reorder by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()
    // spending categories first; Investment and Transfer to People last, in their own section (they can have a target too)
    val tree = categoryTree(state.categories.filterNot { com.localledger.spending.data.isIncomeCategory(it) }, state.plan.order).sortedBy { it.path in com.localledger.spending.data.NOT_SPENDING }
    // bills not paid yet this month count against their category's budget
    val waitingNow = if (month == com.localledger.spending.data.Periods.key(java.time.LocalDate.now().toString())) waitingBills(state.txs, state.plan.bills, java.time.LocalDate.now(), com.localledger.spending.data.Periods.range(month)) else emptyList()
    val firstOther = tree.firstOrNull { it.path in com.localledger.spending.data.NOT_SPENDING && it.path != INVESTMENT }?.path
    fun siblingsOf(path: String): List<String> =
        if ('/' in path) findNode(tree, path.substringBeforeLast('/'))?.children?.map { it.path }.orEmpty() else tree.map { it.path }
    fun move(path: String, by: Int) {
        val sibs = siblingsOf(path)
        val i = sibs.indexOf(path)
        val j = (i + by).coerceIn(0, sibs.lastIndex)
        if (i < 0 || i == j) return
        vm.setOrder(listOf(sibs.toMutableList().apply { removeAt(i); add(j, path) }))
    }
    fun finishReorder() { reorder = false; confirmDelete = null }

    ListCard {
        Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CardTitle("Monthly budgets")
            Spacer1()
            Text(if (reorder) "Done" else "Edit", color = LL.Text, fontWeight = FontWeight.SemiBold, style = LLType.Small,
                modifier = Modifier.clip(LLShape.Small).background(if (reorder) LL.Border else LL.Sub)
                    .then(if (reorder) Modifier.border(1.dp, LL.Muted, LLShape.Small) else Modifier)
                    .clickable { if (reorder) finishReorder() else reorder = true }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 16.dp))
        }
        Box(Modifier.height(6.dp))
        fun flat(nodes: List<CatNode>): List<CatNode> = nodes.flatMap { listOf(it) + if (it.path in expanded) flat(it.children) else emptyList() }
        flat(tree.filter { it.path != INVESTMENT }).forEach { n ->  // Investment has its own card below
          key(n.path) {
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            if (n.path == firstOther) {
                Column(Modifier.fillMaxWidth().background(LL.Bg.copy(alpha = .4f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Label("Not counted as spending")
                }
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            }
            val aside = billsAsideIn(waitingNow, n.path)
            val s = movedIn(state.txs, n.path, month) + aside
            val b = state.plan.budgets[n.path] ?: 0
            val sibs = siblingsOf(n.path)
            val at = sibs.indexOf(n.path)
            val onDrag by rememberUpdatedState<(Int) -> Unit> { by -> move(n.path, by) }
            val room by rememberUpdatedState(at to (sibs.lastIndex - at))   // places it can move up / down
            var dragged by remember { mutableStateOf(0f) }
            var dragging by remember { mutableStateOf(false) }
            var rowPx by remember { mutableStateOf(1f) }
            // 1:1 with the finger; past the ends of its group it resists (rubber band); on release it springs home
            val edge = (dragged < 0 && at <= 0) || (dragged > 0 && at >= sibs.lastIndex)
            val follow = if (edge) rubberband(dragged, rowPx) else dragged
            val shown by androidx.compose.animation.core.animateFloatAsState(if (dragging) follow else 0f,
                if (dragging) androidx.compose.animation.core.snap() else llSpring(), label = "drag")
            Row(Modifier.fillMaxWidth().spotlight(n.path == focus, LLShape.Small).onSizeChanged { rowPx = it.height.toFloat().coerceAtLeast(1f) }
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = shown; shadowElevation = if (dragging) 16f else 0f }
                .background(if (dragging) LL.Sub else if (n.depth > 0) LL.Nested else Color.Transparent), verticalAlignment = Alignment.CenterVertically) {
                if (reorder) {
                    Box(Modifier.size(40.dp, 60.dp).pointerInput(n.path) {
                        detectVerticalDragGestures(
                            onDragStart = { dragging = true; dragged = 0f },
                            onDragEnd = { dragging = false }, onDragCancel = { dragging = false },
                        ) { change, dy ->
                            change.consume()
                            dragged += dy
                            // move by whole rows, only as far as the group allows; the rest stays under the finger
                            val want = (dragged / rowPx).toInt()
                            val steps = want.coerceIn(-room.first, room.second)
                            if (steps != 0) { onDrag(steps); dragged -= steps * rowPx; haptics.tick() }
                        }
                    }.semantics { contentDescription = "Drag to move ${n.name}" }, contentAlignment = Alignment.Center) { Glyph(LLIcons.Grip, LL.Muted, 20) }
                }
                Box(Modifier.width((n.depth * 14).dp))
                if (n.children.isNotEmpty()) {
                    Box(Modifier.size(48.dp, 60.dp).clickable(onClickLabel = if (n.path in expanded) "Hide subcategories" else "Show subcategories") {
                        expanded = if (n.path in expanded) expanded - n.path else expanded + n.path
                    }, contentAlignment = Alignment.Center) { Glyph(LLIcons.ChevronRight, LL.Muted, 20, description = if (n.path in expanded) "Hide subcategories of ${n.name}" else "Show subcategories of ${n.name}", modifier = Modifier.rotate(if (n.path in expanded) 90f else 0f)) }
                } else Box(Modifier.width(44.dp)) // same column as the chevron, so every icon lines up
                Column(Modifier.weight(1f).clickable(enabled = !reorder) { editing = n.path }.heightIn(min = 60.dp).padding(top = 12.dp, bottom = 12.dp, end = if (reorder) 4.dp else 16.dp, start = 4.dp),
                    verticalArrangement = Arrangement.Center) {
                    // same row as Home's category budgets: ring = share of budget used
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BudgetRing(n.path, state.plan.looks, if (b > 0) s.toFloat() / b else null, if (n.depth > 0) 34 else 46)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(n.name, color = if (n.depth > 0) LL.Text2 else LL.Text, fontSize = if (n.depth > 0) 14.sp else 16.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val split = splitBudget(state.plan, n.path)
                            Text(when {
                                b > 0 && s > b -> "Over by ${rupiah(s - b)}"
                                b > 0 && split > b -> "${rupiah(b - s)} left · subs over"
                                b > 0 -> "${rupiah(b - s)} left to spend"
                                else -> "No limit set"
                            } + if (aside > 0) " · ${rupiahShort(aside)} held for bills" else "", style = LLType.Small, color = if (b in 1 until s) LL.Neg else LL.Muted, fontWeight = if (b in 1 until s) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(rupiahShort(s), fontSize = if (n.depth > 0) 14.sp else 16.sp, fontWeight = FontWeight.SemiBold, color = if (n.depth > 0) LL.Text2 else LL.Text)
                            // last month's actual, so a budget is set from what really happened
                            if (n.depth == 0) movedIn(state.txs, n.path, com.localledger.spending.data.prevMonth(month)).takeIf { it > 0 }?.let { Muted("${monthName(com.localledger.spending.data.prevMonth(month)).take(3)}: ${rupiahShort(it)}") }
                        }
                    }
                }
                if (reorder) {
                    Box(Modifier.size(48.dp, 60.dp).clickable(onClickLabel = "Delete ${n.name}") { confirmDelete = if (confirmDelete == n.path) null else n.path },
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(LL.Neg), contentAlignment = Alignment.Center) { Glyph(LLIcons.Minus, LL.OnCoral, 14) }
                    }
                    Column(Modifier.padding(end = 8.dp)) {
                        ArrowButton(LLIcons.ChevronUp, "Move ${n.name} up", at > 0) { move(n.path, -1) }
                        ArrowButton(LLIcons.ChevronDown, "Move ${n.name} down", at in 0 until sibs.lastIndex) { move(n.path, 1) }
                    }
                }
            }
            Reveal(confirmDelete == n.path) { DeleteConfirm(n.path, n.children.isNotEmpty(), onKeep = { confirmDelete = null }) { haptics.reject(); vm.removeCategory(n.path); confirmDelete = null } }
          }
        }
        HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().clickable { adding = true }.heightIn(min = 48.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(LLIcons.Plus, LL.Muted, 18); Text("Add category", color = LL.Muted, fontWeight = FontWeight.SemiBold)
        }
    }
    Box(Modifier.spotlight(focus == INVESTMENT || focus?.startsWith("$INVESTMENT/") == true)) {
        SavingsCard(state, amountOf = { p -> movedIn(state.txs, p, month) }, showTargets = true, onRow = { editing = it })
    }

    editing?.let { path ->
        val saved = state.plan.budgets[path] ?: 0
        val oldName = path.substringAfterLast('/')
        var amount by remember(path) { mutableStateOf(state.plan.budgets[path]?.toString().orEmpty()) }
        var newName by remember(path) { mutableStateOf(oldName) }
        var taken by remember(path) { mutableStateOf(false) }
        var child by remember(path) { mutableStateOf("") }
        var deleting by remember(path) { mutableStateOf(false) }
        var open by remember(path) { mutableStateOf<String?>(null) }
        fun toggle(k: String) { open = if (open == k) null else k }
        val node = findNode(tree, path)
        val sibs = siblingsOf(path)
        val at = sibs.indexOf(path)
        val typed = amount.toLongOrNull() ?: 0
        val renamed = newName.trim().isNotEmpty() && newName.trim() != oldName
        val target = path.startsWith(INVESTMENT)
        val fixed = path in com.localledger.spending.data.NOT_SPENDING   // built-in roots the app looks up by name
        var switchTo by remember(path) { mutableStateOf<String?>(null) }   // a subcategory tapped with unsaved edits
        switchTo?.let { to -> AlertDialog(onDismissRequest = { switchTo = null }, title = { Text("Discard changes?") },
            text = { Text("You haven't saved. Tap Save changes to keep them.") },
            confirmButton = { TextButton(onClick = { switchTo = null; editing = to }) { Text("Discard", color = LL.Neg) } },
            dismissButton = { TextButton(onClick = { switchTo = null }) { Text("Keep editing") } }) }
        EditSheet(typed != saved || renamed, { editing = null }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CategoryTile(path, state.plan.looks, 52)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Muted(if ('/' in path) path.substringBeforeLast('/').replace("/", " › ") else "Category", 13)
                        Headline(oldName)
                        Muted("${rupiah(movedIn(state.txs, path, month))} in ${monthName(month)}", 13)
                    }
                }
                ListCard {
                    FieldRow(if (target) "Monthly target" else "Monthly budget", amount, { v -> amount = v.filter { it.isDigit() } }, "No limit", first = true, number = true)
                    // rename: subcategories, budgets, transactions and payee rules all follow the new name
                    if (!fixed) FieldRow("Name", newName, { newName = it; taken = false }, oldName)
                    EditRow("Icon & colour", "Change", open == "look", muted = true) { toggle("look") }
                    EditPanel(open == "look") {
                        val look = state.plan.looks[path] ?: Look()
                        // colours belong to top-level categories; subcategories wear their parent's
                        LookPicker(CatIcons.PATHS.keys.toList(), CatIcons.iconOf(path, state.plan.looks), LL.category(path.substringBefore('/')),
                            onIcon = { vm.setLook(path, look.copy(icon = it)) },
                            onColor = if ('/' in path) null else { hex -> vm.setLook(path, look.copy(color = hex)) })
                    }
                    if (sibs.size > 1) {
                        EditRow("Order", "${at + 1} of ${sibs.size}", open == "order") { toggle("order") }
                        EditPanel(open == "order") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SheetAction(LLIcons.ArrowUp, "Move up", at > 0, LL.Text, LL.Sub, Modifier.weight(1f)) { move(path, -1) }
                                SheetAction(LLIcons.ArrowDown, "Move down", at in 0 until sibs.lastIndex, LL.Text, LL.Sub, Modifier.weight(1f)) { move(path, 1) }
                            }
                        }
                    }
                    val kids = node?.children.orEmpty()
                    EditRow("Subcategories", if (kids.isEmpty()) "None" else "${kids.size}", open == "subs", muted = kids.isEmpty()) { toggle("subs") }
                    EditPanel(open == "subs") {
                        // each subcategory opens its own sheet: name, icon, colour, budget
                        kids.forEach { k ->
                            Row(Modifier.fillMaxWidth().clip(LLShape.Small).background(LL.Fill).clickable(onClickLabel = "Edit ${k.name}") { if (typed != saved || renamed) switchTo = k.path else editing = k.path }
                                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CategoryTile(k.path, state.plan.looks, 30)
                                Text(k.name, Modifier.weight(1f), color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Muted(rupiah(movedIn(state.txs, k.path, month)), 14)
                                Glyph(LLIcons.ChevronRight, LL.Muted, 16)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LLField(child, { child = it }, "Add a subcategory", Modifier.weight(1f))
                            SecondaryButton("Add", { if (child.isNotBlank()) { vm.addCategory("$path/${child.trim()}"); expanded = expanded + path; child = "" } })
                        }
                    }
                }
                // how this budget sits in its family: an L2 is part of its parent's; an L1 is shared out to its children
                val parent = if ('/' in path) path.substringBeforeLast('/') else null
                val kidsSplit = splitBudget(state.plan, path)
                when {
                    taken -> Text("That name is already used.", style = LLType.Small, color = LL.Amber)
                    parent != null -> Muted("Part of ${parent.substringAfterLast('/')}" + (state.plan.budgets[parent]?.let { " · ${rupiah(it)}" } ?: ""), 13)
                    kidsSplit > 0 && typed in 1 until kidsSplit -> Text("Subcategories add up to ${rupiah(kidsSplit)}", style = LLType.Small, color = LL.Amber)
                    kidsSplit > 0 -> Muted("${rupiah(kidsSplit)} split into subcategories", 13)
                }
                PrimaryButton("Save changes", {
                    // rename and budget go in one write, so the typed budget can't be overwritten by the moved one
                    if (renamed) { if (!vm.renameCategory(path, newName, typed.takeIf { it != saved })) { taken = true; return@PrimaryButton } }
                    else vm.setBudget(path, typed)
                    haptics.confirm()
                    editing = null
                }, Modifier.fillMaxWidth(), enabled = typed != saved || renamed)
                if (fixed) Unit
                else if (!deleting) DeleteLink("Delete category") { deleting = true }
                else DeleteConfirm(path, node?.children?.isNotEmpty() == true, onKeep = { deleting = false }) { haptics.reject(); vm.removeCategory(path); editing = null }
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("New category") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LLField(name, { name = it }, "e.g. Health", Modifier.fillMaxWidth())
            } },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) vm.addCategory(name.trim()); adding = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

/** Start of the last 7 days that have data, as "yyyy-MM-dd" (so the Week view also works for past data). */
private fun lastWeekStart(state: UiState): String {
    // only well-formed dates count, so one typo in the sheet can't crash the Week view
    val last = state.txs.map { it.day }.filter { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) }.maxOrNull()
    return runCatching { LocalDate.parse(last).minusDays(7).toString() }.getOrDefault(LocalDate.now().minusDays(7).toString())
}

/** Compact "are you sure" for dialogs: the consequence in words, then Keep / Delete. */
/** Each budget as a share of the salary: one stacked bar, then a line per part with its amount and %. */
@Composable
private fun SalarySplit(title: String, salary: Long, parts: List<Pair<String, Long>>, gap: Long, looks: Map<String, Look>) {
    val base = maxOf(salary, parts.sumOf { it.second }).coerceAtLeast(1)
    fun color(name: String) = when (name) {
        "Investing" -> LL.category(INVESTMENT); "Goals" -> LL.Series[6]; "Not budgeted" -> LL.Track
        else -> LL.category(name)
    }
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(title)
        Row(Modifier.fillMaxWidth().height(10.dp).clip(LLShape.Pill), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { (n, v) -> Box(Modifier.weight(v.toFloat().coerceAtLeast(1f)).fillMaxHeight().background(color(n))) }
        }
        parts.forEach { (n, v) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Dot(color(n), 10)
                Text(n, Modifier.weight(1f), style = LLType.Small, color = if (n == "Not budgeted") LL.Muted else LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(rupiahShort(v), style = LLType.Small, color = LL.Text2)
                Text("${Math.round(v * 100.0 / base)}%", Modifier.width(44.dp), style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        if (gap < 0) Text("Your budgets need ${rupiah(-gap)} more than your salary allows after investing", style = LLType.Small, color = LL.Neg)
    }
}

/** Salary split into four jobs: Investing (30%), Goals, Budgets, and Not assigned yet (dashed), with a nudge to give that last part a job. */
@Composable
private fun SalaryPlan(salary: Long, parts: List<Pair<String, Long>>, gap: Long) {
    val invest = parts.filter { it.first == "Investing" }.sumOf { it.second }
    val goals = parts.filter { it.first == "Goals" }.sumOf { it.second }
    val free = parts.filter { it.first == "Not budgeted" }.sumOf { it.second }
    val budgets = parts.sumOf { it.second } - invest - goals - free
    val groups = listOf(Triple("Investing, 30%", invest, LL.category(INVESTMENT)), Triple("Goals", goals, LL.Series[6]), Triple("Budgets", budgets, LL.Spent))
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Muted("Salary this month", 13)
            Text(rupiah(salary), style = LLType.Lead, color = LL.Text)
        }
        Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            groups.filter { it.second > 0 }.forEach { (_, v, c) -> Box(Modifier.weight(v.toFloat()).fillMaxHeight().clip(LLShape.Tiny).background(c)) }
            if (free > 0) Box(Modifier.weight(free.toFloat()).fillMaxHeight().dashed(LL.Text.copy(alpha = .5f), 3))
        }
        val all = groups + Triple("Not assigned yet", free, LL.Track)
        all.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { (n, v, c) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(c); Muted(n, 13, maxLines = 1) }
                        Text(rupiah(v), style = LLType.BodyStrong, color = LL.Text)
                    }
                }
            }
        }
        if (free > 0) Column(Modifier.fillMaxWidth().clip(LLShape.Inner).background(LL.Sub).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Give the last ${rupiahShort(free)} a job", style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text)
            Muted("Money without a job is easy to spend without noticing. Raise a budget or a goal below.", 13)
        }
        if (gap < 0) Text("Your budgets need ${rupiah(-gap)} more than your salary allows after investing", style = LLType.Small, color = LL.Amber)
    }
}

@Composable
fun DeleteRow(text: String, onKeep: () -> Unit, onDelete: () -> Unit) {
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth().clip(LLShape.Card).background(LL.Neg.copy(alpha = .1f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text, style = LLType.Small, color = LL.Text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Keep it", onKeep, Modifier.weight(1f))
            Button({ haptics.reject(); onDelete() }, Modifier.weight(1f).height(52.dp), shape = LLShape.Card,
                colors = ButtonDefaults.buttonColors(containerColor = LL.Neg, contentColor = LL.OnCoral)) { Text("Delete", style = LLType.BodyStrong) }
        }
    }
}

/** Inline "are you sure", saying where the transactions go. */
@Composable
private fun DeleteConfirm(path: String, hasKids: Boolean, onKeep: () -> Unit, onDelete: () -> Unit) {
    val name = path.substringAfterLast('/')
    val subs = if (hasKids) " and its subcategories" else ""
    val text = "Delete “$name”$subs? Its transactions go back to Review."
    Column(Modifier.fillMaxWidth().background(LL.Neg.copy(alpha = .1f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text, color = LL.Text, style = LLType.Body)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Keep it", onKeep, Modifier.weight(1f))
            Button(onDelete, Modifier.weight(1f).height(52.dp), shape = LLShape.Card,
                colors = ButtonDefaults.buttonColors(containerColor = LL.Neg, contentColor = LL.OnCoral)) { Text("Delete", fontWeight = FontWeight.SemiBold, style = LLType.Body) }
        }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, color: Color, bg: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.height(64.dp).clip(LLShape.Card).background(bg).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val c = if (enabled) color else LL.Disabled
        Glyph(icon, c, 20)
        Text(label, style = LLType.Small, fontWeight = FontWeight.SemiBold, color = c, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ArrowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp, 30.dp).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) { Glyph(icon, if (enabled) LL.Text2 else LL.Disabled, 18) }
}

private fun findNode(nodes: List<CatNode>, path: String): CatNode? {
    nodes.forEach { n -> if (n.path == path) return n; findNode(n.children, path)?.let { return it } }
    return null
}

// ---------------- Bills ----------------

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun BillsTab(state: UiState, vm: AppViewModel, focus: String?) {
    val today = LocalDate.now()
    fun due(b: Bill): LocalDate {
        val m = if (b.day >= today.dayOfMonth) today else today.plusMonths(1)
        return m.withDayOfMonth(b.day.coerceAtMost(m.lengthOfMonth()))
    }
    val bills = state.plan.bills.sortedBy { due(it) }
    var adding by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<Bill?>(null) }   // tap a bill: change or delete it, see its payments
    var openTx by remember { mutableStateOf<com.localledger.spending.data.Tx?>(null) }   // a payment from its history
    LaunchedEffect(focus) { focus?.let { name -> state.plan.bills.firstOrNull { it.name == name }?.let { editingBill = it } } }
    Column(Modifier.fillMaxWidth().card().padding(16.dp)) {
        Label("Due in the next 30 days")
        Lead(rupiah(bills.sumOf { it.amount }))
        Muted(if (bills.isEmpty()) "No bills yet" else "${bills.size} bills · next ${due(bills.first()).let { "${it.dayOfMonth} ${it.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }}" }}")
    }
    if (bills.isNotEmpty()) ListCard {
        bills.forEachIndexed { i, b ->
            if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            val d = due(b)
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit ${b.name}") { editingBill = b }.heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.width(44.dp).clip(LLShape.Small).background(LL.Sub).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.month.name.take(3), style = LLType.Micro, color = LL.Muted, fontWeight = FontWeight.SemiBold)
                    Text("${d.dayOfMonth}", style = LLType.CardTitle, color = LL.Text, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f)) {
                    Text(b.name, color = LL.Text, fontWeight = FontWeight.SemiBold)
                    Muted(rupiah(b.amount) + if (b.category.isNotBlank()) " · ${b.category.replace("/", " › ")}" else "", maxLines = 1)
                }
                Glyph(LLIcons.Bell, if (b.remind) LL.Pos else LL.Disabled, 18)
                Switch(b.remind, { vm.saveBill(b.copy(remind = it)) }, modifier = Modifier.semantics { contentDescription = "Reminder for ${b.name}" }, colors = SwitchDefaults.colors(checkedTrackColor = LL.Pos, checkedThumbColor = LL.Text, uncheckedTrackColor = LL.Track, uncheckedBorderColor = Color.Transparent))
            }
        }
    }
    DashedButton("+ Add a bill") { adding = true }
    if (adding || editingBill != null) {
        val old = editingBill
        var name by remember(old) { mutableStateOf(old?.name.orEmpty()) }
        var amount by remember(old) { mutableStateOf(old?.amount?.toString().orEmpty()) }
        var day by remember(old) { mutableStateOf(old?.day?.toString().orEmpty()) }
        var cat by remember(old) { mutableStateOf(old?.category.orEmpty()) }
        var remind by remember(old) { mutableStateOf(old?.remind ?: true) }
        var unlinked by remember(old) { mutableStateOf(emptySet<String>()) }   // payments taken off this bill, applied on Save
        var confirming by remember(old) { mutableStateOf(false) }
        var open by remember(old) { mutableStateOf<String?>(null) }
        fun toggle(k: String) { open = if (open == k) null else k }
        fun close() { adding = false; editingBill = null }
        val a = amount.toLongOrNull() ?: 0; val d = day.toIntOrNull() ?: 0
        val clash = state.plan.bills.any { it.name.equals(name.trim(), true) && it.name != old?.name }
        val ok = name.isNotBlank() && a > 0 && d in 1..31 && !clash
        val changed = name.trim() != old?.name.orEmpty() || a != (old?.amount ?: 0) || d != (old?.day ?: 0) || cat != old?.category.orEmpty() || remind != (old?.remind ?: true) || unlinked.isNotEmpty()
        EditSheet(changed, ::close) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Headline(if (old == null) "New bill" else old.name)
                ListCard {
                    FieldRow("Name", name, { name = it }, "e.g. PLN electricity", first = true)
                    FieldRow("Amount", amount, { v -> amount = v.filter { it.isDigit() } }, "Rp", number = true)
                    FieldRow("Due day", day, { v -> day = v.filter { it.isDigit() }.take(2) }, "1–31", number = true)
                    EditRow("Category", cat.ifBlank { "No category" }.replace("/", " › "), open == "cat", muted = cat.isBlank()) { toggle("cat") }
                    EditPanel(open == "cat") {
                        val cats = state.categories.filter { c -> c.isNotBlank() && c.substringBefore('/') !in com.localledger.spending.data.NOT_SPENDING && !com.localledger.spending.data.isIncomeCategory(c) && state.categories.none { it.startsWith("$c/") } }.sorted()
                        FlowRow(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            cats.forEach { c -> Chip(c.replace("/", " › "), c == cat, { cat = if (cat == c) "" else c }, dot = LL.category(c.substringBefore('/'))) }
                        }
                    }
                    HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    Row(Modifier.fillMaxWidth().toggleable(remind, role = androidx.compose.ui.semantics.Role.Switch) { remind = it }.heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Reminder", Modifier.weight(1f), style = LLType.Body, color = LL.Muted)
                        Switch(remind, null, colors = SwitchDefaults.colors(checkedTrackColor = LL.Pos, checkedThumbColor = LL.Text, uncheckedTrackColor = LL.Track, uncheckedBorderColor = Color.Transparent))
                    }
                    if (old != null) {
                        // every payment that paid this bill; tap one to see or change it
                        val paid = com.localledger.spending.data.billPayments(state.txs, old).filter { it.ref !in unlinked }
                        EditRow("Payments", if (paid.isEmpty()) "None yet" else "${paid.size}", open == "paid", muted = paid.isEmpty()) { toggle("paid") }
                        Reveal(open == "paid") { Column(Modifier.padding(bottom = 8.dp)) {
                            if (paid.isEmpty()) Muted("Link one in Review with “Pays a bill”.", 14, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            paid.forEach { t ->
                                val diff = t.amount - old.amount
                                Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${t.payee}") { openTx = t }.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(t.payee.ifBlank { t.type }, style = LLType.Body, fontWeight = FontWeight.Medium, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Muted(dayLabel(t.date).substringBefore(" ·") + if (t.paysBill == old.name) " · linked by you" else " · matched")
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(rupiah(t.amount), style = LLType.BodyStrong, color = LL.Text)
                                        if (old.amount > 0 && diff != 0L) Text((if (diff > 0) "+" else "−") + rupiahShort(kotlin.math.abs(diff)) + " vs bill", style = LLType.Caption, color = if (diff > 0) LL.Amber else LL.Muted)
                                    }
                                    // wrongly linked or matched: take it off this bill (it stays a normal payment)
                                    Box(Modifier.size(48.dp).clip(LLShape.Small).clickable(onClickLabel = "Remove ${t.payee} from ${old.name}") { unlinked = unlinked + t.ref },
                                        contentAlignment = Alignment.Center) { Glyph(LLIcons.Close, LL.Muted, 18, "Remove from this bill") }
                                }
                            }
                        } }
                    }
                }
                if (clash) Text("You already have a bill with this name.", style = LLType.Small, color = LL.Amber)
                PrimaryButton(if (old == null) "Add bill" else "Save changes", {
                    vm.replaceBill(old, Bill(name.trim(), a, d, remind, cat))
                    state.txs.filter { it.ref in unlinked }.forEach { vm.setPaysBill(it, com.localledger.spending.data.NOT_A_BILL) }
                    close()
                }, Modifier.fillMaxWidth(), enabled = ok && changed)
                if (old != null) {
                    if (!confirming) DeleteLink("Delete bill") { confirming = true }
                    else DeleteRow("Delete “${old.name}”?", onKeep = { confirming = false }) { vm.deleteBill(old); close() }
                }
            }
        }
    }
    openTx?.let { t -> ChangeCategorySheet(state, vm, state.txs.firstOrNull { it.ref == t.ref } ?: t) { openTx = null } }
}

// ---------------- Goals ----------------

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun GoalsTab(state: UiState, vm: AppViewModel, focus: String?) {
    var adding by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<Goal?>(null) }   // "Edit goal" in its detail: change or delete it
    var detail by remember { mutableStateOf<String?>(null) }       // tap a goal: its value, history, add / update / take out
    val plan = state.plan
    val now = java.time.LocalDate.now()
    fun colorOf(i: Int, name: String) = plan.looks[goalKey(name)]?.color?.takeIf { it.uppercase() in CatIcons.PALETTE }?.let { CatIcons.parse(it) } ?: GOAL_COLORS[i % GOAL_COLORS.size]
    if (plan.goals.isNotEmpty()) {
        val streak = goalStreak(plan, state.txs, now)
        val thisMonth = goalDepositsByMonth(plan, state.txs)[com.localledger.spending.data.Periods.key(now.toString())] ?: 0
        val last = plan.goals.flatMap { g -> com.localledger.spending.data.potDeposits(g.name, state.txs) }.maxByOrNull { it.date }
        // streak: the number beside what it means, then two facts side by side
        ListCard {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("$streak", style = LLType.Title, color = LL.Text)
                Text(when (streak) { 0 -> "Nothing saved toward a goal yet this period. Start a streak!"; 1 -> "period in a row you saved toward a goal."; else -> "periods in a row you saved toward a goal." },
                    style = LLType.Small, color = LL.Text2)
            }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                listOf(rupiahShort(thisMonth) to "Saved this period", (last?.let { rupiahShort(it.amount) } ?: "–") to (last?.let { "Last deposit · ${dayLabel(it.date).substringBefore(" ·").substringAfter(' ')}" } ?: "No deposits yet"))
                    .forEachIndexed { j, (v, l) ->
                        if (j > 0) androidx.compose.material3.VerticalDivider(color = LL.Border, thickness = 0.5.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(v, style = LLType.BodyStrong, color = LL.Text, maxLines = 1)
                            Text(l, style = LLType.Caption, color = LL.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
            }
        }
        nextMilestone(plan, state.txs)?.let { m ->
            val c = colorOf(plan.goals.indexOfFirst { it.name == m.goal.name }, m.goal.name)
            Row(Modifier.fillMaxWidth().tappable(onClickLabel = "Open ${m.goal.name}") { detail = m.goal.name }.card().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold)); append(rupiahShort(m.left)); pop()
                        append(" left to ${m.step}% · ${m.goal.name}")
                    }, style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Bar(m.progress, c, height = 6)
                }
                Glyph(LLIcons.ChevronRight, LL.Muted, 16)
            }
        }
    }
    plan.goals.forEachIndexed { i, g ->
        val saved = potBalance(g, state.txs)
        val frac = if (g.target > 0) saved.toFloat() / g.target else 0f
        val c = colorOf(i, g.name)
        val byMonth = com.localledger.spending.data.goalDeadline(g.by)
        val monthsLeft = byMonth?.let { java.time.temporal.ChronoUnit.MONTHS.between(java.time.YearMonth.from(now), it).toInt() + 1 }
        Column(Modifier.fillMaxWidth().spotlight(g.name == focus).tappable(onClickLabel = "Open ${g.name}") { detail = g.name }.card().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(g.name, style = LLType.BodyStrong, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(rupiah(saved), style = LLType.Headline, color = LL.Text)
                    Muted("saved of ${rupiah(g.target)}" + (g.by.takeIf { it.isNotBlank() }?.let { " · by $it" } ?: ""), 13)
                }
                GoalRing(CatIcons.vector(goalIcon(plan.looks, g.name)), c, frac, (frac * 100).toInt())
            }
            Muted(when {
                frac >= 1f -> "Reached. Nice work!"
                monthsLeft == null -> "${rupiah(g.target - saved)} to go"
                monthsLeft <= 0 -> "Past ${g.by}, ${rupiah(g.target - saved)} still to go"
                else -> "Save ${rupiah(((g.target - saved + monthsLeft - 1) / monthsLeft + 999) / 1000 * 1000)} a month to make ${g.by}"
            })
        }
    }
    if (plan.goals.isEmpty()) EmptyState(LLIcons.Plan, "No goals yet")
    DashedButton("+ New goal") { adding = true }
    detail?.let { name -> plan.goals.firstOrNull { it.name == name }?.let { g ->
        GoalDetailSheet(state, vm, g, onEdit = { detail = null; editingGoal = g }) { detail = null }
    } }
    if (adding || editingGoal != null) {
        val old = editingGoal
        var name by remember(old) { mutableStateOf(old?.name.orEmpty()) }
        var target by remember(old) { mutableStateOf(old?.target?.toString().orEmpty()) }
        var by by remember(old) { mutableStateOf(old?.by.orEmpty()) }
        var start by remember(old) { mutableStateOf(old?.base?.takeIf { it > 0 }?.toString().orEmpty()) }
        var confirming by remember(old) { mutableStateOf(false) }
        var icon by remember(old) { mutableStateOf(goalIcon(state.plan.looks, old?.name.orEmpty())) }
        fun close() { adding = false; editingGoal = null }
        val t = target.toLongOrNull() ?: 0
        val clash = state.plan.goals.any { it.name.equals(name.trim(), true) && it.name != old?.name }
        val changed = name.trim() != old?.name.orEmpty() || t != (old?.target ?: 0) || by.trim() != old?.by.orEmpty() || (start.toLongOrNull() ?: 0) != (old?.base ?: 0) || icon != goalIcon(state.plan.looks, old?.name.orEmpty())
        var open by remember(old) { mutableStateOf<String?>(null) }
        fun toggle(k: String) { open = if (open == k) null else k }
        val base = start.toLongOrNull() ?: 0
        EditSheet(changed, ::close) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val c = goalColor(state.plan.looks, old?.name.orEmpty())
                    Box(Modifier.size(52.dp).clip(LLShape.Card).background(c.copy(alpha = .16f)), contentAlignment = Alignment.Center) { Glyph(CatIcons.vector(icon), c, 26) }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Headline(if (old == null) "New goal" else old.name)
                    }
                }
                ListCard {
                    FieldRow("Name", name, { name = it }, "e.g. New laptop", first = true)
                    FieldRow("Target", target, { v -> target = v.filter { it.isDigit() } }, "Rp", number = true)
                    FieldRow("By", by, { by = it }, "Optional, e.g. Jun 2027")
                    FieldRow("Already saved", start, { v -> start = v.filter { it.isDigit() } }, "Rp 0", number = true)
                    EditRow("Icon", "Change", open == "icon", muted = true) { toggle("icon") }
                    EditPanel(open == "icon") { LookPicker(CatIcons.GOAL, icon, goalColor(state.plan.looks, old?.name.orEmpty()), onIcon = { icon = it }) }
                }
                if (clash) Text("You already have a goal with this name.", style = LLType.Small, color = LL.Amber)
                PrimaryButton(if (old == null) "Add goal" else "Save changes", {
                    vm.replaceGoal(old, Goal(name.trim(), t, by.trim(), base, old?.log.orEmpty()))
                    val key = goalKey(name.trim())
                    if ((state.plan.looks[key]?.icon ?: "") != icon) vm.setLook(key, (state.plan.looks[key] ?: Look()).copy(icon = icon))
                    close()
                }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && t > 0 && !clash && changed)
                if (old != null) {
                    if (!confirming) DeleteLink("Delete goal") { confirming = true }
                    else DeleteRow("Delete “${old.name}”? Its history stays in your sheet.", onKeep = { confirming = false }) { vm.deleteGoal(old); close() }
                }
            }
        }
    }
}

@Composable
private fun GoalRing(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, frac: Float, pct: Int) {
    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(76.dp)) {
            val w = 7.dp.toPx(); val inset = w / 2
            val arc = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(LL.Border, 0f, 360f, false, tl, arc, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            if (frac > 0f) drawArc(color, -90f, 360f * frac.coerceAtMost(1f), false, tl, arc,
                style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(icon, color, 22)
            Text("$pct%", color = LL.Text, style = LLType.Caption, fontWeight = FontWeight.SemiBold)
        }
    }
}

private val GOAL_COLORS = LL.Series

private fun goalIcon(looks:Map<String, Look>, name: String) = looks[goalKey(name)]?.icon?.takeIf { it.isNotEmpty() } ?: "target"
private fun goalColor(looks: Map<String, Look>, name: String) = looks[goalKey(name)]?.color?.let { CatIcons.parse(it) } ?: LL.Pos

@Composable
fun SmallButton(text: String, onClick: () -> Unit) {
    Text(text, color = LL.Text, fontWeight = FontWeight.SemiBold, style = LLType.Small,
        modifier = Modifier.clip(LLShape.Small).background(LL.Sub).clickable(onClick = onClick).heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 16.dp))
}

@Composable
fun DashedButton(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(48.dp).clip(LLShape.Card).border(1.dp, LL.Track, LLShape.Card).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Text(text, color = LL.Muted, fontWeight = FontWeight.SemiBold) }
}
