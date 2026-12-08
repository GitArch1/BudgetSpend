package com.localledger.spending.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localledger.spending.AppViewModel
import com.localledger.spending.data.Privacy
import com.localledger.spending.data.reviewQueue

enum class Tab(val label: String) { Home("Home"), Plan("Plan"), Reports("Insights"), Transactions("Activity") }

/** Screens that open over the tabs (they keep the tab bar, like the mockup). */
enum class Overlay { None, Add, MonthReview, Settings, Review }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel, onLockChanged: (Boolean) -> Unit, openReview: Boolean = false, onOpened: () -> Unit = {}) {
    val state by vm.state.collectAsStateWithLifecycle()
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.onConsent(it.data) }
    LaunchedEffect(state.consent) {
        state.consent?.let { consent.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    }
    if (state.needsSetup) {
        WelcomeScreen(state, vm, onLockChanged)
        return
    }

    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.None) }
    var reviewKey by rememberSaveable { mutableStateOf<String?>(null) }   // period the month review opens on (null = latest)
    var homeDetail by rememberSaveable { mutableStateOf<String?>(null) }   // category page open on Home
    var planTarget by remember { mutableStateOf<PlanTarget?>(null) }       // what a tap elsewhere asked Plan to show
    fun openPlan(t: PlanTarget) { planTarget = t; tab = Tab.Plan; overlay = Overlay.None }
    LaunchedEffect(Unit) { Privacy.hidden = vm.prefs.hideAmounts; Joy.load(vm.prefs); Closed.load(vm.prefs) }
    val roots = state.categories.map { it.substringBefore('/') }.filter { it.isNotBlank() }.distinct()
    LaunchedEffect(state.plan.looks, roots) {
        LL.assign(roots)
        LL.custom.clear()
        // only picks from today's palette count: the old pastel set clashed, so those categories fall back to their own slot
        state.plan.looks.forEach { (k, l) -> if ('/' !in k && !k.startsWith("goal:") && l.color.uppercase() in CatIcons.PALETTE) CatIcons.parse(l.color)?.let { LL.custom[k] = it } }
    }
    LaunchedEffect(openReview) { if (openReview) { tab = Tab.Home; overlay = Overlay.Review; onOpened() } }
    BackHandler(enabled = overlay != Overlay.None || tab != Tab.Home) {
        if (overlay != Overlay.None) overlay = Overlay.None else tab = Tab.Home
    }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(state.error, state.message) {
        (state.error ?: state.message)?.let { vm.consumeMessages(); snack.showSnackbar(it) }
    }
    LaunchedEffect(state.undo) {
        state.undo?.let {
            val r = snack.showSnackbar("Transaction deleted", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Short)
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoDelete() else vm.commitDelete()
        }
    }
    val toReview = reviewQueue(state.txs).size
    // pull down on any tab to read the sheet again; the spinner stays while the sheet is being read
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(state.loading) { if (!state.loading) pulled = false }
    LaunchedEffect(pulled) { if (pulled) { kotlinx.coroutines.delay(20_000); pulled = false } } // e.g. waiting on Google's consent screen

    Scaffold(
        containerColor = LL.Bg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            // no app bar: each screen opens with its own title; this only keeps clear of the status bar and shows sheet reads
            Column(Modifier.statusBarsPadding()) {
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = LL.Text, trackColor = androidx.compose.ui.graphics.Color.Transparent)
                else Spacer(Modifier.height(2.dp))
            }
        },
        bottomBar = {
            // docked, full width: hairline on top, the open tab in white with a short bar above it
            Column(Modifier.background(LL.Bg.copy(alpha = .96f))) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(LL.Line))
                Row(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                    TabButton("Home", LLIcons.Home, tab == Tab.Home && overlay == Overlay.None) { if (tab == Tab.Home) homeDetail = null; tab = Tab.Home; overlay = Overlay.None }
                    TabButton("Plan", LLIcons.Plan, tab == Tab.Plan && overlay == Overlay.None) { tab = Tab.Plan; overlay = Overlay.None }
                    TabButton("Review", LLIcons.Review, overlay == Overlay.Review, badge = toReview) { overlay = Overlay.Review }
                    TabButton("Insights", LLIcons.Reports, tab == Tab.Reports && overlay == Overlay.None) { tab = Tab.Reports; overlay = Overlay.None }
                    TabButton("Activity", LLIcons.List, tab == Tab.Transactions && overlay == Overlay.None) { tab = Tab.Transactions; overlay = Overlay.None }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            // each screen leaves the way it came: Add rises from the + button (bottom) and drops back down;
            // Month review and Settings slide in from the right and back out to the right. Tabs switch instantly.
            val reduce = reduceMotion()
            AnimatedContent(overlay, label = "overlay", transitionSpec = {
                val spec = spring<IntOffset>(dampingRatio = 1f, stiffness = LLMotion.STIFFNESS)
                val fade = spring<Float>(dampingRatio = 1f, stiffness = LLMotion.STIFFNESS)
                fun inFrom(o: Overlay) = if (o == Overlay.Add) slideInVertically(spec) { it } else slideInHorizontally(spec) { it }
                val out = spring<IntOffset>(dampingRatio = 1f, stiffness = LLMotion.STIFFNESS * 1.6f) // leaving is quicker than arriving
                fun outTo(o: Overlay) = if (o == Overlay.Add) slideOutVertically(out) { it } else slideOutHorizontally(out) { it }
                when {
                    reduce -> fadeIn(fade) togetherWith fadeOut(fade)
                    targetState != Overlay.None -> (inFrom(targetState) togetherWith fadeOut(fade, 0.6f)).apply { targetContentZIndex = 1f }
                    else -> (fadeIn(fade, 0.6f) togetherWith outTo(initialState)).apply { targetContentZIndex = -1f }
                }
            }) { shown ->
            Box(Modifier.fillMaxSize().ambient()) {
            when (shown) {
                Overlay.Add -> AddScreen(state, vm, onClose = { overlay = Overlay.None })
                Overlay.MonthReview -> MonthReviewScreen(state, vm, startKey = reviewKey, onClose = { overlay = Overlay.None; reviewKey = null })
                Overlay.Settings -> SettingsScreen(state, vm, onLockChanged, onClose = { overlay = Overlay.None })
                Overlay.Review -> ReviewScreen(state, vm, onClose = { overlay = Overlay.None })
                Overlay.None -> androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                    isRefreshing = pulled, onRefresh = { pulled = true; vm.refresh("Up to date") }, modifier = Modifier.fillMaxSize(),
                ) { when (tab) {
                    Tab.Home -> HomeScreen(state, vm, toReview, homeDetail, { homeDetail = it }, onReview = { overlay = Overlay.Review }, onPlan = ::openPlan,
                        onMonthReview = { reviewKey = it; overlay = Overlay.MonthReview }, onTransactions = { tab = Tab.Transactions },
                        onInsights = { tab = Tab.Reports }, onSettings = { overlay = Overlay.Settings })
                    Tab.Plan -> PlanScreen(state, vm, planTarget, onTargetUsed = { planTarget = null }, onMonthReview = { reviewKey = it; overlay = Overlay.MonthReview }, onAdd = { overlay = Overlay.Add })
                    Tab.Reports -> ReportsScreen(state, vm)
                    Tab.Transactions -> TransactionsScreen(state, vm, onPlan = ::openPlan, onReview = { overlay = Overlay.Review }, onAdd = { overlay = Overlay.Add })
                } }
            }
            }
            }
        }
    }
}

/** One tab: icon over label; the open one is white with a 2dp bar above it. Review carries a brass count badge that pops when it rises. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.TabButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, badge: Int = 0, onClick: () -> Unit) {
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    val haptics = rememberHaptics()
    var last by remember { mutableStateOf(badge) }
    val reduce = reduceMotion()
    val settle = llSpring<Float>()
    LaunchedEffect(badge) {
        if (badge > last && !reduce) {
            haptics.tick()
            pop.animateTo(1.15f, androidx.compose.animation.core.tween(90, easing = EaseOut))
            pop.animateTo(1f, settle)
        }
        last = badge
    }
    val c = if (selected) LL.Text else LL.Muted
    Column(Modifier.weight(1f).height(54.dp).clip(LLShape.Small)
        .clickable(onClickLabel = if (badge > 0) "$label, $badge waiting" else label, role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.width(24.dp).height(2.dp).clip(LLShape.Pill).background(if (selected) LL.Text else androidx.compose.ui.graphics.Color.Transparent))
        Spacer(Modifier.height(2.dp))
        Box {
            Icon(icon, null, tint = c, modifier = Modifier.size(22.dp))
            if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .heightIn(min = 16.dp).widthIn(min = 16.dp).clip(LLShape.Tiny).background(LL.Amber).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                Text(if (badge > 99) "99+" else "$badge", style = LLType.Micro, color = LL.Bg, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(label, style = LLType.Micro, color = c, maxLines = 1)
    }
}
