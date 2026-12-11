package com.geba.app

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Collector phone: each payment is saved on the phone first, then sent whenever the server answers.
 *  Nothing is lost if the server is asleep or the phone has no data at that moment. */
object PaymentQueue {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("pq", Context.MODE_PRIVATE)

    @Synchronized fun add(ctx: Context, p: Parsed) {
        val arr = JSONArray(sp(ctx).getString("q", "[]"))
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("tx") == p.txId) return
        arr.put(JSONObject().put("tx", p.txId).put("amount", p.amount).put("name", p.name))
        sp(ctx).edit().putString("q", arr.toString()).commit()
    }

    @Synchronized private fun items(ctx: Context): List<JSONObject> {
        val arr = JSONArray(sp(ctx).getString("q", "[]"))
        return (0 until arr.length()).map { arr.getJSONObject(it) }
    }

    @Synchronized private fun remove(ctx: Context, tx: String) {
        val arr = JSONArray(sp(ctx).getString("q", "[]"))
        val keep = JSONArray()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("tx") != tx) keep.put(arr.getJSONObject(i))
        sp(ctx).edit().putString("q", keep.toString()).commit()
    }

    fun pending(ctx: Context): Int = items(ctx).size

    /** Sends everything in the queue. Returns true when the queue is empty. */
    fun flush(ctx: Context, key: String): Boolean {
        for (o in items(ctx)) {
            val tx = o.getString("tx")
            val code = runCatching { Api.forwardOnce(key, tx, o.getDouble("amount"), o.optString("name")) }.getOrNull()
            if (code == 200 || code == 400) remove(ctx, tx) else return false // 400 = server says it is invalid: drop it
        }
        return true
    }

    fun schedule(ctx: Context, periodic: Boolean = false) {
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniqueWork("geba-flush", ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<FlushWorker>().setConstraints(net)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
        if (periodic) wm.enqueueUniquePeriodicWork("geba-flush-periodic", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FlushWorker>(15, TimeUnit.MINUTES).setConstraints(net).build())
    }
}

class FlushWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val key = (applicationContext as GebaApp).license.collectorKey ?: return Result.success()
        return if (PaymentQueue.flush(applicationContext, key)) Result.success() else Result.retry()
    }
}
