package com.geba.app

import android.content.Context
import java.util.Calendar

/** The crew's goal, for example a weekly equb of 5,000 birr. Payments fill the ring. Also the bubble and report settings. */
class Goal(ctx: Context) {
    private val sp = ctx.getSharedPreferences("goal", Context.MODE_PRIVATE)
    var amount: Long get() = sp.getLong("amount", 0); set(v) { sp.edit().putLong("amount", v).apply() }
    var period: String get() = sp.getString("period", "week") ?: "week"; set(v) { sp.edit().putString("period", v).apply() }
    var weekStart: Int get() = sp.getInt("ws", Calendar.MONDAY); set(v) { sp.edit().putInt("ws", v).apply() }
    var doneKey: String? get() = sp.getString("done", null); set(v) { sp.edit().putString("done", v).apply() }
    var bubble: Boolean get() = sp.getBoolean("bubble", false); set(v) { sp.edit().putBoolean("bubble", v).apply() }
    var notify: Boolean get() = sp.getBoolean("notify", true); set(v) { sp.edit().putBoolean("notify", v).apply() }
    val enabled: Boolean get() = amount > 0
}

data class EqubState(val target: Long, val sum: Double, val progress: Float, val left: Double, val daysLeft: Int, val done: Boolean, val key: String)

object Equb {
    fun state(store: TripStore, g: Goal, now: Long = System.currentTimeMillis()): EqubState? {
        if (!g.enabled) return null
        val s = Stats.periodStart(g.period, g.weekStart, now)
        val e = Stats.periodEnd(g.period, s)
        val sum = Stats.sum(store.days(), s, e).total
        return EqubState(g.amount, sum, Stats.progress(sum, g.amount), maxOf(0.0, g.amount - sum),
            Stats.daysLeft(g.period, g.weekStart, now), sum >= g.amount, g.period + Stats.dayKey(s))
    }

    /** Says "your equb is complete" once per period, right after the payment that filled it. */
    fun announceIfDone(app: GebaApp) {
        val e = state(app.store, app.goal) ?: return
        if (!e.done || app.goal.doneKey == e.key) return
        app.goal.doneKey = e.key
        app.speaker.speakLocalized("ዕቁብዎ ተሞልቷል! እንኳን ደስ አለዎት", "Your equb is complete! Congratulations")
    }

    fun periodName(p: String) = when (p) { "day" -> t("ዕለታዊ", "daily"); "month" -> t("ወርሃዊ", "monthly"); else -> t("ሳምንታዊ", "weekly") }
}
