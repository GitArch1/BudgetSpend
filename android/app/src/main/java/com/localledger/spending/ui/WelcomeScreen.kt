package com.localledger.spending.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.reviewQueue
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.summarize
import com.localledger.spending.data.latestMonth

/** First run: welcome → connect your sheet (Google sign-in) → permissions → done. */
@Composable
fun WelcomeScreen(state: UiState, vm: AppViewModel, onLockChanged: (Boolean) -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    // the LocalLedger Spend sheet created earlier; any other sheet link also works
    var link by rememberSaveable { mutableStateOf("") }
    var bad by rememberSaveable { mutableStateOf(false) }
    var notify by rememberSaveable { mutableStateOf(true) }
    var lock by rememberSaveable { mutableStateOf(vm.prefs.lockEnabled) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(Modifier.fillMaxSize().background(LL.Bg).systemBarsPadding().imePadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp)) {
            if (step in 1..2) BackButton("Back") { step-- }
            Spacer1()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 16.dp)) {
                repeat(4) { i -> Box(Modifier.size(width = if (i == step) 20.dp else 6.dp, height = 6.dp).clip(LLShape.Small).background(if (i <= step) LL.Text else LL.Track)) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (step) {
                0 -> {
                    Spacer(Modifier.height(32.dp))
                    BrandMark(40.dp)
                    Text("Your BCA spending, sorted.", style = LLType.Lead, fontWeight = FontWeight.SemiBold, color = LL.Text, lineHeight = 38.sp)
                    Muted("BudgetSpend reads your myBCA payments from your sheet, asks you to confirm each category, and tracks budgets, bills and goals. Everything is stored in your own Google Sheet.", 15)
                    listOf("BCA payments added automatically from your email", "You confirm each category, so totals are right", "Budgets, bills, goals and month reviews").forEach {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Glyph(LLIcons.Check, LL.Pos, 18, modifier = Modifier.padding(top = 4.dp))
                            Text(it, color = LL.Text, style = LLType.Body)
                        }
                    }
                }
                1 -> {
                    Spacer(Modifier.height(16.dp))
                    ScreenHeader("Connect your sheet")
                    Muted("Your Google account is your BudgetSpend account; there's no separate password. Google asks which account to use and whether the app may open your sheets.", 15)
                    LLField(link, { link = it; bad = false }, "Google Sheets link", Modifier.fillMaxWidth(), label = "Sheet link")
                    if (bad) Text("That doesn't look like a Google Sheets link.", color = LL.Neg, style = LLType.Small)
                    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label("What the app stores")
                        Muted("Only this sheet. New tabs are added for budgets, categories, bills, goals, debts and month plans. Your Gmail isn't opened by the app; your own Apps Script copies BCA emails into the sheet.", 14)
                    }
                    when {
                        state.loading -> Muted("Connecting…", 14)
                        state.loaded -> Text("Connected: ${state.txs.size} transactions, ${reviewQueue(state.txs).size} to review.", color = LL.Pos, style = LLType.Small)
                    }
                }
                2 -> {
                    Spacer(Modifier.height(16.dp))
                    ScreenHeader("Stay up to date")
                    Muted("Choose what the app may do. You can change these later.", 15)
                    ListCard {
                        SwitchRow("New transaction alerts", "A notification for each new BCA payment, with a Confirm button", notify) { notify = it }
                        HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                        SwitchRow("Fingerprint lock", "Ask for your fingerprint or PIN when the app opens", lock) { lock = it }
                    }
                }
                else -> {
                    Spacer(Modifier.height(32.dp))
                    ScreenHeader("You're all set")
                    val m = latestMonth(state.txs)
                    Muted(if (m != null) "Connected to your sheet. This month so far: ${rupiah(summarize(state.txs, m).spent)} spent across ${state.txs.count { it.period == m }} transactions." else "Connected to your sheet.", 15)
                    val q = reviewQueue(state.txs).size
                    if (q > 0) Muted("$q transactions are waiting for review. If they're from before you started, use “Mark all as reviewed” on the Review tab.", 14)
                }
            }
        }
        PrimaryButton(
            when (step) { 0 -> "Get started"; 1 -> if (state.loaded) "Use this sheet" else "Continue with Google"; 2 -> "Finish setup"; else -> "Go to Home" },
            onClick = {
                when (step) {
                    0 -> step = 1
                    1 -> if (state.loaded) step = 2 else bad = !vm.connect(link)
                    2 -> {
                        if (notify && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        vm.prefs.lockEnabled = lock
                        onLockChanged(lock)
                        step = 3
                    }
                    else -> vm.finishSetup()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !(step == 1 && state.loading),
        )
        Spacer(Modifier.width(1.dp).height(8.dp))
    }
}
