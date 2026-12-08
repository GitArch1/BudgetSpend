package com.localledger.spending.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.localledger.spending.MainActivity
import com.localledger.spending.R
import com.localledger.spending.data.GoogleAuth
import com.localledger.spending.data.Prefs
import com.localledger.spending.data.SheetsApi
import com.localledger.spending.data.reviewQueue
import com.localledger.spending.data.rupiah
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Every 15 minutes (Android's minimum for background work): read the sheet, notify about new
 * transactions to review, and remind about bills due in 3 days.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        val id = prefs.sheetId ?: return Result.success()
        if (!prefs.notify) return Result.success() // alerts turned off in Settings
        val auth = GoogleAuth.authorize(applicationContext)
        if (auth.hasResolution()) return Result.success() // needs the user in the app first
        val token = auth.accessToken ?: return Result.retry()
        val data = try { SheetsApi(token, id).load() }
            catch (e: java.io.IOException) { return Result.retry() }
            catch (e: Exception) { return Result.success() } // e.g. moved columns: the app shows why when opened

        val queue = reviewQueue(data.txs)
        val seen = prefs.notifiedRefs
        val refs = queue.map { it.ref }.toSet()
        if (seen == null) {          // first run: don't flood you with old transactions
            prefs.notifiedRefs = refs
        } else {
            val fresh = queue.filter { it.ref !in seen }
            fresh.take(MAX_SINGLE).forEach { t ->
                notify(applicationContext, t.ref.hashCode(), "${rupiah(t.amount)} · ${t.payee}",
                    if (t.category.isBlank()) "Tap to choose a category" else "Suggested: ${t.category.replace("/", " › ")}. Confirm or change it.",
                    confirm = t.category.takeIf { it.isNotBlank() }?.let { t.ref to it })
            }
            if (fresh.size > MAX_SINGLE) notify(applicationContext, SUMMARY_ID, "${fresh.size} new transactions", "Tap to review them", null)
            prefs.notifiedRefs = seen + refs
        }

        // bills: one reminder per bill per month, 3 days before it's due
        val today = LocalDate.now()
        val reminded = prefs.remindedBills.toMutableSet()
        data.plan.bills.filter { it.remind }.forEach { b ->
            val due = today.withDayOfMonth(b.day.coerceAtMost(today.lengthOfMonth())).let { if (it.isBefore(today)) it.plusMonths(1) else it }
            val key = "${b.name}|${due.toString().take(7)}"
            if (!due.isAfter(today.plusDays(3)) && key !in reminded) {
                notify(applicationContext, key.hashCode(), "${b.name} is due ${if (due == today) "today" else "on ${due.dayOfMonth} ${due.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"}", rupiah(b.amount), null)
                reminded += key
            }
        }
        prefs.remindedBills = reminded

        // the nightly cue: from 9 pm, once a day, if today isn't closed yet
        val now = java.time.LocalDateTime.now()
        if (now.hour >= 21 && today.toString() !in prefs.closedDays && prefs.closeReminded != today.toString()) {
            val n = com.localledger.spending.ui.closeStreak(prefs.closedDays, today)
            notify(applicationContext, CLOSE_ID, "Close today's books", if (n > 0) "Sort, rate, close. Keep your $n-day chain going." else "Sort, rate, close. Start a new chain tonight.", null)
            prefs.closeReminded = today.toString()
        }
        return Result.success()
    }

    companion object {
        const val CHANNEL = "new_transactions"
        private const val MAX_SINGLE = 3
        private const val SUMMARY_ID = 1
        private const val CLOSE_ID = 2

        fun createChannel(ctx: Context) {
            val ch = NotificationChannel(CHANNEL, "New transactions and bills", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "A notification for each new BCA payment to review, and bill reminders"
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }

        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        /** [confirm] = (reference, suggested category): adds a Confirm button that saves it without opening the app. */
        fun notify(ctx: Context, id: Int, title: String, text: String, confirm: Pair<String, String>?) {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val b = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
            if (confirm != null) {
                val i = Intent(ctx, ConfirmReceiver::class.java).putExtra("ref", confirm.first).putExtra("category", confirm.second).putExtra("id", id)
                b.addAction(0, "Confirm", PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                val review = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.OPEN_REVIEW, true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                b.addAction(0, "Change", review)
                b.setContentIntent(review)
            }
            NotificationManagerCompat.from(ctx).notify(id, b.build())
        }
    }
}

/** The notification's Confirm button: saves the suggested category to the sheet in the background. */
class ConfirmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ref = intent.getStringExtra("ref") ?: return
        val category = intent.getStringExtra("category") ?: return
        val id = intent.getIntExtra("id", 0)
        val app = context.applicationContext
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val auth = GoogleAuth.authorize(app)
                val token = auth.accessToken
                val sheet = Prefs(app).sheetId
                if (!auth.hasResolution() && token != null && sheet != null) {
                    SheetsApi(token, sheet).saveCategory(ref, category)
                    NotificationManagerCompat.from(app).cancel(id)
                }
            } catch (_: Exception) {
                // leave the notification; you can still confirm it in the app
            } finally {
                done.finish()
            }
        }
    }
}
