package com.localledger.spending.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.localledger.spending.data.Prefs
import com.localledger.spending.data.Tx
import com.localledger.spending.data.rupiah
import com.localledger.spending.data.rupiahShort
import java.time.LocalDate

// ---------- Atomic Habits: every day is a vote for who you're becoming ----------

/** One day of the chain: what went out, and whether it stayed within that day's money. */
data class DayVote(val date: LocalDate, val spent: Long, val kept: Boolean)

/** The last [n] days, oldest first, judged against [allowance] (a day's share of the monthly budgets). */
fun dayVotes(txs: List<Tx>, today: LocalDate, allowance: Long, n: Int = 14): List<DayVote> {
    val by = txs.filter { it.countsInBudget }.groupBy { it.day }.mapValues { (_, v) -> v.sumOf { it.amount } }
    return (n - 1 downTo 0).map { k -> today.minusDays(k.toLong()).let { d -> (by[d.toString()] ?: 0L).let { DayVote(d, it, it <= allowance) } } }
}

/** Days in a row within the day's money, ending today (or yesterday, while today is still going over). */
fun streak(votes: List<DayVote>): Int {
    val v = if (votes.lastOrNull()?.kept == false) votes.dropLast(1) else votes
    return v.reversed().takeWhile { it.kept }.size
}

/** The one line the card says: never miss twice after a day over, the streak when there is one, else today's money. */
fun habitLine(votes: List<DayVote>, allowance: Long): String {
    val today = votes.last(); val yesterday = votes.getOrNull(votes.size - 2)
    val left = allowance - today.spent
    val n = streak(votes)
    return when {
        yesterday != null && !yesterday.kept && today.kept -> "Yesterday went over. Never miss twice: keep today under ${rupiahShort(left)} more."
        !today.kept -> "Today is over your day's money by ${rupiahShort(-left)}. Tomorrow is the one that counts."
        n >= 2 -> "$n days in a row within your day's money. ${rupiahShort(left)} left for today."
        else -> "${rupiahShort(left)} left for today. Each day within it is a vote for who you're becoming."
    }
}

// ---------- Close today: a nightly ritual for someone who likes their money in order ----------

/** Closed days (yyyy-MM-dd) as state, so Home and the streak update the moment you close. Kept in [Prefs]. */
object Closed {
    val days = androidx.compose.runtime.mutableStateListOf<String>()
    fun load(prefs: Prefs) { days.clear(); days += prefs.closedDays }
    fun close(prefs: Prefs, day: LocalDate) { if (day.toString() !in days) { days += day.toString(); prefs.closedDays = days.toSet() } }
}

/** Days closed in a row, ending today, or yesterday while today is still open. */
fun closeStreak(closed: Set<String>, today: LocalDate): Int {
    var d = if (today.toString() in closed) today else today.minusDays(1)
    var n = 0
    while (d.toString() in closed) { n++; d = d.minusDays(1) }
    return n
}

/** Longest run of closed days ever. */
fun bestStreak(closed: Set<String>): Int {
    val days = closed.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSortedSet()
    var best = 0; var run = 0; var prev: LocalDate? = null
    days.forEach { d -> run = if (prev?.plusDays(1) == d) run + 1 else 1; best = maxOf(best, run); prev = d }
    return best
}

/** Budget payments from today and yesterday not yet answered "Worth it?". */
fun unrated(txs: List<Tx>, today: LocalDate, ratings: Map<String, Int>): List<Tx> =
    txs.filter { it.countsInBudget && (it.day == today.toString() || it.day == today.minusDays(1).toString()) && it.ref !in ratings }

/**
 * Home's top card: three checks that put today's money in order (all sorted, all rated, within today's money), then one tap to
 * close the day. The 14 squares are the chain: solid = closed, outline = within the day's money but left open.
 */
@Composable
fun DailyClose(txs: List<Tx>, today: LocalDate, allowance: Long, toReview: Int, prefs: Prefs, onReview: () -> Unit) {
    if (allowance <= 0) return
    val haptics = rememberHaptics()
    val closed = Closed.days.toSet()
    val isClosed = today.toString() in closed
    val votes = dayVotes(txs, today, allowance)
    val spentToday = votes.last().spent
    val toRate = unrated(txs, today, Joy.ratings)
    val checks = listOf(toReview == 0, toRate.isEmpty(), spentToday <= allowance)
    val done = checks.count { it }
    val ready = checks[0] && checks[1]   // staying within today's money can't be fixed tonight, so it makes a perfect day, not a gate
    val streak = closeStreak(closed, today)
    val best = maxOf(bestStreak(closed), streak)
    val monthDays = today.dayOfMonth
    val monthClosed = (0 until monthDays).count { today.minusDays(it.toLong()).toString() in closed }
    var rating by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // identity + the number that grows
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Muted(if (isClosed) "Today is closed" else "Close today", 13)
                Text(if (isClosed) "Ledger in order." else "I keep my money in order.", style = LLType.CardTitle, color = LL.Text)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("$streak", style = LLType.Lead, color = if (streak > 0) LL.Pos else LL.Muted)
                Muted(if (streak == 1) "day closed" else "days closed", 12)
            }
        }
        // the chain
        Row(Modifier.fillMaxWidth().semantics { contentDescription = "Last 14 days: ${votes.count { it.date.toString() in closed }} closed" },
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            votes.forEach { v ->
                val c = v.date.toString() in closed
                Box(Modifier.weight(1f).aspectRatio(1f).clip(LLShape.Tiny).then(when {
                    c && v.kept -> Modifier.background(LL.Pos)
                    c -> Modifier.background(LL.Pos.copy(alpha = .45f))
                    v.date == today -> Modifier.border(1.5.dp, LL.Text2, LLShape.Tiny)
                    else -> Modifier.border(1.dp, LL.Track, LLShape.Tiny)
                }))
            }
        }
        if (!isClosed) {
            // the checklist
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CheckLine(checks[0], if (toReview == 0) "Every payment sorted" else "Sort $toReview payment${if (toReview == 1) "" else "s"}", onClick = if (toReview > 0) onReview else null)
                CheckLine(checks[1], if (toRate.isEmpty()) "Today's spending rated" else "Rate ${toRate.size} payment${if (toRate.size == 1) "" else "s"}: worth it?",
                    onClick = if (toRate.isNotEmpty()) ({ rating = !rating }) else null)
                Reveal(rating && toRate.isNotEmpty()) {
                    Column(Modifier.padding(start = 34.dp, top = 4.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        toRate.take(5).forEach { t -> QuickRate(t) { r -> haptics.tick(); Joy.set(prefs, t.ref, r) } }
                    }
                }
                CheckLine(checks[2], if (checks[2]) "Within today's ${rupiahShort(allowance)} (${rupiahShort(allowance - spentToday)} to spare)"
                    else "Over today's ${rupiahShort(allowance)} by ${rupiahShort(spentToday - allowance)}", miss = !checks[2])
            }
            PrimaryButton(if (ready) (if (done == 3) "Close today: perfect day" else "Close today") else "$done of 3 done",
                { haptics.confirm(); Closed.close(prefs, today) }, Modifier.fillMaxWidth(), enabled = ready)
        } else {
            Text(when {
                streak >= best && streak > 1 -> "New personal best: $streak days. Tomorrow makes it ${streak + 1}."
                streak > 1 -> "$streak days running. ${best - streak} more to beat your best of $best."
                else -> "Day one of a new chain. Close tomorrow to make it two."
            }, style = LLType.Small, color = LL.Text2)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Muted("This month: $monthClosed of $monthDays days closed", 12)
            Spacer1()
            Muted("Best $best", 12)
        }
    }
}

@Composable
private fun CheckLine(ok: Boolean, text: String, onClick: (() -> Unit)? = null, miss: Boolean = false) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(LLShape.Small).then(if (onClick != null) Modifier.tappable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(22.dp).clip(LLShape.Small).then(if (ok) Modifier.background(LL.Pos) else Modifier.border(1.5.dp, if (miss) LL.Amber else LL.Track, LLShape.Small)),
            contentAlignment = Alignment.Center) { if (ok) Glyph(LLIcons.Check, LL.Bg, 14) }
        Text(text, Modifier.weight(1f), style = LLType.Small, color = if (ok) LL.Muted else if (miss) LL.Amber else LL.Text, fontWeight = if (ok) FontWeight.Normal else FontWeight.Medium)
        if (onClick != null) Glyph(LLIcons.ChevronRight, LL.Muted, 16)
    }
}

@Composable
private fun QuickRate(t: Tx, onRate: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row { Text(prettyPayee(t.payee), Modifier.weight(1f), style = LLType.Small, color = LL.Text, maxLines = 1); Text(rupiahShort(t.amount), style = LLType.Small, color = LL.Text2) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(2 to "Loved it", 1 to "Fine", 0 to "Not worth it").forEach { (r, label) ->
                Box(Modifier.weight(1f).heightIn(min = 36.dp).clip(LLShape.Small).border(1.dp, LL.Track, LLShape.Small).tappable { onRate(r) },
                    contentAlignment = Alignment.Center) { Text(label, style = LLType.Caption, color = LL.Text2) }
            }
        }
    }
}

// ---------- The Art of Spending Money: was it worth it? ----------

/** "Worth it?" answers by transaction ref: 2 loved it, 1 fine, 0 not worth it. Kept in [Prefs] on this phone. */
object Joy {
    val ratings = mutableStateMapOf<String, Int>()
    fun load(prefs: Prefs) { ratings.clear(); prefs.joy.forEach { e -> e.substringAfterLast('|').toIntOrNull()?.let { ratings[e.substringBeforeLast('|')] = it } } }
    fun set(prefs: Prefs, ref: String, r: Int?) {
        if (r == null) ratings.remove(ref) else ratings[ref] = r
        prefs.joy = ratings.map { (k, v) -> "$k|$v" }.toSet()
    }
}

/** Joy and regret for period [key], from the payments you rated. Empty until at least 3 are rated. */
fun joyFindings(txs: List<Tx>, ratings: Map<String, Int>, key: String): List<Insight> {
    val rated = txs.filter { it.countsInBudget && it.period == key && it.ref in ratings }
    if (rated.size < 3) return emptyList()
    val out = mutableListOf<Insight>()
    val loved = rated.filter { ratings[it.ref] == 2 }
    val regret = rated.filter { ratings[it.ref] == 0 }
    if (loved.isNotEmpty()) {
        val top = loved.groupBy { it.root.ifBlank { "Uncategorized" } }.maxBy { (_, v) -> v.sumOf { it.amount } }.key
        out += Insight("You loved ${loved.size} of ${rated.size} payments you rated", "Most joy came from $top. Spend there without guilt.", Insight.Kind.Joy)
    }
    if (regret.isNotEmpty()) {
        val top = regret.groupBy { prettyPayee(it.payee) }.maxBy { (_, v) -> v.sumOf { it.amount } }.key
        out += Insight("${rupiahShort(regret.sumOf { it.amount })} went on things that weren't worth it", "Mostly $top. Skipping it frees money for what you love.", Insight.Kind.Regret)
    }
    return out
}

/** Review's "Worth it?" row: three answers, tap again to clear. */
@Composable
fun WorthItRow(rating: Int?, onRate: (Int?) -> Unit) {
    val haptics = rememberHaptics()
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Worth it?", style = LLType.BodyStrong, color = LL.Text)
            Muted("Your answers show where your money brings joy.", 13)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2 to "Loved it", 1 to "Fine", 0 to "Not worth it").forEach { (r, label) ->
                val on = rating == r
                val tint = when (r) { 2 -> LL.Pos; 0 -> LL.Amber; else -> LL.Text }
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(LLShape.Small)
                    .background(if (on) tint.copy(alpha = .18f) else androidx.compose.ui.graphics.Color.Transparent)
                    .border(1.dp, if (on) tint else LL.Track, LLShape.Small)
                    .semantics { selected = on; role = Role.RadioButton }
                    .tappable { haptics.tick(); onRate(if (on) null else r) }, contentAlignment = Alignment.Center) {
                    Text(label, style = LLType.Small, fontWeight = FontWeight.Medium, color = if (on) tint else LL.Text2, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
