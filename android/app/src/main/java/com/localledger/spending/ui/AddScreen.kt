package com.localledger.spending.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localledger.spending.AppViewModel
import com.localledger.spending.UiState
import com.localledger.spending.data.Bill
import com.localledger.spending.data.INCOME_CATEGORIES
import com.localledger.spending.data.NOT_SPENDING
import com.localledger.spending.data.OWN_TRANSFER
import com.localledger.spending.data.rupiah
import java.time.LocalDate
import java.time.LocalTime

private val WALLETS = listOf("BCA", "Cash", "OVO", "DANA", "GoPay", "Flazz")

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AddScreen(state: UiState, vm: AppViewModel, onClose: () -> Unit) {
    var type by rememberSaveable { mutableStateOf("Expense") }
    var amount by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf("IDR") }
    var rate by rememberSaveable { mutableStateOf("") }      // Rp per 1 unit; you type it (no outside rate service)
    var wallet by rememberSaveable { mutableStateOf("Cash") }
    var toWallet by rememberSaveable { mutableStateOf("OVO") }
    var payee by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var note by rememberSaveable { mutableStateOf("") }
    var monthly by rememberSaveable { mutableStateOf(false) }
    var loan by rememberSaveable { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()

    val amt = amount.toDoubleOrNull() ?: 0.0
    val idr = if (currency == "IDR") amt.toLong() else (amt * (rate.toDoubleOrNull() ?: 0.0)).toLong()
    val cats = if (type == "Income") INCOME_CATEGORIES else state.categories.filter { it.substringBefore('/') !in NOT_SPENDING && !com.localledger.spending.data.isIncomeCategory(it) }
    val validDate = runCatching { LocalDate.parse(date) }.isSuccess
    val canSave = idr > 0 && validDate && (type == "Transfer" || category.isNotBlank()) && (type != "Transfer" || wallet != toWallet)

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScreenHeader("Add a payment", onBack = onClose)
            Segmented(listOf("Expense", "Income", "Transfer"), type, { it }, { type = it; category = ""; loan = false })
            Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // the amount as a big figure, typed on the keypad below (no system keyboard covering the form)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Muted("Amount", 13)
                    Text((if (currency == "IDR") "Rp " else "$currency ") + Thousands.format(amount.ifEmpty { "0" }), style = LLType.Lead,
                        color = if (amount.isEmpty()) LL.Muted else LL.Text, maxLines = 1)
                    // what the chosen budget keeps after this, for spending in the current month
                    val today = LocalDate.now()
                    val key = com.localledger.spending.data.Periods.key(today.toString())
                    val env = if (type == "Expense" && !loan && category.isNotBlank() && validDate && com.localledger.spending.data.Periods.key(date) == key)
                        com.localledger.spending.data.envelopes(state.txs, state.plan, key, today).firstOrNull { it.category == category.substringBefore('/') } else null
                    if (env != null) Text(if (env.available - idr >= 0) "${env.category} keeps ${rupiah(env.available - idr)}" else "${env.category} would be ${rupiah(idr - env.available)} short",
                        style = LLType.Small, color = if (env.available - idr >= 0) LL.Muted else LL.Amber)
                }
                val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", if (currency == "IDR") "000" else ".", "0", "⌫")
                keys.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { k ->
                            Box(Modifier.weight(1f).heightIn(min = 52.dp).clip(LLShape.Inner).background(LL.Sub)
                                .clickable(onClickLabel = if (k == "⌫") "Delete digit" else "Type $k") {
                                    haptics.tick()
                                    amount = when {
                                        k == "⌫" -> amount.dropLast(1)
                                        k == "." -> if ('.' in amount) amount else amount.ifEmpty { "0" } + "."
                                        amount.isEmpty() && k.startsWith("0") -> amount
                                        else -> (amount + k).take(15)
                                    }
                                }, contentAlignment = Alignment.Center) {
                                Text(k, style = LLType.Headline, color = LL.Text)
                            }
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("IDR", "SGD", "USD", "JPY", "MYR").forEach { c -> Chip(c, c == currency, onClick = { currency = c }) }
                }
                if (currency != "IDR") {
                    LLField(rate, { v -> rate = v.filter { it.isDigit() || it == '.' } }, "Rp for 1 $currency", Modifier.fillMaxWidth(), number = true, label = "Rate (Rp per 1 $currency)")
                    if (idr > 0) Muted("≈ ${rupiah(idr)}")
                }
            }
            ListCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muted(when (type) { "Transfer" -> "From wallet"; "Income" -> "Into wallet"; else -> "Paid from" })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WALLETS.forEach { w -> Chip(w, w == wallet, onClick = { wallet = w }) }
                    }
                }
                if (type == "Transfer") {
                    HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Muted("To wallet")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WALLETS.filter { it != wallet }.forEach { w -> Chip(w, w == toWallet, onClick = { toWallet = w }) }
                        }
                    }
                } else {
                    HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LLField(payee, { payee = it }, if (type == "Income") "e.g. Salary from …" else "Shop or person", Modifier.fillMaxWidth(), label = if (type == "Income") "From" else "Paid to")
                        Muted("Category")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            cats.forEach { c -> Chip(c.replace("/", " › "), c == category, onClick = { category = c }, dot = if (type == "Income") LL.Pos else LL.category(c.substringBefore('/'))) }
                        }
                    }
                }
                HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // tap for the system calendar instead of typing yyyy-mm-dd
                    Column(Modifier.weight(1f).heightIn(min = 56.dp).clip(LLShape.Card).background(LL.Sub)
                        .clickable(onClickLabel = "Choose the date") { pickDate = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center) {
                        Muted("Date")
                        Text(if (date == LocalDate.now().toString()) "Today" else dayLabel(date), color = LL.Text, fontWeight = FontWeight.SemiBold)
                    }
                    LLField(note, { note = it }, "Optional", Modifier.weight(1f), label = "Note")
                }
                if (type == "Expense") {
                    HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    SwitchRow("Monthly bill", "", monthly, LLIcons.Repeat) { monthly = it }
                    HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
                    SwitchRow("Loan I gave", "", loan, LLIcons.Wallet) { loan = it }
                }
            }
        }
        HorizontalDivider(color = LL.Line, thickness = 0.5.dp)
        PrimaryButton("Save ${type.lowercase()}", {
            val stamp = "$date ${LocalTime.now().toString().take(5)}"
            val fx = if (currency != "IDR") "$amount $currency @ $rate" else ""
            val fullNote = listOf(fx, note.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
            when (type) {
                "Transfer" -> vm.addTransaction(stamp, OWN_TRANSFER, "$wallet → $toWallet", "", idr, fullNote, null, false)
                "Income" -> vm.addTransaction(stamp, "Income ($wallet)", payee.ifBlank { category }, category, idr, fullNote, null, false)
                else -> vm.addTransaction(stamp, "Manual ($wallet)", payee.ifBlank { category }, if (loan) "Transfer to People" else category, idr, fullNote,
                    if (monthly) Bill(payee.ifBlank { category }, idr, LocalDate.parse(date).dayOfMonth, true, category) else null, loan)
            }
            haptics.confirm()
            onClose()
        }, Modifier.fillMaxWidth().padding(16.dp), enabled = canSave)
    }
    if (pickDate) {
        val utc = java.time.ZoneOffset.UTC
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = runCatching { LocalDate.parse(date).atStartOfDay(utc).toInstant().toEpochMilli() }.getOrNull(),
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = !java.time.Instant.ofEpochMilli(utcTimeMillis).atZone(java.time.ZoneOffset.UTC).toLocalDate().isAfter(java.time.LocalDate.now()) },
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = { TextButton(onClick = {
                picker.selectedDateMillis?.let { date = java.time.Instant.ofEpochMilli(it).atZone(utc).toLocalDate().toString() }
                pickDate = false
            }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
            colors = DatePickerDefaults.colors(containerColor = LL.Card),
        ) {
            DatePicker(picker, showModeToggle = false, colors = DatePickerDefaults.colors(containerColor = LL.Card, selectedDayContainerColor = LL.Text,
                selectedDayContentColor = LL.Bg, todayDateBorderColor = LL.Muted, todayContentColor = LL.Text))
        }
    }
}
