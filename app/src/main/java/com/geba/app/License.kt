package com.geba.app

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.util.UUID

/** Access timer. Time is anchored to the server clock so changing the phone clock doesn't help. */
class License(ctx: Context) {
    private val sp = ctx.getSharedPreferences("lic", Context.MODE_PRIVATE)
    /** Android's own phone ID: the same after a reinstall (changes only on factory reset or if the signing key changes). */
    val androidId: String = sp.getString("aid", null) ?: run {
        val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        val id = if (s.isNullOrBlank() || s == "9774d56d682e549c") UUID.randomUUID().toString() else s
        sp.edit().putString("aid", id).apply(); id
    }
    /** The crew's telebirr number (2519xxxxxxxx). Set once the trial starts or is restored. */
    var phone: String?
        get() = sp.getString("phone", null)
        set(v) { sp.edit().apply { if (v == null) remove("phone") else putString("phone", v) }.apply() }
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
    /** Manual payment: while the plans screen is open, SmsReceiver may read the crew's own payment confirmation (code only). */
    fun armPay() { sp.edit().putLong("armAt", System.currentTimeMillis()).apply() }
    fun disarmPay() { sp.edit().remove("armAt").apply() }
    fun payArmed(): Boolean { val t = sp.getLong("armAt", 0); return t > 0 && System.currentTimeMillis() - t < 3_600_000 }
    /** Last 4 digits of YOUR telebirr number (from the server). Used to ignore payments the crew sends to other people. */
    var payLast4: String?
        get() = sp.getString("pay4", null)
        set(v) { sp.edit().apply { if (v == null) remove("pay4") else putString("pay4", v) }.apply() }
    var pendingLink: String?
        get() = sp.getString("plink", null)
        set(v) { sp.edit().apply { if (v == null) remove("plink") else putString("plink", v) }.apply() }
    var pendingTx: String?
        get() { val t = sp.getLong("ptxAt", 0); return if (System.currentTimeMillis() - t < 3_600_000) sp.getString("ptx", null) else null }
        set(v) { sp.edit().apply { if (v == null) { remove("ptx"); remove("ptxAt") } else { putString("ptx", v); putLong("ptxAt", System.currentTimeMillis()) } }.apply() }
    var trial: Boolean
        get() = sp.getBoolean("trial", false)
        set(v) { sp.edit().putBoolean("trial", v).apply() }
}
