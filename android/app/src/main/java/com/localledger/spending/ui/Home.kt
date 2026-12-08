package com.localledger.spending.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.abs
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.BackHandler
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.ui.graphics.Color
import com.localledger.spending.data.daysIn
import com.localledger.spending.data.changeVsLastMonth
import com.localledger.spending.data.nextMonth
import com.localledger.spending.data.prevMonth
import androidx.compose.runtime.LaunchedEffect
import com.localledger.spending.data.monthName
import com.localledger.spending.data.summarizeRange
import com.localledger.spending.data.envelopes
import com.localledger.spending.data.freeToSpend
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import com.localledger.spending.AppViewModel
import com.localledger.spending.data.Tx
import com.localledger.spending.data.CatNode
import com.localledger.spending.data.categoryTree
import com.localledger.spending.data.movedIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.UiState
import com.localledger.spending.data.latestMonth
import com.localledger.spending.data.monthBudgetTotal
import com.localledger.spending.data.monthLabel
import com.localledger.spending.data.months
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.rupiahShort
import com.localledger.spending.data.summarize

@Composable
fun HomeScreen(state: UiState, vm: AppViewModel, toReview: Int, detail: String?, onDetail: (String?) -> Unit, onReview: () -> Unit, onPlan: (PlanTarget) -> Unit,
               onMonthReview: (String) -> Unit = {}, onTransactions: () -> Unit = {}, onInsights: () -> Unit = {}, onSettings: () -> Unit = {}) {
    val all = months(state.txs)
    var month by rememberSaveable(all.lastOrNull()) { mutableStateOf(latestMonth(state.txs)) }
    var rangeFrom by rememberSaveable { mutableStateOf<String?>(null) }   // custom dates, "yyyy-MM-dd"
    var rangeTo by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var explain by remember { mutableStateOf(false) } // "Free to spend" explainer
    var allBudgets by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()   // kept while a category page is open, so coming back lands where you were
    val m0 = month
    // the category page slides in from the right and leaves to the right (same path both ways)
    val reduce = reduceMotion()
    androidx.compose.animation.AnimatedContent(if (m0 != null) detail else null, label = "detail", transitionSpec = {
        val spec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 1f, stiffness = LLMotion.STIFFNESS)
        val fade = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = LLMotion.STIFFNESS)
        when {
            reduce -> androidx.compose.animation.fadeIn(fade) togetherWith androidx.compose.animation.fadeOut(fade)
            targetState != null -> (androidx.compose.animation.slideInHorizontally(spec) { it } togetherWith androidx.compose.animation.fadeOut(fade, 0.6f)).apply { targetContentZIndex = 1f }
            else -> (androidx.compose.animation.fadeIn(fade, 0.6f) togetherWith androidx.compose.animation.slideOutHorizontally(spec) { it }).apply { targetContentZIndex = -1f }
        }
    }) { open ->
    if (open != null && m0 != null) {
        BackHandler { onDetail(null) }
        Box(Modifier.fillMaxSize().ambient()) { CategoryDetail(state, vm, open, m0, onBack = { onDetail(null) }, onBill = { b -> onPlan(PlanTarget(PlanTab.Bills, bill = b)) }) }
    } else Box(Modifier.fillMaxSize().ambient()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val m = month
        if (NotLoaded(state)) return@Column
        if (m == null) {
            ScreenHeader(if (state.loaded) "No transactions yet" else "Loading…")
            if (state.loaded) EmptyState(LLIcons.List, "Your BCA payments will appear here")
            return@Column
        }
        val from = rangeFrom; val to = rangeTo
        val range = from != null && to != null
        ScreenHeader("Home", trailing = {
            Row {
                androidx.compose.material3.IconButton(onClick = { com.localledger.spending.data.Privacy.hidden = !com.localledger.spending.data.Privacy.hidden; vm.prefs.hideAmounts = com.localledger.spending.data.Privacy.hidden }) {
                    Glyph(if (com.localledger.spending.data.Privacy.hidden) LLIcons.EyeOff else LLIcons.Eye, LL.Muted, 22, if (com.localledger.spending.data.Privacy.hidden) "Show amounts" else "Hide amounts")
                }
                androidx.compose.material3.IconButton(onClick = onSettings) { Glyph(LLIcons.Settings, LL.Muted, 22, "Settings") }
            }
        })
        // the period control lives in the hero card: the label opens the picker (a month or custom dates), swipe the row to step
        val period: @Composable () -> Unit = {
            Box(if (range) Modifier else Modifier.swipeSteps(monthStep(m, all, dir = -1)?.let { p -> { month = p } }, monthStep(m, all, dir = 1)?.let { n -> { month = n } })) {
                if (range) Text("${shortDate(from!!)} – ${shortDate(to!!)}", color = LL.Text, fontWeight = FontWeight.SemiBold, style = LLType.Body,
                    modifier = Modifier.clickable(onClickLabel = "Choose period") { picking = true }.heightIn(min = 44.dp).padding(vertical = 12.dp))
                else MonthStepper(m, all, framed = false, onChange = { month = it }, onLabel = { picking = true })
            }
        }
        // Home is the budget view: what a savings pot paid for isn't part of it
        val budgetTxs = state.txs.filter { it.fromPot.isEmpty() }
        val s = if (range) summarizeRange(budgetTxs, from!!, to!!) else summarize(budgetTxs, m)
        if (!range && s.count == 0) {
            Column(Modifier.fillMaxWidth().card().padding(horizontal = 8.dp)) { period(); EmptyState(LLIcons.Calendar, "Nothing in ${monthName(m)}") }
            return@Column
        }
        val today = java.time.LocalDate.now()
        val pr = com.localledger.spending.data.Periods.range(m)
        val isNow = !range && com.localledger.spending.data.Periods.key(today.toString()) == m
        // envelopes: each budget refills on payday and keeps its leftover; free to spend is what's left across them
        val envs = remember(state.txs, state.plan, m, range) { if (range) emptyList() else envelopes(state.txs, state.plan, m, today) }
        val budget = envs.sumOf { it.budget + it.carriedIn + it.movesIn - it.movesOut }
        val envSpent = envs.sumOf { it.spent }
        // pace: a period in progress counts days so far; a finished period or a range counts all its days
        val days = if (range) (java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(from), java.time.LocalDate.parse(to)) + 1).toInt()
            else (java.time.temporal.ChronoUnit.DAYS.between(pr.start, pr.endInclusive) + 1).toInt()
        val dayNow = if (isNow) (java.time.temporal.ChronoUnit.DAYS.between(pr.start, today) + 1).toInt() else days
        // bills from Plan not paid yet this period: free to spend already sets them aside
        val waiting = if (isNow) com.localledger.spending.data.waitingBills(state.txs, state.plan.bills, today, pr) else emptyList()
        val waitingSum = envs.sumOf { it.billsAside }
        val waitingAll = waiting.sumOf { it.bill.amount }
        val left = if (envs.isNotEmpty()) freeToSpend(envs) else -s.spent
        if (explain) androidx.compose.material3.AlertDialog(onDismissRequest = { explain = false },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { explain = false }) { Text("Got it", color = LL.Text) } },
            title = { Text("Free to spend", color = LL.Text) },
            text = { Text("What's left across your monthly budgets.\n\nEach budget refills on payday, and money you don't spend carries over.\n\n" +
                "Bills you haven't paid yet are held back, so the same money can't be spent twice.\n\n" +
                "If a budget runs short, use Move money in to take some from one that has money left.", color = LL.Text2) },
            containerColor = LL.Card)
        if (!range && budget > 0) FreeToSpendCard(budget, envSpent, waitingSum, left,
            daysLeft = if (isNow) days - dayNow + 1 else null,
            ideal = if (isNow && dayNow < days) dayNow.toFloat() / days else null,
            onExplain = { explain = true }, onBudgets = { onPlan(PlanTarget(PlanTab.Budget)) }, period = period)
        else Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            period()
            Muted(if (range) "Spent in these $days days" else "Spending", 13)
            Text(rupiah(s.spent) + " spent", style = LLType.Headline, fontWeight = FontWeight.SemiBold, color = LL.Text, letterSpacing = (-0.5).sp)
            Muted(if (range) "$days days · ${rupiah(s.spent / days.coerceAtLeast(1))} a day" else "No budget set · ${rupiah(s.spent / dayNow.coerceAtLeast(1))} a day")
        }
        // things that need you, in one card: payments to sort, then bills still to pay
        if (toReview > 0 || waitingAll > 0) ListCard {
            val newest = com.localledger.spending.data.reviewQueue(state.txs).maxByOrNull { it.date }
            if (toReview > 0) NeedsRow("$toReview", LL.Amber, if (toReview == 1) "1 payment to sort" else "$toReview payments to sort",
                newest?.let { "Newest: ${prettyPayee(it.payee)}, ${rupiah(it.amount)}" } ?: "", onReview)
            if (toReview > 0 && waitingAll > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            if (waitingAll > 0) NeedsRow(null, LL.Text2, if (waiting.size == 1) "1 bill still to pay" else "${waiting.size} bills still to pay",
                rupiah(waitingAll) + if (waitingSum > 0) ", of which ${rupiah(waitingSum)} is already held" else "") { onPlan(PlanTarget(PlanTab.Bills)) }
        }
        // who you're becoming: each day within its share of the monthly budgets is a vote (Atomic Habits)
        if (isNow && envs.isNotEmpty()) DailyClose(state.txs, today, envs.sumOf { it.budget } / days.coerceAtLeast(1), toReview, vm.prefs, onReview)
        // worth knowing: the last 7 days and up to two findings (the rest live in Insights)
        if (isNow) {
            val week = remember(state.txs) { lastWeek(state.txs, today) }
            val found = remember(state.txs, state.plan, m) { worthKnowing(state.txs, m, today, state.plan.budgets, null).take(2) }
            SectionHeader("Worth knowing", "All insights", plus = false, onAction = onInsights)
            WorthKnowingCard(week.takeIf { it.total > 0 || it.usualDay > 0 }, today, found)
        }
        val more = envs.size > 4 && !allBudgets
        if (range) SectionHeader("By category", null) {}
        else SectionHeader("Budgets", if (envs.size > 4) (if (allBudgets) "Show fewer" else "See all ${envs.size}") else "Add budget", plus = envs.size <= 4) {
            if (envs.size > 4) allBudgets = !allBudgets else onPlan(PlanTarget(PlanTab.Budget)) }
        ListCard {
            // bills not paid yet count against their category's budget, so a category with only a bill due still shows
            val rows = s.byCategory + waiting.map { it.bill.category.substringBefore('/') }.filter { r -> r.isNotBlank() && s.byCategory.none { it.name == r } }.distinct()
                .map { com.localledger.spending.data.CategoryTotal(it, 0) }
            if (!range) EnvelopeRows(state, vm, m, envs, s, waiting, onDetail = onDetail, limit = if (more) 4 else null) else
            rows.forEachIndexed { i, c ->
                val b = 0L
                val aside = com.localledger.spending.data.billsAsideIn(waiting, c.name)
                val used = c.amount + aside
                if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().clickable(enabled = !range, onClickLabel = "Open ${c.name}") { onDetail(c.name) }.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BudgetRing(c.name, state.plan.looks, if (b > 0) used.toFloat() / b else null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(c.name, color = LL.Text, style = LLType.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val over = b > 0 && used > b
                        Text(when {
                            b <= 0 -> "${c.amount * 100 / s.spent.coerceAtLeast(1)}% of spending · no budget"
                            over -> "Over by ${rupiah(used - b)}"
                            else -> "${rupiah(b - used)} left to spend"
                        } + if (aside > 0) " · ${rupiahShort(aside)} held for bills" else "", style = LLType.Small, color = if (over) LL.Neg else LL.Muted, fontWeight = if (over) FontWeight.SemiBold else FontWeight.Normal)
                    }
                    Text(rupiahShort(c.amount), style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text)
                }
            }
        }
        // goals: every one, closest to its next milestone first; tap one to open it in Plan
        if (!range) SectionHeader("Goals", "Add goal") { onPlan(PlanTarget(PlanTab.Goals)) }
        val celebrating = rememberMilestones(state, vm)
        if (!range && state.plan.goals.isNotEmpty()) ListCard {
            state.plan.goals.map { g -> g to com.localledger.spending.data.milestone(listOf(g), state.txs) }
                .sortedBy { (_, ms) -> ms?.left ?: Long.MAX_VALUE }.forEachIndexed { i, (g, ms) ->
                val gl = state.plan.looks[com.localledger.spending.data.goalKey(g.name)]
                val gc = gl?.color?.let { CatIcons.parse(it) } ?: LL.Pos
                val saved = com.localledger.spending.data.potBalance(g, state.txs)
                if (i > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().tappable(onClickLabel = "Open ${g.name}") { onPlan(PlanTarget(PlanTab.Goals, goal = g.name)) }.heightIn(min = 72.dp).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // a milestone just reached: the tile turns green with a check for a moment
                    androidx.compose.animation.Crossfade(g.name in celebrating, animationSpec = llTween(250), label = "milestone") { lit ->
                        if (lit) IconTile(LLIcons.Check, LL.Pos, 34) else IconTile(CatIcons.vector(gl?.icon?.takeIf { it.isNotEmpty() } ?: "target"), gc, 34)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.name, Modifier.weight(1f), style = LLType.Body, fontWeight = FontWeight.Medium, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (g.target > 0) "${rupiahShort(saved)} of ${rupiahShort(g.target)}" else rupiahShort(saved), style = LLType.Small, color = LL.Text2)
                        }
                        if (g.target > 0) Bar(saved.toFloat() / g.target, gc, height = 6)
                        Muted(when {
                            ms != null -> "${rupiah(ms.left)} left to the ${ms.step}% milestone"
                            g.target > 0 -> "Goal reached"
                            else -> "Saved so far · no target"
                        }, maxLines = 1)
                    }
                }
            }
        }
        // Investment has its own card: not spending, so it gets a target and actual instead of a budget
        SectionHeader("Investing", if (range) null else "Add investment") { onPlan(PlanTarget(PlanTab.Budget, category = INVESTMENT)) }
        if (!range) InvestSummary(state, m) { onPlan(PlanTarget(PlanTab.Budget, category = INVESTMENT)) } else
        SavingsCard(state, title = "Total invested", amountOf = { p -> if (range) state.txs.filter { it.day in from!!..to!! && !it.isIncome && !it.isOwnTransfer && (it.category == p || it.category.startsWith("$p/")) }.sumOf { it.amount } else movedIn(state.txs, p, m) },
            showTargets = !range, onRow = { p -> onPlan(PlanTarget(PlanTab.Budget, category = p)) })
    }
    if (picking) PeriodPicker(month, all,
        onMonth = { month = it; rangeFrom = null; rangeTo = null; picking = false },
        onRange = { a, b -> rangeFrom = a; rangeTo = b; picking = false },
        onDismiss = { picking = false })
    }
    }
}

const val INVESTMENT = "Investment"

/**
 * Investing: target vs what you actually put in, for Investment and each of its subcategories,
 * laid out like "By category". [amountOf] gives the money moved to a path; [showTargets] = false for a custom date range.
 */
@Composable
fun SavingsCard(state: UiState, amountOf: (String) -> Long, showTargets: Boolean, onRow: ((String) -> Unit)?, footer: String? = null, title: String = "Investing") {
    val paths = state.categories.filter { it == INVESTMENT || it.startsWith("$INVESTMENT/") } +
        state.plan.budgets.keys.filter { it == INVESTMENT || it.startsWith("$INVESTMENT/") }
    fun flat(n: List<CatNode>): List<CatNode> = n.flatMap { listOf(it) + flat(it.children) }
    val rows = flat(categoryTree(paths.ifEmpty { listOf(INVESTMENT) }, state.plan.order))
    val total = amountOf(INVESTMENT)
    val target = if (showTargets) state.plan.budgets[INVESTMENT] ?: 0 else 0
    ListCard {
        Column(Modifier.fillMaxWidth().then(if (onRow != null) Modifier.clickable(onClickLabel = "Set the Investment target") { onRow(INVESTMENT) } else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle(title)
                Spacer1()
                Text(rupiah(total), fontWeight = FontWeight.SemiBold, color = LL.Text)
                if (onRow != null) Glyph(LLIcons.ChevronRight, modifier = Modifier.padding(start = 4.dp))
            }
            Muted(when {
                target > 0 && total >= target -> "Target reached"
                target > 0 -> "${total * 100 / target}% of ${rupiahShort(target)} · ${rupiahShort(target - total)} to go"
                showTargets -> "No target set"
                else -> "In these dates"
            })
            if (target > 0) Bar(total.toFloat() / target, if (total >= target) LL.Pos else LL.category(INVESTMENT), height = 6)
        }
        // one row per subcategory (the header above is the Investment total itself)
        val subs = rows.filter { it.depth > 0 }
        subs.forEach { n ->
            val a = amountOf(n.path)
            val t = if (showTargets) state.plan.budgets[n.path] ?: 0 else 0
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            // laid out like a goal row: icon tile, name and amount, bar, one line under it
            Row(Modifier.fillMaxWidth().then(if (onRow != null) Modifier.tappable(onClickLabel = "Set the target for ${n.name}") { onRow(n.path) } else Modifier)
                .heightIn(min = 72.dp).padding(start = 16.dp + ((n.depth - 1) * 14).dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(CatIcons.vector(CatIcons.iconOf(n.path, state.plan.looks)), LL.category(INVESTMENT), 34)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n.name, Modifier.weight(1f), style = LLType.Body, color = LL.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rupiah(a), style = LLType.Small, color = LL.Text2)
                    }
                    if (t > 0) {
                        Bar(a.toFloat() / t, if (a >= t) LL.Pos else LL.category(INVESTMENT), height = 6)
                        Muted(if (a >= t) "${a * 100 / t}% of ${rupiah(t)} target · reached" else "${a * 100 / t}% of ${rupiah(t)} target · ${rupiah(t - a)} to go", maxLines = 1)
                    } else {
                        Bar(if (total > 0) a.toFloat() / total else 0f, LL.category(INVESTMENT), height = 6)
                        Muted(if (total > 0) "${a * 100 / total}% of what you put aside" + (if (showTargets) " · no target" else "") else if (showTargets) "Nothing yet · no target" else "Nothing yet", maxLines = 1)
                    }
                }
            }
        }
        footer?.let {
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            Muted(it, modifier = Modifier.padding(16.dp))
        }
    }
}

/** "2026-11-05" -> "5 Nov" */
private fun shortDate(d: String): String = runCatching {
    java.time.LocalDate.parse(d).let { "${it.dayOfMonth} ${it.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }}" }
}.getOrDefault(d)

/** Month grid (future months greyed) or custom dates with the system date-range picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(month: String?, withData: List<String>, onMonth: (String) -> Unit, onRange: (String, String) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val now = java.time.YearMonth.parse(com.localledger.spending.data.Periods.key(java.time.LocalDate.now().toString()))   // this pay period, which can be next month near payday
    var year by remember { mutableStateOf(month?.take(4)?.toIntOrNull() ?: now.year) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LL.Card) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Segmented(listOf(false, true), custom, { if (it) "Custom dates" else "Month" }, { custom = it })
            if (!custom) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(LLShape.Card).clickable(onClickLabel = "Previous year") { year-- }, contentAlignment = Alignment.Center) { Glyph(LLIcons.ChevronLeft, LL.Text, 22, description = "Previous year") }
                    Text("$year", Modifier.weight(1f), style = LLType.CardTitle, color = LL.Text, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    val canNext = year < now.year
                    Box(Modifier.size(48.dp).clip(LLShape.Card).clickable(enabled = canNext, onClickLabel = "Next year") { year++ }, contentAlignment = Alignment.Center) {
                        Glyph(LLIcons.ChevronRight, if (canNext) LL.Text else LL.Disabled, 22, description = "Next year")
                    }
                }
                (1..12).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { mo ->
                            val key = "%04d-%02d".format(year, mo)
                            val future = java.time.YearMonth.of(year, mo).isAfter(now)
                            val on = key == month
                            Column(Modifier.weight(1f).height(56.dp).clip(LLShape.Card)
                                .background(if (on) LL.Border else LL.Fill)
                                .then(if (on) Modifier.border(1.dp, LL.Muted, LLShape.Card) else Modifier)
                                .clickable(enabled = !future) { onMonth(key) },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(monthLabel(key).take(3), color = if (future) LL.Disabled else LL.Text, fontWeight = FontWeight.SemiBold)
                                if (key in withData) Dot(LL.Muted, 5)
                            }
                        }
                    }
                }
                Muted("A dot marks months with transactions in your sheet.")
            } else {
                val picker = rememberDateRangePickerState(
                    initialSelectedStartDateMillis = null,
                    selectableDates = object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long) = !java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(java.time.ZoneOffset.UTC).toLocalDate().isAfter(java.time.LocalDate.now())
                    },
                )
                DateRangePicker(picker, Modifier.height(440.dp), title = null, headline = null, showModeToggle = false,
                    colors = DatePickerDefaults.colors(containerColor = LL.Card, selectedDayContainerColor = LL.Text, selectedDayContentColor = LL.Bg,
                        dayInSelectionRangeContainerColor = LL.Border, todayDateBorderColor = LL.Muted, todayContentColor = LL.Text))
                val a = picker.selectedStartDateMillis; val b = picker.selectedEndDateMillis
                fun iso(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                PrimaryButton(if (a != null && b != null) "Show ${shortDate(iso(a))} – ${shortDate(iso(b))}" else "Pick a start and an end date",
                    { if (a != null && b != null) onRange(iso(a), iso(b)) }, Modifier.fillMaxWidth(), enabled = a != null && b != null)
            }
        }
    }
}


/** One category's month, compact: total vs budget, every subcategory (with or without spending), bills still due, sortable payments. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDetail(state: UiState, vm: AppViewModel, category: String, month: String, onBack: () -> Unit, onBill: (String) -> Unit) {
    val rows = state.txs.filter { it.period == month && it.countsInBudget && it.root.ifBlank { "Uncategorized" } == category }
    // this period's bills paid from this category that aren't paid yet: the "bills set aside" on Home
    val today = java.time.LocalDate.now()
    val bills = if (com.localledger.spending.data.Periods.key(today.toString()) != month) emptyList()
        else com.localledger.spending.data.waitingBills(state.txs, state.plan.bills, today, com.localledger.spending.data.Periods.range(month))
            .filter { it.bill.category.substringBefore('/').ifBlank { "Uncategorized" } == category }.sortedBy { it.due }
    var sub by rememberSaveable(category) { mutableStateOf<String?>(null) }
    var sortBy by rememberSaveable { mutableStateOf(SortBy.Date) }
    var desc by rememberSaveable { mutableStateOf(true) }
    var changing by remember { mutableStateOf<Tx?>(null) }
    val none = "No subcategory"
    fun subOf(t: Tx) = t.category.split('/').getOrNull(1) ?: none
    // every subcategory you made under this one (Plan), plus any that only payments use; "Not split" = paid to the parent itself
    val made = state.categories.filter { it.startsWith("$category/") }.map { it.split('/')[1] }.distinct()
    val spentBy = rows.groupBy { subOf(it) }.mapValues { (_, v) -> v.sumOf { it.amount } }
    fun billSub(w: com.localledger.spending.data.WaitingBill) = w.bill.category.split('/').getOrNull(1) ?: none
    val dueBy = bills.groupBy { billSub(it) }.mapValues { (_, v) -> v.sumOf { it.bill.amount } }
    val subs = (made + spentBy.keys.filter { it != none } + dueBy.keys.filter { it != none }).distinct().sortedByDescending { spentBy[it] ?: 0 } + listOfNotNull(none.takeIf { spentBy.containsKey(none) && made.isNotEmpty() })
    LaunchedEffect(subs) { if (sub != null && sub !in subs) sub = null }
    val shown = rows.filter { sub == null || subOf(it) == sub }.let { list ->
        val sorted = when (sortBy) {
            SortBy.Date -> list.sortedBy { it.date }
            SortBy.Amount -> list.sortedBy { it.amount }
            SortBy.Payee -> list.sortedBy { it.payee.lowercase() }
        }
        if (desc) sorted.reversed() else sorted
    }
    val total = shown.sumOf { it.amount }
    val shownBills = bills.filter { sub == null || billSub(it) == sub }
    val aside = shownBills.sumOf { it.bill.amount }
    val budget = if (sub == null) state.plan.budgets[category] ?: 0 else state.plan.budgets["$category/$sub"] ?: 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // one line: back, icon, name
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(LLShape.Small).clickable(onClickLabel = "Back to Home", onClick = onBack), contentAlignment = Alignment.Center) { Glyph(LLIcons.ChevronLeft, LL.Text, 22) }
            CategoryTile(category, state.plan.looks, 30)
            Text(category, Modifier.weight(1f).padding(start = 10.dp), style = LLType.Headline, color = LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val color = LL.category(category)
        val range = com.localledger.spending.data.Periods.range(month)
        val periodDays = (java.time.temporal.ChronoUnit.DAYS.between(range.start, range.endInclusive) + 1).toInt()
        val isNow = today in range
        val daysLeft = if (isNow) (java.time.temporal.ChronoUnit.DAYS.between(today, range.endInclusive) + 1).toInt() else 0
        val left = budget - total - aside
        // hero: a ring of the budget (spent / held for bills / left) beside the three numbers it is made of
        Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Muted((sub ?: category) + " · " + monthLabel(month).substringBefore(' '), 13)
            if (budget > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                BudgetSplitRing(total, aside, budget, color, 132) {
                    Text(rupiahShort(abs(left)), style = LLType.Lead, color = if (left < 0) LL.Neg else LL.Text)
                    Muted(if (left < 0) "over" else "left", 12)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendLine(color, "Spent", total)
                    if (aside > 0) LegendLine(LL.Held, "Held for bills", aside)
                    LegendLine(if (left < 0) LL.Neg else LL.Track, if (left < 0) "Over" else "Left", abs(left))
                    Muted("of ${rupiahShort(budget)} budget", 12)
                }
            } else Column {
                Text(rupiah(total), style = LLType.Title, color = LL.Text)
                Muted("Spent · no budget set", 13)
            }
            // what that means for the rest of the period
            if (budget > 0 && isNow) Box(Modifier.fillMaxWidth().clip(LLShape.Inner).background(LL.Sub).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(if (left > 0) "You can spend ${rupiahShort(left / daysLeft)} a day for the next $daysLeft days"
                    else "No room left: ${rupiahShort(-left)} over, $daysLeft days to payday",
                    style = LLType.Small, color = if (left > 0) LL.Text2 else LL.Neg, fontWeight = FontWeight.Medium)
            }
            Muted(listOfNotNull("${shown.size} payments", shown.maxOfOrNull { it.amount }?.let { "biggest ${rupiahShort(it)}" }).joinToString(" · "), 12)
        }
        // pace: spending added up day by day against an even path to the budget
        if (budget > 0 && shown.isNotEmpty()) {
            val dayN = if (isNow) (java.time.temporal.ChronoUnit.DAYS.between(range.start, today) + 1).toInt() else periodDays
            val byDay = shown.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.amount } }
            var run = 0L
            val running = (0 until dayN).map { run += byDay[range.start.plusDays(it.toLong()).toString()] ?: 0L; run }
            val pace = budget.toFloat() * dayN / periodDays
            val gap = running.last() - pace.toLong()
            Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CardTitle("Spending pace"); Spacer1()
                    Text(if (gap > 0) "${rupiahShort(gap)} ahead of pace" else "${rupiahShort(-gap)} under pace", style = LLType.Small,
                        fontWeight = FontWeight.SemiBold, color = if (gap > 0) LL.Amber else LL.Pos)
                }
                val max = maxOf(budget, running.last()).toFloat()
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp)
                    .semantics { contentDescription = "Spent ${rupiahShort(running.last())} so far; an even pace would be ${rupiahShort(pace.toLong())}" }) {
                    fun pt(i: Int, v: Float) = androidx.compose.ui.geometry.Offset(size.width * i / (periodDays - 1).coerceAtLeast(1), size.height * (1 - v / max))
                    // budget ceiling and the even path to it
                    drawLine(LL.Line, pt(0, budget.toFloat()), pt(periodDays - 1, budget.toFloat()), 1.dp.toPx())
                    drawLine(LL.Muted, pt(0, 0f), pt(periodDays - 1, budget.toFloat()), 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                    val line = androidx.compose.ui.graphics.Path().apply { running.forEachIndexed { i, v -> pt(i, v.toFloat()).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
                    val fill = androidx.compose.ui.graphics.Path().apply { addPath(line); lineTo(pt(running.lastIndex, 0f).x, size.height); lineTo(0f, size.height); close() }
                    drawPath(fill, color.copy(alpha = .18f))
                    drawPath(line, color, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                    drawCircle(color, 5.dp.toPx(), pt(running.lastIndex, running.last().toFloat()))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(color); Muted("Spent so far", 12) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.width(14.dp).height(2.dp).background(LL.Muted)); Muted("Even pace to ${rupiahShort(budget)}", 12)
                    }
                }
            }
        }
        // subcategories: each with what it spent and its budget; tap to see only its payments
        if (subs.isNotEmpty()) ListCard {
            (listOf<String?>(null) + subs).forEachIndexed { k, name ->
                if (k > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                val on = sub == name
                val spent = if (name == null) rows.sumOf { it.amount } else spentBy[name] ?: 0
                val b = if (name == null) state.plan.budgets[category] ?: 0 else state.plan.budgets["$category/$name"] ?: 0
                val due = if (name == null) bills.sumOf { it.bill.amount } else dueBy[name] ?: 0
                val left = b - spent - due
                Row(Modifier.fillMaxWidth().background(if (on) LL.Sub else Color.Transparent).clickable(onClickLabel = if (name == null) "Show all" else "Show only $name") { sub = if (on || name == null) null else name }
                    .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BudgetRing(if (name == null) category else "$category/$name", state.plan.looks, if (b > 0) (spent + due).toFloat() / b else null, 38)
                    Column(Modifier.weight(1f)) {
                        Text(name ?: "All", style = LLType.Body, color = if (spent == 0L && name != null) LL.Muted else LL.Text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Muted(if (b > 0) "${rupiahShort(spent)} of ${rupiahShort(b)}" + (if (due > 0) " · ${rupiahShort(due)} due" else "") else "No budget" + if (due > 0) " · ${rupiahShort(due)} due" else "", 12)
                    }
                    // budget: what's left (bills still due count as used); no budget: what it spent
                    Column(horizontalAlignment = Alignment.End) {
                        Text(rupiahShort(if (b > 0) abs(left) else spent), style = LLType.Body, fontWeight = FontWeight.SemiBold,
                            color = if (b > 0 && left < 0) LL.Neg else LL.Text)
                        Muted(if (b > 0) (if (left < 0) "over" else "left") else "spent", 12)
                    }
                }
            }
        }
        // payments, with a small sort control on the same line as the label
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Label("Payments") }
            Segmented(SortBy.entries, sortBy, { it.label }, { sortBy = it; desc = it != SortBy.Payee }, Modifier.widthIn(max = 200.dp))
            Box(Modifier.size(48.dp).clip(LLShape.Small).clickable(onClickLabel = "Reverse the order") { desc = !desc }, contentAlignment = Alignment.Center) {
                Glyph(if (desc) LLIcons.ArrowDown else LLIcons.ArrowUp, LL.Text2, 18, description = if (desc) "Descending, tap to reverse" else "Ascending, tap to reverse")
            }
        }
        ListCard {
            // bills still to pay, in the same list as the payments, greyed and marked with their due date
            shownBills.forEachIndexed { k, w ->
                if (k > 0) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${w.bill.name}") { onBill(w.bill.name) }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(w.bill.name, color = LL.Text2, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (w.overdue) "Overdue · was due " else "Due ") + dayLabel(w.due.toString()).substringBefore(" ·") + (if (sub == null && made.isNotEmpty()) " · ${billSub(w)}" else "") + " · bill",
                            style = LLType.Caption, color = if (w.overdue) LL.Amber else LL.Muted, maxLines = 1)
                    }
                    Text(rupiah(w.bill.amount), color = LL.Muted, fontWeight = FontWeight.SemiBold)
                }
            }
            if (shown.isEmpty() && shownBills.isEmpty()) Muted("No payments.", 14, Modifier.padding(16.dp))
            shown.forEachIndexed { k, t ->
                if (k > 0 || shownBills.isNotEmpty()) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().clickable { changing = t }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryTile(t.category.ifBlank { category }, state.plan.looks, 30)
                    Column(Modifier.weight(1f)) {
                        Text(t.payee, color = LL.Text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Muted(dayLabel(t.date).substringBefore(" ·") + if (sub == null && made.isNotEmpty()) " · ${subOf(t)}" else "")
                        if (t.note.isNotEmpty()) Text(t.note, style = LLType.Caption, color = LL.Text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(rupiah(t.amount), color = LL.Text, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    changing?.let { t -> ChangeCategorySheet(state, vm, t) { changing = null } }
}

/**
 * Edit one transaction: a short list of what it is (category, paid from, bill, note, details), each row opening on its own,
 * one at a time. Nothing is written until Save; Delete asks first.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChangeCategorySheet(state: UiState, vm: AppViewModel, t: Tx, onDismiss: () -> Unit) {
    var picked by remember(t.ref) { mutableStateOf(t.category) }
    var query by remember(t.ref) { mutableStateOf("") }
    var always by remember(t.ref) { mutableStateOf(false) }
    var payee by remember(t.ref) { mutableStateOf(t.payee) }
    var amount by remember(t.ref) { mutableStateOf(t.amount.toString()) }
    var day by remember(t.ref) { mutableStateOf(t.day) }                 // yyyy-MM-dd; the time is kept
    var pickDate by remember(t.ref) { mutableStateOf(false) }
    var confirmDelete by remember(t.ref) { mutableStateOf(false) }
    var from by remember(t.ref) { mutableStateOf(t.fromPot) }           // "" = monthly budget, else the savings pot that paid
    var note by remember(t.ref) { mutableStateOf(t.note) }
    val savedBill = billOf(state, t)
    var bill by remember(t.ref) { mutableStateOf(savedBill) }          // "" = not a bill
    var open by remember(t.ref) { mutableStateOf<String?>(null) }       // the one row opened
    val haptics = rememberHaptics()
    val all = if (t.isIncome) com.localledger.spending.data.INCOME_CATEGORIES + state.plan.goals.map { com.localledger.spending.data.potPath(it.name) } else state.categories.filterNot { com.localledger.spending.data.isIncomeCategory(it) }
    val amt = amount.toLongOrNull() ?: 0
    val newDate = day + t.date.drop(10)
    val detailsChanged = picked != t.category || payee.trim() != t.payee || amt != t.amount || newDate != t.date || always
    val changed = detailsChanged || from != t.fromPot || note.trim() != t.note || bill != savedBill
    val spending = !t.isIncome && !t.isOwnTransfer
    fun toggle(k: String) { open = if (open == k) null else k }
    EditSheet(changed, onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Headline(payee.trim().ifBlank { t.type })
                Muted(if (t.ref.startsWith("M")) "Added by you" else "From BCA", 13)
            }
            ListCard {
                FieldRow("Payee", payee, { payee = it }, "Shop or person", first = true)
                FieldRow("Amount", amount, { v -> amount = v.filter { it.isDigit() } }, "Rp", number = true)
                TapRow("Date", dayLabel(day).substringBefore(" ·")) { pickDate = true }
                // moves between your own wallets have no category, only details
                if (!t.isOwnTransfer) {
                    EditRow("Category", picked.ifBlank { "Uncategorized" }.replace("/", " › "), open == "cat") { toggle("cat") }
                    Reveal(open == "cat") { Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LLField(query, { query = it }, "Search or type a new category", Modifier.fillMaxWidth())
                        val q = query.trim()
                        val root = t.category.substringBefore('/')
                        val cats = all.filter { if (q.isEmpty()) '/' !in it || (root.isNotEmpty() && it.startsWith("$root/")) || it == picked else it.contains(q, true) }
                        if (q.isNotEmpty() && cats.isEmpty()) Muted("No category matches “$q”.", 14)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            cats.forEach { c -> Chip(c.replace("/", " › "), c == picked, onClick = { picked = c }, dot = if (t.isIncome) LL.Pos else LL.category(c.substringBefore('/'))) }
                        }
                        if (!t.isIncome && q.isNotEmpty() && all.none { it.equals(q, ignoreCase = true) }) {
                            SecondaryButton("Create “$q”", { picked = vm.addCategory(q); query = "" }, Modifier.fillMaxWidth())
                        }
                        if (!t.isIncome && t.payee.isNotBlank()) SwitchRow("Always for ${t.payee}", "", always, LLIcons.Repeat) { always = it }
                    } }
                }
                // spending can come out of a savings pot instead of the monthly budget
                if (spending && state.plan.goals.isNotEmpty()) {
                    EditRow("Paid from", from.ifEmpty { "Monthly budget" }, open == "from") { toggle("from") }
                    Reveal(open == "from") { Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { PayFrom(state, t, from, framed = false) { from = it } } }
                }
                // reconcile: the Plan bill this payment settles
                if (spending && state.plan.bills.isNotEmpty()) {
                    EditRow("Bill", bill.ifEmpty { "Not a bill" }, open == "bill", hint = if (bill.isNotEmpty() && bill == autoBill(state, t) && t.paysBill.isEmpty()) "matched" else null) { toggle("bill") }
                    Reveal(open == "bill") { Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        PaysBill(state, t, choice = bill.ifEmpty { com.localledger.spending.data.NOT_A_BILL }, framed = false) { name ->
                            bill = if (name == com.localledger.spending.data.NOT_A_BILL) "" else name
                            // a bill picked with the category untouched: take the bill's category
                            state.plan.bills.firstOrNull { it.name == bill }?.category?.takeIf { it.isNotBlank() && picked == t.category }?.let { picked = it }
                        }
                    } }
                }
                FieldRow("Note", note, { note = it }, "Add a note")
            }

            PrimaryButton("Save changes", {
                haptics.confirm()
                if (from != t.fromPot) vm.setPaidFrom(t, from)
                if (note.trim() != t.note) vm.setNote(t, note)
                if (bill != savedBill) vm.setPaysBill(t, bill.ifEmpty { com.localledger.spending.data.NOT_A_BILL })
                if (!detailsChanged) Unit
                else if (payee.trim() == t.payee && amt == t.amount && newDate == t.date)
                    vm.saveCategory(t, picked, always, if (picked != t.category) "Moved to ${picked.replace("/", " › ")}" else "Always ${picked.replace("/", " › ")} for ${t.payee}")
                else vm.updateTransaction(t, newDate, payee.trim(), amt, picked, always)
                onDismiss()
            }, Modifier.fillMaxWidth(), enabled = changed && amt > 0)

            DeleteLink("Delete transaction") { confirmDelete = true }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        icon = { Glyph(LLIcons.Trash, LL.Neg, 24) },
        title = { Text("Delete this transaction?") },
        text = { Text("${t.payee} · ${rupiah(t.amount)}" + "\n" + "This can't be undone.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteTransaction(t); onDismiss() }) { Text("Delete", color = LL.Neg) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
    )
    if (pickDate) {
        val utc = java.time.ZoneOffset.UTC
        val st = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = runCatching { java.time.LocalDate.parse(day).atStartOfDay(utc).toInstant().toEpochMilli() }.getOrNull())
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = { TextButton(onClick = { st.selectedDateMillis?.let { day = java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate().toString() }; pickDate = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
            colors = DatePickerDefaults.colors(containerColor = LL.Card),
        ) { androidx.compose.material3.DatePicker(st, showModeToggle = false, colors = DatePickerDefaults.colors(containerColor = LL.Card, selectedDayContainerColor = LL.Text, selectedDayContentColor = LL.Bg)) }
    }
}

/** "2026-11-29 18:01" -> "Sun 29 Nov · 18:01" */
fun dayLabel(date: String): String = runCatching {
    val d = java.time.LocalDate.parse(date.take(10))
    val name = d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    val mon = d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    "$name ${d.dayOfMonth} $mon" + date.drop(10).trim().take(5).let { if (it.isNotEmpty()) " · $it" else "" }
}.getOrDefault(date)

/** The month one step back (-1) or forward (1), or null at the ends: your first month with data, and this month (or the latest data, if later). */
fun monthStep(month: String, all: List<String>, current: String = com.localledger.spending.data.Periods.key(java.time.LocalDate.now().toString()), dir: Int): String? {
    val first = all.firstOrNull() ?: month
    val last = maxOf(all.lastOrNull() ?: month, current)
    return if (dir < 0) (if (month > first) prevMonth(month) else null) else (if (month < last) nextMonth(month) else null)
}

/** ‹ Nov 2026 › stepping through the months that have data. */
@Composable
fun MonthStepper(month: String, all: List<String>, current: String = com.localledger.spending.data.Periods.key(java.time.LocalDate.now().toString()),
    onLabel: (() -> Unit)? = null, framed: Boolean = true, onChange: (String) -> Unit) {
    val canBack = monthStep(month, all, current, -1) != null
    val canNext = monthStep(month, all, current, 1) != null
    Row(if (framed) Modifier.card() else Modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clickable(enabled = canBack, onClickLabel = "Previous month") { onChange(prevMonth(month)) }, contentAlignment = Alignment.Center) {
            Glyph(LLIcons.ChevronLeft, if (canBack) LL.Text else LL.Disabled, 20, description = "Previous month")
        }
        Text(monthLabel(month).let { it.take(3) + " " + it.takeLast(4) }, style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text,
            modifier = if (onLabel != null) Modifier.clickable(onClickLabel = "Choose period", onClick = onLabel).padding(vertical = 14.dp) else Modifier)
        Box(Modifier.size(48.dp).clickable(enabled = canNext, onClickLabel = "Next month") { onChange(nextMonth(month)) }, contentAlignment = Alignment.Center) {
            Glyph(LLIcons.ChevronRight, if (canNext) LL.Text else LL.Disabled, 20, description = "Next month")
        }
    }
}

/** LocalLedger's joined strip of small figures. */
@Composable
fun Strip(items: List<Pair<String, String>>, framed: Boolean = true) {
    Row(Modifier.fillMaxWidth().then(if (framed) Modifier.card() else Modifier)) {
        items.forEach { (k, v) ->
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp)) {
                Muted(k)
                Text(v, style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text, maxLines = 1)
            }
        }
    }
}

/** One line of the edit sheet: what it is, its current value, and an arrow that turns when it's open. */
@Composable
fun EditRow(label: String, value: String, open: Boolean, first: Boolean = false, muted: Boolean = false, hint: String? = null, onClick: () -> Unit) {
    if (!first) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close $label" else "Change $label", onClick = onClick).heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = LLType.Body, color = LL.Muted)
        Text(value, Modifier.weight(1f), style = LLType.BodyStrong, color = if (muted) LL.Muted else LL.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
        if (hint != null) Text(hint, style = LLType.Caption, color = LL.Muted)
        Glyph(LLIcons.ChevronDown, LL.Muted, 18, modifier = Modifier.rotate(if (open) 180f else 0f))
    }
}

/** The panel under an open [EditRow]. */
@Composable
fun EditPanel(open: Boolean, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) = Reveal(open) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Red "Delete …" line at the bottom of an edit sheet. */
@Composable
fun DeleteLink(text: String, onClick: () -> Unit) = TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
    Glyph(LLIcons.Trash, LL.Neg, 18); Text("  $text", color = LL.Neg)
}

/** A sheet line you type straight into: label on the left, the value on the right. */
@Composable
fun FieldRow(label: String, value: String, onChange: (String) -> Unit, placeholder: String, first: Boolean = false, number: Boolean = false) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (!first) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
    // one TalkBack node (label + value); a tap anywhere on the line puts the cursor in the field
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.pointerInput(Unit) { detectTapGestures { focus.requestFocus() } }.heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = LLType.Body, color = LL.Muted)
        androidx.compose.foundation.text.BasicTextField(value, onChange,
            Modifier.weight(1f).focusRequester(focus), singleLine = true,
            textStyle = LLType.BodyStrong.copy(color = LL.Text, textAlign = androidx.compose.ui.text.style.TextAlign.End),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = if (number) androidx.compose.ui.text.input.KeyboardType.Number else androidx.compose.ui.text.input.KeyboardType.Text,
                capitalization = if (number) androidx.compose.ui.text.input.KeyboardCapitalization.None else androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
            visualTransformation = if (number) Thousands else androidx.compose.ui.text.input.VisualTransformation.None,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(LL.Coral),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) Text(placeholder, style = LLType.BodyStrong, color = LL.Muted, maxLines = 1)
                    inner()
                }
            })
    }
}

/** A sheet line that opens a picker (date, etc.). */
@Composable
fun TapRow(label: String, value: String, first: Boolean = false, onClick: () -> Unit) {
    if (!first) HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Change $label", onClick = onClick).heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = LLType.Body, color = LL.Muted)
        Text(value, Modifier.weight(1f), style = LLType.BodyStrong, color = LL.Text, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Glyph(LLIcons.ChevronRight, LL.Muted, 18)
    }
}

/** A section label with an optional "+ Add …" action on the right (Category budgets, Goals, Investing). */
@Composable
private fun SectionHeader(title: String, action: String?, plus: Boolean = true, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 8.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = LLType.Body, fontWeight = FontWeight.SemiBold, color = LL.Text2)
        if (action != null) Row(Modifier.clip(LLShape.Small).clickable(onClick = onAction).heightIn(min = 44.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (plus) Glyph(LLIcons.Plus, LL.Muted, 16)
            Text(action, color = LL.Muted, style = LLType.Small, fontWeight = FontWeight.Medium)
        }
    }
}

/** A row of Home's "needs you" card: a count tile (or none), what it is, one line of detail, a chevron. */
@Composable
private fun NeedsRow(count: String?, tint: androidx.compose.ui.graphics.Color, title: String, hint: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tappable(onClick = onClick).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (count != null) Box(Modifier.size(36.dp).clip(LLShape.Small).background(tint.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Text(count, color = tint, style = LLType.BodyStrong)
        } else IconTile(LLIcons.Calendar, tint, 36)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = LLType.Body, fontWeight = FontWeight.Medium, color = LL.Text)
            if (hint.isNotEmpty()) Muted(hint, 13, maxLines = 1)
        }
        Glyph(LLIcons.ChevronRight)
    }
}

/** Goal step (0, 25, 50, 75, 100) reached so far. */
internal fun reachedStep(saved: Long, target: Long): Int = if (target <= 0) 0 else ((saved * 4 / target).toInt().coerceIn(0, 4)) * 25

/**
 * Goals that just passed a 25% step since the app last looked: returned for ~1.6 s (with a confirm haptic), once per step.
 * The first time this runs it only remembers where each goal is, so old progress doesn't celebrate.
 */
@Composable
private fun rememberMilestones(state: UiState, vm: AppViewModel): Set<String> {
    var lit by remember { mutableStateOf(emptySet<String>()) }
    val haptics = rememberHaptics()
    val now = state.plan.goals.associate { it.name to reachedStep(com.localledger.spending.data.potBalance(it, state.txs), it.target) }
    LaunchedEffect(now, state.loaded) {
        if (!state.loaded) return@LaunchedEffect
        val seen = vm.prefs.goalSteps
        vm.prefs.goalSteps = now.map { (n, st) -> "$n|$st" }.toSet()
        if (seen == null) return@LaunchedEffect
        val before = seen.associate { it.substringBeforeLast('|') to (it.substringAfterLast('|').toIntOrNull() ?: 0) }
        val newly = now.filter { (n, st) -> st > (before[n] ?: 0) }.keys
        if (newly.isEmpty()) return@LaunchedEffect
        haptics.confirm(); lit = newly
        kotlinx.coroutines.delay(1600); lit = emptySet()
    }
    return lit
}


/** Budget ring for one category: spent (its colour), held for bills (slate), the rest empty; red past the budget. Centre holds [content]. */
@Composable
private fun BudgetSplitRing(spent: Long, held: Long, budget: Long, color: Color, size: Int, content: @Composable ColumnScope.() -> Unit) {
    val over = spent + held > budget
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(size.dp)) {
            val w = 12.dp.toPx()
            val tl = androidx.compose.ui.geometry.Offset(w / 2, w / 2)
            val sz = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            fun arc(c: Color, from: Float, sweep: Float) { if (sweep > 0f) drawArc(c, -90f + 360f * from, 360f * sweep, false, tl, sz, style = androidx.compose.ui.graphics.drawscope.Stroke(w)) }
            arc(LL.Track, 0f, 1f)
            val total = maxOf(budget, spent + held).toFloat()
            arc(if (over) LL.Neg else color, 0f, spent / total)
            arc(LL.Held, spent / total, held / total)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
private fun LegendLine(color: Color, label: String, amount: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Dot(color)
        Text(label, Modifier.weight(1f), style = LLType.Small, color = LL.Text2)
        Text(rupiahShort(amount), style = LLType.Small, fontWeight = FontWeight.SemiBold, color = LL.Text)
    }
}
