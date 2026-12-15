package com.geba.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** The short messages shown by the floating bubble and in the weekly and monthly notifications. */
object Chat {
    private fun line(label: String, s: Sum): String =
        label + ": " + s.trips + t(" ጉዞ", " trips") + " · " + s.seats + t(" ተሳፋሪ", " passengers") + " · " + Stats.money(s.total) + " " + cur()

    fun periodSum(app: GebaApp, period: String, now: Long = System.currentTimeMillis()): Sum {
        val s = Stats.periodStart(period, app.goal.weekStart, now)
        return Stats.sum(app.store.days(), s, Stats.periodEnd(period, s))
    }

    fun equbLine(app: GebaApp): String? {
        val e = Equb.state(app.store, app.goal) ?: return null
        val pct = (e.progress * 100).toInt()
        return t("ዕቁብ", "Equb") + ": " + Stats.money(e.sum) + " / " + Stats.money(e.target.toDouble()) + " " + cur() + " (" + pct + "%) · " +
            (if (e.done) t("ተሞልቷል ✓", "complete ✓") else t("ቀሪ ", "") + Stats.money(e.left) + " " + cur() + t("", " to go") + " · " + e.daysLeft + t(" ቀን ቀርቷል", " days left"))
    }

    fun lines(app: GebaApp): List<String> = listOfNotNull(
        line(t("ዛሬ", "Today"), periodSum(app, "day")),
        line(t("በዚህ ሳምንት", "This week"), periodSum(app, "week")),
        line(t("በዚህ ወር", "This month"), periodSum(app, "month")),
        equbLine(app))
}

/** Posts the weekly report on the last day of the week and the monthly report on the last day of the month, in the evening. */
class ReportWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val app = applicationContext as GebaApp
        if (!app.goal.notify || app.license.phone == null) return Result.success()
        val now = System.currentTimeMillis()
        if (Stats.daysLeft("week", app.goal.weekStart, now) == 1)
            post(101, t("ሳምንታዊ ሪፖርት", "Weekly report"), listOfNotNull(Chat.lines(app)[1], Chat.equbLine(app)).joinToString("\n"))
        if (Stats.daysLeft("month", app.goal.weekStart, now) == 1)
            post(102, t("ወርሃዊ ሪፖርት", "Monthly report"), Chat.lines(app)[2])
        return Result.success()
    }

    private fun post(id: Int, title: String, body: String) {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("reports", "Reports", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, "reports") else Notification.Builder(ctx)
        runCatching {
            nm.notify(id, b.setContentTitle(title).setContentText(body.lineSequence().first()).setStyle(Notification.BigTextStyle().bigText(body))
                .setSmallIcon(android.R.drawable.stat_notify_chat).setContentIntent(open).setAutoCancel(true).build())
        }
    }

    companion object {
        fun schedule(ctx: Context) {
            val c = Calendar.getInstance().also { it.set(Calendar.HOUR_OF_DAY, 20); it.set(Calendar.MINUTE, 0); it.set(Calendar.SECOND, 0) }
            if (c.timeInMillis < System.currentTimeMillis()) c.add(Calendar.DAY_OF_MONTH, 1)
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("geba-report", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ReportWorker>(24, TimeUnit.HOURS).setInitialDelay(c.timeInMillis - System.currentTimeMillis(), TimeUnit.MILLISECONDS).build())
        }
    }
}
