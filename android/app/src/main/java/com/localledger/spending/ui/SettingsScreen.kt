package com.localledger.spending.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Privacy

/** Sheet, alerts, privacy and account. Everything here is stored on the phone; the sheet itself is never changed by it. */
@Composable
fun SettingsScreen(state: UiState, vm: AppViewModel, onLockChanged: (Boolean) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val id = vm.prefs.sheetId.orEmpty()
    var switching by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var notify by remember { mutableStateOf(vm.prefs.notify) }
    var lock by remember { mutableStateOf(vm.prefs.lockEnabled) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Settings", onBack = onClose)

        Label("Google Sheet")
        ListCard {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(if (state.loaded) LLIcons.Check else LLIcons.Info, if (state.loaded) LL.Pos else LL.Amber)
                Column {
                    CardTitle(if (state.loaded) "Connected" else "Not loaded yet")
                    Muted(if (state.loaded) "${state.txs.size} transactions" else "Tap Refresh")
                }
            }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            SettingRow(LLIcons.External, "Open in Google Sheets") { open("https://docs.google.com/spreadsheets/d/$id/edit") }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            SettingRow(LLIcons.Refresh, "Refresh now") { vm.refresh("Up to date") }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            SettingRow(LLIcons.Swap, "Switch sheet") { switching = !switching; bad = false }
            if (switching) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LLField(link, { link = it; bad = false }, "Paste the sheet's link", Modifier.fillMaxWidth(), label = "Sheet link")
                if (bad) Muted("That doesn't look like a Google Sheets link.", 13)
                Muted("Your current sheet stays as it is.")
                PrimaryButton("Use this sheet", { if (vm.switchSheet(link)) { switching = false; link = "" } else bad = true }, Modifier.fillMaxWidth(), enabled = link.isNotBlank())
            }
        }

        Label("Alerts and privacy")
        ListCard {
            SwitchRow("Alerts", "New payments and bills due", notify, LLIcons.Bell) {
                notify = it; vm.prefs.notify = it
                if (it && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            SwitchRow("Fingerprint lock", "", lock, LLIcons.Lock) { lock = it; vm.prefs.lockEnabled = it; onLockChanged(it) }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            SwitchRow("Hide amounts", "", Privacy.hidden, LLIcons.EyeOff) { Privacy.hidden = it; vm.prefs.hideAmounts = it }
        }

        Label("Editing the sheet yourself")
        Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Rule(true, "Change category, amount, payee, date")
            Rule(true, "Delete or sort rows")
            Rule(false, "Move or insert columns")
            Rule(false, "Change Reference No.")
        }

        Label("Account")
        ListCard {
            SettingRow(LLIcons.Shield, "Google access") { open("https://myaccount.google.com/connections") }
            HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
            SettingRow(LLIcons.Logout, "Sign out", danger = true) { confirmSignOut = true }
        }
        Muted("BudgetSpend $version", modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), )
    }
    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text("Sign out on this phone?") },
        text = { Text("Your sheet stays as it is.") },
        confirmButton = { TextButton(onClick = { confirmSignOut = false; vm.signOut() }) { Text("Sign out", color = LL.Neg) } },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
    )
}

@Composable
private fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, if (danger) LL.Neg else LL.Muted)
        Text(title, Modifier.weight(1f), color = if (danger) LL.Neg else LL.Text, fontWeight = FontWeight.Medium)
        if (!danger) Glyph(LLIcons.ChevronRight)
    }
}

@Composable
private fun Rule(ok: Boolean, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Glyph(if (ok) LLIcons.Check else LLIcons.Close, if (ok) LL.Pos else LL.Neg, 18, description = if (ok) "OK" else "Avoid")
    Text(text, style = LLType.Small, color = LL.Text2)
}
