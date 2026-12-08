package com.localledger.spending.data

import android.content.Context

/** Small settings kept on the phone. Transaction data itself lives only in the Google Sheet. */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("localledger", Context.MODE_PRIVATE)

    var sheetId: String?
        get() = p.getString("sheetId", null)
        set(v) = p.edit().putString("sheetId", v).apply()

    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) = p.edit().putBoolean("onboarded", v).apply()

    var lockEnabled: Boolean
        get() = p.getBoolean("lock", false)
        set(v) = p.edit().putBoolean("lock", v).apply()

    /** New-transaction alerts and bill reminders from the background check. */
    var notify: Boolean
        get() = p.getBoolean("notify", true)
        set(v) = p.edit().putBoolean("notify", v).apply()

    /** Forgets the sheet and setup on this phone (the sheet itself is untouched). */
    fun signOut() = p.edit().remove("sheetId").remove("onboarded").remove("notified").remove("reminded").apply()

    /** True once a Review card has been swiped, so the swipe hint stops showing. */
    var reviewSwipeLearned: Boolean
        get() = p.getBoolean("reviewSwipeLearned", false)
        set(v) = p.edit().putBoolean("reviewSwipeLearned", v).apply()

    var hideAmounts: Boolean
        get() = p.getBoolean("hideAmounts", false)
        set(v) = p.edit().putBoolean("hideAmounts", v).apply()

    /** References already notified about, so each payment alerts once. null = never synced. */
    var notifiedRefs: Set<String>?
        get() = p.getStringSet("notified", null)
        set(v) = p.edit().putStringSet("notified", v).apply()

    /** "Goal name|step" for the 25% step each goal had reached when Home last looked; null = never looked. */
    var goalSteps: Set<String>?
        get() = p.getStringSet("goalSteps", null)
        set(v) = p.edit().putStringSet("goalSteps", v).apply()

    /** "Bill name|2026-12" keys already reminded about. */
    var remindedBills: Set<String>
        get() = p.getStringSet("reminded", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("reminded", v).apply()

    /** "Worth it?" answers from Review, as "ref|rating" (2 loved it, 1 fine, 0 not worth it). A personal reflection kept on this phone, not transaction data. */
    /** Days you closed with the nightly "Close today" ritual, as yyyy-MM-dd. */
    var closedDays: Set<String>
        get() = p.getStringSet("closedDays", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("closedDays", v).apply()
    /** The day the 9 pm "close today" reminder last went out, so it goes once a day. */
    var closeReminded: String
        get() = p.getString("closeReminded", "") ?: ""
        set(v) = p.edit().putString("closeReminded", v).apply()

    var joy: Set<String>
        get() = p.getStringSet("joy", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("joy", v).apply()
}
