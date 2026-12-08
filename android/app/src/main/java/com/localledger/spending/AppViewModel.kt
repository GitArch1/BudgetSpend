package com.localledger.spending

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.localledger.spending.data.Allocation
import com.localledger.spending.data.Bill
import com.localledger.spending.data.Goal
import com.localledger.spending.data.Look
import com.localledger.spending.data.GoogleAuth
import com.localledger.spending.data.PlanData
import com.localledger.spending.data.Prefs
import com.localledger.spending.data.SheetsApi
import com.localledger.spending.data.SheetsException
import com.localledger.spending.data.Tx
import com.localledger.spending.data.CatNode
import com.localledger.spending.data.OWN_TRANSFER
import com.localledger.spending.data.allCategories
import com.localledger.spending.data.categoryTree
import com.localledger.spending.data.isRemoved
import com.localledger.spending.data.remapAfterRemoval
import com.localledger.spending.data.sheetIdFrom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

data class UiState(
    val needsSetup: Boolean = false,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val consent: PendingIntent? = null,      // Google's "allow access to Sheets" screen, when needed
    val txs: List<Tx> = emptyList(),
    val summaryCategories: List<String> = emptyList(),
    val plan: PlanData = PlanData(),
    val undo: Tx? = null,                    // a swiped-away transaction, deleted for real once its Undo bar goes
) {
    val categories: List<String> get() = allCategories(summaryCategories, plan, txs)
}

/** All data lives in the Google Sheet; every change is written there, then the sheet is read again. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val _state = MutableStateFlow(UiState(needsSetup = !prefs.onboarded || prefs.sheetId == null))
    val state: StateFlow<UiState> = _state
    private var pending: (suspend (SheetsApi) -> Unit)? = null
    // one sheet change at a time, so two quick taps cannot interleave (declared before init, which already writes)
    private val sheetLock = Mutex()
    private val queued = AtomicInteger(0)
    private var tabsChecked = false

    init { if (!_state.value.needsSetup) refresh() }

    fun connect(link: String): Boolean {
        val id = sheetIdFrom(link) ?: return false
        prefs.sheetId = id
        refresh()
        return true
    }

    /** Settings › Switch sheet: same checks as setup; the old sheet's data is dropped from the screen first. */
    fun switchSheet(link: String): Boolean {
        val id = sheetIdFrom(link) ?: return false
        if (id == prefs.sheetId) return true
        prefs.sheetId = id
        prefs.notifiedRefs = null      // don't alert about the new sheet's old rows
        prefs.remindedBills = emptySet()
        tabsChecked = false
        _state.update { UiState(loading = true) }
        refresh()
        return true
    }

    /** Settings › Sign out: forgets the sheet and setup on this phone, back to the welcome screen. The sheet is untouched. */
    fun signOut() {
        prefs.signOut()
        tabsChecked = false
        _state.update { UiState(needsSetup = true) }
    }

    fun finishSetup() {
        prefs.onboarded = true
        _state.update { it.copy(needsSetup = false) }
    }

    fun refresh(done: String? = null) = write(done) { }

    fun saveCategory(tx: Tx, category: String, remember: Boolean, done: String? = null) {
        _state.update { s -> s.copy(txs = s.txs.map { if (it.ref == tx.ref) it.copy(category = category, reviewed = true) else it }) }
        write(done) { api ->
            api.saveCategory(tx.ref, category)
            if (remember && tx.payee.isNotBlank()) api.addRule(tx.payee, category)
        }
    }

    /** [goal] blank: the transaction goes back to counting against the monthly budget. */
    fun setPaidFrom(tx: Tx, goal: String) {
        if (tx.fromPot == goal) return
        _state.update { s -> s.copy(txs = s.txs.map { if (it.ref == tx.ref) it.copy(fromPot = goal) else it }) }
        write(if (goal.isEmpty()) "Back in the monthly budget" else "Paid from $goal") { it.setPaidFrom(tx.ref, goal) }
    }

    /** Adds, changes or (with "") removes your note on a transaction. */
    fun setNote(tx: Tx, note: String) {
        val n = note.trim()
        if (tx.note == n) return
        _state.update { s -> s.copy(txs = s.txs.map { if (it.ref == tx.ref) it.copy(note = n) else it }) }
        write(if (n.isEmpty()) "Note removed" else "Note saved") { it.setNote(tx.ref, n) }
    }

    /** Links (or, with "", unlinks) a payment to a Plan bill, so the bill's placeholder stops showing. */
    fun setPaysBill(tx: Tx, bill: String) {
        if (tx.paysBill == bill) return
        _state.update { s -> s.copy(txs = s.txs.map { if (it.ref == tx.ref) it.copy(paysBill = bill) else it }) }
        write(if (bill.isEmpty() || bill == com.localledger.spending.data.NOT_A_BILL) "Removed from the bill" else "Linked to $bill") { it.setBillPaid(tx.ref, bill) }
    }

    fun addGoalEntry(goal: String, kind: String, amount: Long) {
        val e = com.localledger.spending.data.GoalEntry(java.time.LocalDate.now().toString(), kind, amount)
        _state.update { s -> s.copy(plan = s.plan.copy(goals = s.plan.goals.map { if (it.name == goal) it.copy(log = it.log + e) else it })) }
        write(when (kind) { "value" -> "Value saved"; "out" -> "Taken out"; else -> "Added" }) { it.addGoalEntry(goal, e) }
    }

    /** Removes a hand-noted goal line (the sheet keeps it, with an "undo" line after it). */
    fun removeGoalEntry(goal: String, e: com.localledger.spending.data.GoalEntry) {
        _state.update { s -> s.copy(plan = s.plan.copy(goals = s.plan.goals.map { g -> if (g.name == goal) g.copy(log = g.log.toMutableList().apply { remove(e) }) else g })) }
        write("Removed") { it.addGoalEntry(goal, e.copy(kind = "undo:${e.kind}")) }
    }

    fun markAllReviewed(refs: Set<String>) {
        _state.update { s -> s.copy(txs = s.txs.map { if (it.ref in refs) it.copy(reviewed = true) else it }) }
        write("Marked ${refs.size} as reviewed") { it.markReviewed(refs) }
    }

    /** Adds a category unless it already exists (any upper/lower case); returns the path to use. */
    fun addCategory(path: String): String {
        val p = path.split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/")
        val s = _state.value
        s.categories.firstOrNull { it.equals(p, ignoreCase = true) }?.let { return it }
        if (p.isEmpty()) return p
        _state.update { it.copy(plan = it.plan.copy(categories = it.plan.categories + p, removed = it.plan.removed - p)) }
        write("Added ${p.replace("/", " › ")}") { it.addCategory(p, s.plan.order[p]) }
        return p
    }

    /** Saves a new order for groups of siblings in one write; shown at once, then written to the sheet. */
    fun setOrder(groups: List<List<String>>) {
        if (groups.isEmpty()) return
        _state.update { s -> s.copy(plan = s.plan.copy(order = s.plan.order + groups.flatMap { g -> g.mapIndexed { i, p -> p to i } })) }
        write(null) { it.setOrder(groups) }
    }

    /** Deletes a category (and its subcategories); its transactions become Uncategorized and go back to Review. */
    fun removeCategory(path: String) {
        val s0 = _state.value
        fun under(n: List<CatNode>): List<String> = n.flatMap { listOf(it.path) + under(it.children) }
        val descendants = under(categoryTree(s0.categories)).filter { it.startsWith("$path/") }
        val budgeted = s0.plan.budgets.keys.filter { isRemoved(it, setOf(path)) }
        _state.update { s ->
            s.copy(
                plan = s.plan.copy(removed = s.plan.removed + path + descendants, budgets = s.plan.budgets - budgeted.toSet()),
                txs = s.txs.map { t -> remapAfterRemoval(t.category, path)?.let { to -> t.copy(category = to, reviewed = t.reviewed && to.isNotEmpty()) } ?: t },
            )
        }
        write("Deleted ${path.substringAfterLast('/')}") { it.removeCategory(path, descendants, budgeted) }
    }
    fun setBudget(path: String, monthly: Long) = write(when { monthly <= 0 -> "No limit for ${path.substringAfterLast('/')}"; path.startsWith("Investment") -> "Target saved"; else -> "Budget saved" }) { it.setBudget(path, monthly) }
    /** Adds or edits a bill; a renamed bill replaces the old one (written with amount 0, which reads as removed). */
    fun replaceBill(old: Bill?, new: Bill) = write("${new.name} saved") { api ->
        if (old != null && old.name != new.name) api.saveBill(old.copy(amount = 0))
        api.saveBill(new)
    }
    fun deleteBill(b: Bill) = write("${b.name} deleted") { it.saveBill(b.copy(amount = 0)) }

    /** Adds or edits a goal. A renamed goal keeps what month reviews already put towards it. */
    fun replaceGoal(old: Goal?, new: Goal) = write("Goal saved") { api ->
        if (old != null && old.name != new.name) {
            api.saveGoal(old.copy(target = 0))
            api.saveGoal(new)
        } else api.saveGoal(new)
    }.also {
        // the pot's balance lives in its Savings/<name> transactions, so they follow the new name
        val oldPath = old?.let { com.localledger.spending.data.potPath(it.name) }
        if (old != null && old.name != new.name && _state.value.categories.any { it == oldPath }) renameCategory(oldPath!!, new.name)
    }
    /** Icon / colour for a category path or goalKey(name); shows at once everywhere, then is saved to the Looks tab. */
    fun setLook(key: String, look: Look) {
        _state.update { s -> s.copy(plan = s.plan.copy(looks = s.plan.looks + (key to look))) }
        write(null) { it.saveLook(key, look) }
    }
    fun deleteGoal(g: Goal) = write("${g.name} deleted") { it.saveGoal(g.copy(target = 0)) }

    fun updateTransaction(tx: Tx, date: String, payee: String, amount: Long, category: String, remember: Boolean) {
        _state.update { s -> s.copy(txs = s.txs.map { if (it.ref == tx.ref) it.copy(date = date, payee = payee, amount = amount, category = category, reviewed = true) else it }) }
        write("Saved") { api ->
            api.updateTransaction(tx.ref, date, payee, amount, category)
            if (remember && payee.isNotBlank() && category.isNotBlank()) api.addRule(payee, category)
        }
    }

    private var pendingDelete: Tx? = null
    private var pendingIndex = 0

    /** Hides [tx] at once and offers Undo; the sheet is only written when the Undo bar goes away ([commitDelete]). */
    fun deleteWithUndo(tx: Tx) {
        commitDelete()
        pendingDelete = tx
        _state.update { s -> pendingIndex = s.txs.indexOfFirst { it.ref == tx.ref }.coerceAtLeast(0); s.copy(txs = s.txs.filter { it.ref != tx.ref }, undo = tx) }
    }
    fun undoDelete() {
        val t = pendingDelete ?: return
        pendingDelete = null
        _state.update { s -> s.copy(txs = s.txs.toMutableList().apply { add(pendingIndex.coerceAtMost(size), t) }, undo = null) }
    }
    fun commitDelete() {
        val t = pendingDelete ?: return
        pendingDelete = null
        _state.update { it.copy(undo = null) }
        deleteTransaction(t)
    }

    fun deleteTransaction(tx: Tx) {
        _state.update { s -> s.copy(txs = s.txs.filter { it.ref != tx.ref }) }
        write("Transaction deleted") { it.deleteTransaction(tx.ref) }
    }

    /** Renames a category (its last part); subcategories, budgets, transactions and rules follow. Returns false if taken. */
    fun renameCategory(path: String, newName: String, budget: Long? = null): Boolean {
        val name = newName.trim().replace("/", "-")
        if (name.isEmpty()) return false
        val new = if ('/' in path) path.substringBeforeLast('/') + "/" + name else name
        if (new == path) return true
        val s0 = _state.value
        if (s0.categories.any { it != path && it.equals(new, ignoreCase = true) }) return false
        fun under(n: List<CatNode>): List<String> = n.flatMap { listOf(it.path) + under(it.children) }
        val descendants = under(categoryTree(s0.categories)).filter { it.startsWith("$path/") }
        fun moved(p: String) = new + p.removePrefix(path)
        _state.update { s -> s.copy(
            txs = s.txs.map { t -> if (t.category == path || t.category.startsWith("$path/")) t.copy(category = moved(t.category)) else t },
            plan = s.plan.copy(
                categories = s.plan.categories.map { if (it == path || it.startsWith("$path/")) moved(it) else it } + new,
                budgets = s.plan.budgets.mapKeys { (k, _) -> if (k == path || k.startsWith("$path/")) moved(k) else k }.let { b -> if (budget == null) b else b + (new to budget) },
                order = s.plan.order + (s.plan.order[path]?.let { mapOf(new to it) } ?: emptyMap()),
                removed = s.plan.removed + path,
            ),
        ) }
        val looks = s0.plan.looks.filterKeys { it == path || it.startsWith("$path/") }.mapKeys { (k, _) -> moved(k) }
        _state.update { s -> s.copy(plan = s.plan.copy(looks = s.plan.looks + looks)) }
        write("Renamed to $name") { api ->
            api.renameCategory(path, new, descendants, s0.plan.budgets, s0.plan.order, s0.plan.budgetLog, budget)
            looks.forEach { (k, l) -> api.saveLook(k, l) }   // icon and colour follow the new name
        }
        return true
    }

    fun saveBill(b: Bill) = write("${b.name} saved") { it.saveBill(b) }
    fun saveGoal(g: Goal) = write("Goal saved") { it.saveGoal(g) }
    fun setDebt(ref: String, status: String) = write(null) { it.setDebt(ref, status) }
    fun saveAllocations(month: String, items: List<Allocation>) = write("Plan saved") { it.saveAllocations(month, items) }
    /** Shows at once, then appends the move to the Allocations tab. */
    fun saveMove(m: Allocation) {
        _state.update { it.copy(plan = it.plan.copy(allocations = it.plan.allocations + m.copy(saved = SheetsApi.now()))) }
        write("Moved") { it.saveMove(m) }
    }

    fun addTransaction(date: String, type: String, payee: String, category: String, amount: Long, note: String, monthlyBill: Bill?, loan: Boolean) =
        write(when { type == OWN_TRANSFER -> "Transfer saved"; type.startsWith("Income") -> "Income saved"; else -> "Expense saved" }) { api ->
            val ref = api.addTransaction(date, type, payee, category, amount, note)
            monthlyBill?.let { api.saveBill(it) }
            if (loan) api.setDebt(ref, "lent")
        }

    fun consumeMessages() = _state.update { it.copy(error = null, message = null) }

    /** Called with the result of Google's consent screen. */
    fun onConsent(data: Intent?) {
        _state.update { it.copy(consent = null) }
        val token = GoogleAuth.tokenFromIntent(getApplication(), data)
        val job = pending
        pending = null
        if (token == null || job == null) {
            if (job != null) queued.decrementAndGet()
            _state.update { it.copy(error = "Google access wasn't granted. Tap refresh to try again.") }
            return
        }
        run(token, job)
    }


    /** Runs [change] against the sheet, then reloads everything so the app always shows what the sheet holds. */
    private fun write(done: String?, change: suspend (SheetsApi) -> Unit) {
        queued.incrementAndGet()
        val job: suspend (SheetsApi) -> Unit = { api ->
            try {
                sheetLock.withLock {
                    fun apply(d: com.localledger.spending.data.SheetData, msg: String?) {
                        com.localledger.spending.data.Periods.starts = com.localledger.spending.data.periodStarts(d.txs, java.time.LocalDate.now())
                        val hidden = pendingDelete?.ref
                        _state.update { it.copy(txs = if (hidden == null) d.txs else d.txs.filter { t -> t.ref != hidden }, summaryCategories = d.summaryCategories, plan = d.plan, loaded = true, message = msg) }
                    }
                    try {
                        if (!tabsChecked) { api.ensureTabs(); tabsChecked = true }
                        change(api)
                        val d = api.load()
                        // a reload taken while later changes are still waiting would undo what they already show; the last one applies
                        if (queued.get() == 1) apply(d, done) else if (done != null) _state.update { it.copy(message = done) }
                    } catch (e: Exception) {
                        // the last change failed: show what the sheet really holds instead of the change that didn't save
                        if (queued.get() == 1) runCatching { api.load() }.getOrNull()?.let { apply(it, null) }
                        throw e
                    }
                }
            } finally { queued.decrementAndGet() }
        }
        viewModelScope.launch {
            try {
                val auth = GoogleAuth.authorize(getApplication())
                if (auth.hasResolution()) {
                    if (pending != null) queued.decrementAndGet() // the older waiting change is replaced, never runs
                    pending = job
                    _state.update { it.copy(consent = auth.pendingIntent) }
                } else {
                    run(auth.accessToken ?: error("No access token from Google"), job)
                }
            } catch (e: Exception) {
                queued.decrementAndGet() // never reached the job
                _state.update { it.copy(error = friendly(e)) }
            }
        }
    }

    private fun run(token: String, job: suspend (SheetsApi) -> Unit) {
        val id = prefs.sheetId ?: run { queued.decrementAndGet(); return }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                job(SheetsApi(token, id))
            } catch (e: Exception) {
                _state.update { it.copy(error = friendly(e)) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private fun friendly(e: Exception): String = when {
        e is SheetsException && e.code == 404 -> e.message ?: "Sheet not found. Check the link."
        e is SheetsException && e.code == 403 -> "This Google account can't open that sheet."
        e is java.io.IOException -> "No internet connection. Showing the last loaded data."
        else -> e.message ?: "Something went wrong."
    }
}
