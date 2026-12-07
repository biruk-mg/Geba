package com.geba.app

import android.content.Context
import android.os.SystemClock
import java.util.UUID

/** Access timer. Time is anchored to the server clock so changing the phone clock doesn't help. */
class License(ctx: Context) {
    private val sp = ctx.getSharedPreferences("lic", Context.MODE_PRIVATE)
    val deviceId: String = sp.getString("id", null)
        ?: UUID.randomUUID().toString().also { sp.edit().putString("id", it).apply() }
    val expiresAt get() = sp.getLong("exp", 0)
    val blocked get() = sp.getBoolean("blk", false)
    val blockMsg get() = sp.getString("bmsg", "") ?: ""
    val blockUrl get() = sp.getString("burl", "") ?: ""
    fun setControl(b: Boolean, msg: String, url: String) { sp.edit().putBoolean("blk", b).putString("bmsg", msg).putString("burl", url).apply() }
    var dark: Boolean
        get() = sp.getBoolean("dark", false)
        set(v) { sp.edit().putBoolean("dark", v).apply() }
    var collectorKey: String?
        get() = sp.getString("ckey", null)
        set(v) { sp.edit().apply { if (v == null) remove("ckey") else putString("ckey", v) }.apply() }

    fun sync(serverNow: Long, exp: Long) {
        val e = sp.edit().putLong("exp", exp).putLong("sn", serverNow)
            .putLong("el", SystemClock.elapsedRealtime()).putLong("wall", System.currentTimeMillis())
        if (exp > serverNow) e.putBoolean("locked", false)
        e.apply()
    }

    fun now(): Long {
        val el = SystemClock.elapsedRealtime(); val sn = sp.getLong("sn", 0); val e0 = sp.getLong("el", 0)
        return if (sn > 0 && el >= e0) sn + (el - e0)            // same boot: trust the monotonic clock
        else maxOf(System.currentTimeMillis(), sp.getLong("wall", 0)) // after reboot: never go backwards
    }
    fun expired() = expiresAt > 0 && now() >= expiresAt
    /** Locked = never synced, or expired and the trip was ended, or expired for over 2 hours (grace for a trip in progress). */
    fun locked() = blocked || expiresAt == 0L || (expired() && (sp.getBoolean("locked", false) || now() > expiresAt + 2 * 3600_000))
    fun lockNow() { if (expired()) sp.edit().putBoolean("locked", true).apply() }
    fun hoursLeft() = (expiresAt - now()) / 3600_000
    fun daysLeft() = (expiresAt - now() + 86_399_999) / 86_400_000
    var trial: Boolean
        get() = sp.getBoolean("trial", false)
        set(v) { sp.edit().putBoolean("trial", v).apply() }
}
