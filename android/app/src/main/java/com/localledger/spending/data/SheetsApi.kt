package com.localledger.spending.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class SheetsException(val code: Int, message: String) : Exception(message)

/** Everything loaded from the sheet in one request. */
data class SheetData(val txs: List<Tx>, val summaryCategories: List<String>, val plan: PlanData)

/**
 * Talks to the LocalLedger Spend sheet through the Google Sheets REST API.
 * Transactions tab: A Date | B Type | C Payee | D Category | E Amount | F Reference No. | G Reviewed | H Location
 * Plan tabs are append-only logs; when a key appears twice, the last row wins, so nothing is ever overwritten.
 */
class SheetsApi(private val token: String, sheetId: String) {
    private val base = "https://sheets.googleapis.com/v4/spreadsheets/$sheetId"

    companion object {
        val PLAN_TABS = mapOf(
            "Budgets" to listOf("Category", "Monthly budget", "Updated"),
            "Categories" to listOf("Category", "Updated", "Position", "Removed"),
            "Bills" to listOf("Name", "Amount", "Day of month", "Remind", "Updated", "Category"),
            "Goals" to listOf("Name", "Target", "By", "Starting amount", "Updated"),
            "Debts" to listOf("Reference No.", "Status", "Updated"),
            "Allocations" to listOf("Month", "Destination", "Amount", "Saved", "From"),
            "Looks" to listOf("Category or goal", "Icon", "Colour", "Updated"),
            "Paid from" to listOf("Reference No.", "Goal", "Updated"),
            "Bill paid" to listOf("Reference No.", "Bill", "Updated"),
            "Notes" to listOf("Reference No.", "Note", "Updated"),
            "Goal log" to listOf("Goal", "Kind", "Amount", "Date", "Updated"),
        )
        /** Reviewed-column value for a BCA transaction deleted in the app (the row stays so the sync script doesn't re-add it). */
        const val DELETED = "deleted"
        private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        fun now(): String = LocalDateTime.now().format(STAMP)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun call(method: String, url: String, body: JSONObject? = null): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text.take(200))
                throw SheetsException(code, msg)
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    private fun rowsOf(arr: JSONArray?): List<List<String>> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val a = arr.getJSONArray(i)
            (0 until a.length()).map { j -> a.get(j).toString().trim() }
        }
    }

    private fun List<String>.at(i: Int) = getOrElse(i) { "" }

    /** Creates any missing plan tab with its header row; safe to call on every start. */
    suspend fun ensureTabs() = withContext(Dispatchers.IO) {
        val meta = call("GET", "$base?fields=sheets.properties.title")
        val have = meta.optJSONArray("sheets")?.let { s -> (0 until s.length()).map { s.getJSONObject(it).getJSONObject("properties").getString("title") } }.orEmpty()
        val missing = PLAN_TABS.keys.filter { it !in have }
        if (missing.isNotEmpty()) {
            val reqs = JSONArray()
            missing.forEach { reqs.put(JSONObject().put("addSheet", JSONObject().put("properties", JSONObject().put("title", it)))) }
            call("POST", "$base:batchUpdate", JSONObject().put("requests", reqs))
            val data = JSONArray()
            missing.forEach { tab -> data.put(JSONObject().put("range", "'$tab'!A1").put("values", JSONArray().put(JSONArray(PLAN_TABS.getValue(tab))))) }
            call("POST", "$base/values:batchUpdate", JSONObject().put("valueInputOption", "RAW").put("data", data))
        }
        // Position / Removed headers on a Categories tab made by an older version
        if (rowsOf(call("GET", "$base/values/${enc("Categories!C1:D1")}").optJSONArray("values")).isEmpty()) {
            call("PUT", "$base/values/${enc("Categories!C1:D1")}?valueInputOption=RAW",
                JSONObject().put("values", JSONArray().put(JSONArray().put("Position").put("Removed"))))
        }
        // From header on an Allocations tab made by an older version
        if (rowsOf(call("GET", "$base/values/${enc("Allocations!E1")}").optJSONArray("values")).isEmpty()) {
            call("PUT", "$base/values/${enc("Allocations!E1")}?valueInputOption=RAW",
                JSONObject().put("values", JSONArray().put(JSONArray().put("From"))))
        }
        // Reviewed / Location headers on the Transactions tab
        val head = rowsOf(call("GET", "$base/values/${enc("Transactions!G1:H1")}").optJSONArray("values"))
        if (head.isEmpty() || head[0].size < 2) {
            call("PUT", "$base/values/${enc("Transactions!G1:H1")}?valueInputOption=RAW",
                JSONObject().put("values", JSONArray().put(JSONArray().put("Reviewed").put("Location"))))
        }
    }

    /** Transactions, the Summary category list and all plan tabs in one batchGet. */
    suspend fun load(): SheetData = withContext(Dispatchers.IO) {
        val ranges = listOf("Transactions!A2:H", "Summary!A4:A40", "Budgets!A2:C", "Categories!A2:D",
            "Bills!A2:F", "Goals!A2:D", "Debts!A2:B", "Allocations!A2:E", "Transactions!A1:H1")
        val q = ranges.joinToString("&") { "ranges=${enc(it)}" }
        val res = call("GET", "$base/values:batchGet?$q&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=FORMATTED_STRING")
        val vr = res.getJSONArray("valueRanges")
        val r = (0 until vr.length()).map { rowsOf(vr.getJSONObject(it).optJSONArray("values")) }

        // If someone moved or inserted columns in the sheet, reading (and writing by column letter) would go wrong: stop instead
        val head = r[8].firstOrNull().orEmpty()
        if (r[0].isNotEmpty() && !(head.at(0).startsWith("Date", true) && head.at(3).startsWith("Category", true) &&
                head.at(4).startsWith("Amount", true) && head.at(5).startsWith("Ref", true))) {
            throw SheetsException(409, "The Transactions tab's columns were moved. Put them back in this order: Date, Type, Payee, " +
                "Category, Amount, Reference No., Reviewed, Location. The app won't read or write until then.")
        }
        val txs = r[0].mapIndexedNotNull { i, a ->
            val amount = a.at(4).toDoubleOrNull()?.toLong() ?: return@mapIndexedNotNull null // blank or broken rows
            if (a.at(6).equals(DELETED, true)) return@mapIndexedNotNull null                    // deleted in the app
            Tx(i + 2, a.at(0), a.at(1), a.at(2), a.at(3), amount, a.at(5).removePrefix("'"), a.at(6).isNotBlank(), a.at(7))
        }
        val summary = r[1].map { it.at(0) }.takeWhile { it.isNotEmpty() && !it.equals("Total", true) }
        fun num(s: String) = s.toDoubleOrNull()?.toLong() ?: 0L

        val budgets = LinkedHashMap<String, Long>()
        r[2].forEach { if (it.at(0).isNotEmpty()) budgets[it.at(0)] = num(it.at(1)) }
        val bills = LinkedHashMap<String, Bill>()
        r[4].forEach { if (it.at(0).isNotEmpty()) bills[it.at(0)] = Bill(it.at(0), num(it.at(1)), num(it.at(2)).toInt().coerceIn(1, 31), it.at(3).equals("true", true), it.at(5)) }
        val goals = LinkedHashMap<String, Goal>()
        r[5].forEach { if (it.at(0).isNotEmpty()) goals[it.at(0)] = Goal(it.at(0), num(it.at(1)), it.at(2), num(it.at(3))) }
        val debts = LinkedHashMap<String, String>()
        r[6].forEach { if (it.at(0).isNotEmpty()) debts[it.at(0).removePrefix("'")] = it.at(1) }
        // a month review can be saved again; only its latest save counts
        // Categories: the last row for a path says whether it's deleted and where it sits
        val lastCat = LinkedHashMap<String, List<String>>()
        r[3].forEach { if (it.at(0).isNotEmpty()) lastCat[it.at(0)] = it }
        val removed = lastCat.filterValues { it.at(3).equals("removed", true) }.keys
        val order = lastCat.mapNotNull { (p, row) -> row.at(2).toDoubleOrNull()?.toInt()?.let { p to it } }.toMap()
        val allocations = parseAllocations(r[7])
        val budgetLog = r[2].filter { it.at(0).isNotEmpty() }.map { BudgetEntry(it.at(0), num(it.at(1)), parseStamp(it.at(2))) }

        // icons and colours; the tab only exists once the app has written to this sheet, so a missing tab just means defaults
        val looks = LinkedHashMap<String, Look>()
        runCatching { rowsOf(call("GET", "$base/values/${enc("Looks!A2:C")}").optJSONArray("values")) }.getOrNull().orEmpty()
            .forEach { if (it.at(0).isNotEmpty()) looks[it.at(0)] = Look(it.at(1), it.at(2)) }

        // which savings pot paid a transaction (blank goal = back to the monthly budget); missing tab = none yet
        val paidFrom = LinkedHashMap<String, String>()
        runCatching { rowsOf(call("GET", "$base/values/${enc("'Paid from'!A2:B")}").optJSONArray("values")) }.getOrNull().orEmpty()
            .forEach { if (it.at(0).isNotEmpty()) paidFrom[it.at(0).removePrefix("'")] = it.at(1) }
        val livePots = goals.values.filter { it.target > 0 }.map { it.name }.toSet()
        // which Plan bill a payment settles, linked by hand (blank = unlinked again); missing tab = none yet
        val billPaid = LinkedHashMap<String, String>()
        runCatching { rowsOf(call("GET", "$base/values/${enc("'Bill paid'!A2:B")}").optJSONArray("values")) }.getOrNull().orEmpty()
            .forEach { if (it.at(0).isNotEmpty()) billPaid[it.at(0).removePrefix("'")] = it.at(1) }
        // your notes on transactions: the latest line per transaction wins, blank = removed
        val notes = LinkedHashMap<String, String>()
        runCatching { rowsOf(call("GET", "$base/values/${enc("Notes!A2:B")}").optJSONArray("values")) }.getOrNull().orEmpty()
            .forEach { if (it.at(0).isNotEmpty()) notes[it.at(0).removePrefix("'")] = it.at(1) }
        // goal value updates and money added or taken out by hand
        val goalLog = runCatching { rowsOf(call("GET", "$base/values/${enc("'Goal log'!A2:D")}").optJSONArray("values")) }.getOrNull().orEmpty()
            .filter { it.at(0).isNotEmpty() && it.at(1).removePrefix("undo:") in setOf("add", "out", "value") }
            .groupBy({ it.at(0) }) { GoalEntry(it.at(3), it.at(1), num(it.at(2))) }.mapValues { applyUndos(it.value) }

        SheetData(
            txs.map { t -> (paidFrom[t.ref]?.takeIf { it in livePots }?.let { t.copy(fromPot = it) } ?: t).let { x -> billPaid[x.ref]?.let { x.copy(paysBill = it) } ?: x }.let { x -> notes[x.ref]?.let { x.copy(note = it) } ?: x } }, summary,
            PlanData(
                budgets = budgets.filterValues { it > 0 },
                categories = lastCat.keys.filter { it !in removed },
                removed = removed,
                order = order,
                bills = bills.values.filter { it.amount > 0 },
                goals = goals.values.filter { it.target > 0 }.map { it.copy(log = goalLog[it.name].orEmpty()) },
                debts = debts.filterValues { it.isNotEmpty() },
                allocations = allocations,
                budgetLog = budgetLog,
                looks = looks,
            ),
        )
    }

    /** [raw]: store text as typed, so "2027-01" and ISO timestamps aren't turned into the sheet locale's dates. */
    private fun append(tab: String, rows: List<List<Any>>, raw: Boolean = false) {
        val values = JSONArray()
        rows.forEach { values.put(JSONArray(it)) }
        call("POST", "$base/values/${enc("'$tab'!A1")}:append?valueInputOption=${if (raw) "RAW" else "USER_ENTERED"}&insertDataOption=INSERT_ROWS",
            JSONObject().put("values", values))
    }

    /** Row number of a transaction by its reference (rows move when the sync script sorts by date). */
    private fun rowOf(ref: String): Int? {
        val col = rowsOf(call("GET", "$base/values/${enc("Transactions!F2:F")}").optJSONArray("values"))
        val i = col.indexOfFirst { it.at(0).removePrefix("'") == ref }
        return if (i >= 0) i + 2 else null
    }

    private fun batchCells(cells: List<Pair<String, Any>>) {
        if (cells.isEmpty()) return
        val data = JSONArray()
        cells.forEach { (range, v) -> data.put(JSONObject().put("range", range).put("values", JSONArray().put(JSONArray().put(v)))) }
        call("POST", "$base/values:batchUpdate", JSONObject().put("valueInputOption", "RAW").put("data", data))
    }

    /** Writes the category and marks the transaction reviewed (with today's date). */
    suspend fun saveCategory(ref: String, category: String) = withContext(Dispatchers.IO) {
        val row = rowOf(ref) ?: throw SheetsException(404, "That transaction is no longer in the sheet.")
        batchCells(listOf("Transactions!D$row" to category, "Transactions!G$row" to today()))
    }

    suspend fun markReviewed(refs: Set<String>) = withContext(Dispatchers.IO) {
        val col = rowsOf(call("GET", "$base/values/${enc("Transactions!F2:F")}").optJSONArray("values"))
        val rows = col.mapIndexedNotNull { i, r -> if (r.at(0).removePrefix("'") in refs) i + 2 else null }
        rows.chunked(200).forEach { chunk -> batchCells(chunk.map { "Transactions!G$it" to today() }) }
    }

    /** A transaction you typed in (cash, income, a move between wallets). It counts as already reviewed. */
    suspend fun addTransaction(date: String, type: String, payee: String, category: String, amount: Long, note: String): String =
        withContext(Dispatchers.IO) {
            val ref = "M" + System.currentTimeMillis()
            val payeeText = if (note.isBlank()) payee else "$payee · $note"
            append("Transactions", listOf(listOf(date, type, payeeText, category, amount, "'$ref", today(), "")))
            ref
        }

    suspend fun setBudget(path: String, monthly: Long) = withContext(Dispatchers.IO) { append("Budgets", listOf(listOf(path, monthly, now())), raw = true) }
    /** [position] keeps a re-added category where it was. */
    suspend fun addCategory(path: String, position: Int? = null) = withContext(Dispatchers.IO) {
        append("Categories", listOf(listOf<Any>(path, now(), position ?: "", "")))
    }

    /** Changes a transaction's date, payee, amount and category; marks it reviewed. */
    suspend fun updateTransaction(ref: String, date: String, payee: String, amount: Long, category: String) = withContext(Dispatchers.IO) {
        val row = rowOf(ref) ?: throw SheetsException(404, "That transaction is no longer in the sheet.")
        batchCells(listOf("Transactions!A$row" to date, "Transactions!C$row" to payee, "Transactions!D$row" to category,
            "Transactions!E$row" to amount, "Transactions!G$row" to today()))
    }

    /**
     * Deletes a transaction. One you typed in (reference "M…") is removed from the sheet; a BCA one is kept but marked
     * deleted, because the sync script would otherwise copy it back from the email.
     */
    suspend fun deleteTransaction(ref: String) = withContext(Dispatchers.IO) {
        val row = rowOf(ref) ?: return@withContext
        if (ref.startsWith("M")) {
            val meta = call("GET", "$base?fields=sheets.properties")
            val sheets = meta.getJSONArray("sheets")
            val id = (0 until sheets.length()).map { sheets.getJSONObject(it).getJSONObject("properties") }
                .first { it.getString("title") == "Transactions" }.getInt("sheetId")
            val del = JSONObject().put("deleteDimension", JSONObject().put("range", JSONObject().put("sheetId", id)
                .put("dimension", "ROWS").put("startIndex", row - 1).put("endIndex", row)))
            call("POST", "$base:batchUpdate", JSONObject().put("requests", JSONArray().put(del)))
        } else {
            batchCells(listOf("Transactions!D$row" to "", "Transactions!G$row" to DELETED))
        }
    }

    /**
     * Renames a category: the new path (and its subcategories) take the old one's place, budgets and order move across,
     * and transactions and the sync script's rules are pointed at the new name. The old path is marked removed.
     */
    suspend fun renameCategory(old: String, new: String, descendants: List<String>, budgets: Map<String, Long>, order: Map<String, Int>, history: List<BudgetEntry> = emptyList(), newBudget: Long? = null) =
        withContext(Dispatchers.IO) {
            val stamp = now()
            fun moved(p: String) = new + p.removePrefix(old)
            val paths = listOf(old) + descendants
            append("Categories", paths.map { listOf<Any>(moved(it), stamp, order[it] ?: "", "") } + paths.map { listOf<Any>(it, stamp, "", "removed") })
            val b = budgets.filterKeys { it in paths }
            // the budget history moves with its dates, so past periods (and their carry-over) still see it under the new name
            val copies = renamedBudgetRows(history, old, new).map { listOf<Any>(it.path, it.amount, it.updated?.format(STAMP) ?: "") }
            // a budget typed in the same Save goes last, so it wins over the moved one
            val typed = listOfNotNull(newBudget?.let { listOf<Any>(new, it, stamp) })
            if (b.isNotEmpty() || copies.isNotEmpty() || typed.isNotEmpty()) append("Budgets", copies.ifEmpty { b.map { (p, v) -> listOf<Any>(moved(p), v, stamp) } } + b.keys.map { listOf<Any>(it, 0, stamp) } + typed, raw = true)
            fun retag(range: String, col: String) {
                val vals = runCatching { rowsOf(call("GET", "$base/values/${enc(range)}").optJSONArray("values")) }.getOrNull().orEmpty()
                val cells = vals.mapIndexedNotNull { i, r ->
                    val c = r.at(0)
                    if (c == old || c.startsWith("$old/")) "$col${i + 2}" to moved(c) else null
                }
                cells.chunked(400).forEach { batchCells(it) }
            }
            retag("Transactions!D2:D", "Transactions!D")
            retag("Rules!B2:B", "Rules!B")
        }

    /** Saves the order of groups of sibling categories (positions 0, 1, 2 … within each group). */
    suspend fun setOrder(groups: List<List<String>>) = withContext(Dispatchers.IO) {
        val stamp = now()
        append("Categories", groups.flatMap { g -> g.mapIndexed { i, p -> listOf<Any>(p, stamp, i, "") } })
    }

    /**
     * Deletes a category and everything under it: marks them removed, clears their budgets and moves their
     * transactions to the parent (or to Uncategorized, unreviewed, so they come back to Review).
     */
    suspend fun removeCategory(path: String, descendants: List<String>, budgeted: List<String>) = withContext(Dispatchers.IO) {
        val stamp = now()
        append("Categories", (listOf(path) + descendants).map { listOf(it, stamp, "", "removed") })
        if (budgeted.isNotEmpty()) append("Budgets", budgeted.map { listOf(it, 0, stamp) }, raw = true)
        val rows = rowsOf(call("GET", "$base/values/${enc("Transactions!D2:D")}").optJSONArray("values"))
        val cells = rows.flatMapIndexed { i, r ->
            val to = remapAfterRemoval(r.at(0), path) ?: return@flatMapIndexed emptyList()
            val row = i + 2
            listOf("Transactions!D$row" to to) + if (to.isEmpty()) listOf("Transactions!G$row" to "") else emptyList()
        }
        cells.chunked(400).forEach { batchCells(it) }
        // the sync script's payee rules: point them at the new place too, or the deleted category comes back
        val rules = runCatching { rowsOf(call("GET", "$base/values/${enc("Rules!B2:B")}").optJSONArray("values")) }.getOrNull().orEmpty()
        val ruleCells = rules.mapIndexedNotNull { i, r -> remapAfterRemoval(r.at(0), path)?.let { "Rules!B${i + 2}" to it } }
        ruleCells.chunked(400).forEach { batchCells(it) }
    }
    suspend fun saveBill(b: Bill) = withContext(Dispatchers.IO) { append("Bills", listOf(listOf(b.name, b.amount, b.day, b.remind, now(), b.category))) }
    suspend fun saveLook(key: String, look: Look) = withContext(Dispatchers.IO) { append("Looks", listOf(listOf(key, look.icon, look.color, now()))) }
    suspend fun saveGoal(g: Goal) = withContext(Dispatchers.IO) { append("Goals", listOf(listOf(g.name, g.target, g.by, g.base, now()))) }
    suspend fun setPaidFrom(ref: String, goal: String) = withContext(Dispatchers.IO) { append("Paid from", listOf(listOf("'$ref", goal, now()))) }
    suspend fun setNote(ref: String, note: String) = withContext(Dispatchers.IO) { append("Notes", listOf(listOf("'$ref", note, now()))) }
    suspend fun setBillPaid(ref: String, bill: String) = withContext(Dispatchers.IO) { append("Bill paid", listOf(listOf("'$ref", bill, now()))) }
    suspend fun addGoalEntry(goal: String, e: GoalEntry) = withContext(Dispatchers.IO) { append("Goal log", listOf(listOf(goal, e.kind, e.amount, e.day, now()))) }
    suspend fun setDebt(ref: String, status: String) = withContext(Dispatchers.IO) { append("Debts", listOf(listOf("'$ref", status, now()))) }
    /**
     * Teaches the sync script: next time this payee gets this category. The script's first matching rule wins,
     * so the rule goes on top (row 2). The Rules tab belongs to the script; without it, nothing is written.
     */
    suspend fun addRule(keyword: String, category: String) = withContext(Dispatchers.IO) {
        val meta = call("GET", "$base?fields=sheets.properties")
        val sheets = meta.optJSONArray("sheets") ?: return@withContext
        val rules = (0 until sheets.length()).map { sheets.getJSONObject(it).getJSONObject("properties") }
            .firstOrNull { it.getString("title") == "Rules" } ?: return@withContext
        val insert = JSONObject().put("insertDimension", JSONObject()
            .put("range", JSONObject().put("sheetId", rules.getInt("sheetId")).put("dimension", "ROWS").put("startIndex", 1).put("endIndex", 2))
            .put("inheritFromBefore", false))
        call("POST", "$base:batchUpdate", JSONObject().put("requests", JSONArray().put(insert)))
        call("PUT", "$base/values/${enc("Rules!A2:B2")}?valueInputOption=RAW",
            JSONObject().put("values", JSONArray().put(JSONArray().put(keyword.lowercase()).put(category))))
    }

    /** One move between envelopes, pots or Investment; every move row counts (see [parseAllocations]). */
    suspend fun saveMove(m: Allocation) = withContext(Dispatchers.IO) {
        append("Allocations", listOf(listOf<Any>(m.month, m.dest, m.amount, now(), m.from)), raw = true)
    }

    suspend fun saveAllocations(month: String, items: List<Allocation>) = withContext(Dispatchers.IO) {
        val stamp = now()
        // an empty plan still gets one row, so it replaces an earlier save for that month
        val rows = items.ifEmpty { listOf(Allocation(month, "", 0)) }.map { listOf<Any>(month, it.dest, it.amount, stamp) }
        append("Allocations", rows)
    }
}
