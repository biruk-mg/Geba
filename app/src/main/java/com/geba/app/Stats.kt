package com.geba.app

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** One day of money, kept for a year so weekly and monthly reports do not depend on the last few payments. */
data class DayAgg(val total: Double, val seats: Int, val trips: Int, val lastTrip: Int)

data class Sum(val total: Double, val seats: Int, val trips: Int, val activeDays: Int, val bestDay: Double)

object Stats {
    private fun cal(t: Long, tz: TimeZone): Calendar = Calendar.getInstance(tz).also { it.timeInMillis = t }

    fun dayKey(t: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val c = cal(t, tz)
        return "%04d%02d%02d".format(Locale.US, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun startOfDay(t: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = cal(t, tz)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** First moment of the period that contains [now]. period = "day", "week" or "month". weekStart = Calendar.MONDAY etc. */
    fun periodStart(period: String, weekStart: Int, now: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = cal(startOfDay(now, tz), tz)
        when (period) {
            "week" -> { val back = (c.get(Calendar.DAY_OF_WEEK) - weekStart + 7) % 7; c.add(Calendar.DAY_OF_MONTH, -back) }
            "month" -> c.set(Calendar.DAY_OF_MONTH, 1)
        }
        return c.timeInMillis
    }

    /** First moment AFTER the period. */
    fun periodEnd(period: String, start: Long, tz: TimeZone = TimeZone.getDefault()): Long {
        val c = cal(start, tz)
        when (period) { "week" -> c.add(Calendar.DAY_OF_MONTH, 7); "month" -> c.add(Calendar.MONTH, 1); else -> c.add(Calendar.DAY_OF_MONTH, 1) }
        return c.timeInMillis
    }

    fun daysIn(start: Long, end: Long, tz: TimeZone = TimeZone.getDefault()): Int {
        var n = 0; val c = cal(start, tz)
        while (c.timeInMillis < end) { n++; c.add(Calendar.DAY_OF_MONTH, 1) }
        return n
    }

    /** Whole days left in the period, counting today. */
    fun daysLeft(period: String, weekStart: Int, now: Long, tz: TimeZone = TimeZone.getDefault()): Int {
        val s = periodStart(period, weekStart, now, tz)
        return daysIn(startOfDay(now, tz), periodEnd(period, s, tz), tz)
    }

    fun sum(days: Map<String, DayAgg>, from: Long, to: Long, tz: TimeZone = TimeZone.getDefault()): Sum {
        var total = 0.0; var seats = 0; var trips = 0; var active = 0; var best = 0.0
        val c = cal(from, tz)
        while (c.timeInMillis < to) {
            val d = days[dayKey(c.timeInMillis, tz)]
            if (d != null) { total += d.total; seats += d.seats; trips += d.trips; if (d.total > 0) active++; if (d.total > best) best = d.total }
            c.add(Calendar.DAY_OF_MONTH, 1)
        }
        return Sum(total, seats, trips, active, best)
    }

    /** Totals for each day from [start] up to [end] (for the bar chart). */
    fun series(days: Map<String, DayAgg>, start: Long, end: Long, tz: TimeZone = TimeZone.getDefault()): List<Double> {
        val out = ArrayList<Double>(); val c = cal(start, tz)
        while (c.timeInMillis < end) { out.add(days[dayKey(c.timeInMillis, tz)]?.total ?: 0.0); c.add(Calendar.DAY_OF_MONTH, 1) }
        return out
    }

    fun add(old: DayAgg?, amount: Double, trip: Int): DayAgg =
        if (old == null) DayAgg(amount, 1, 1, trip)
        else DayAgg(old.total + amount, old.seats + 1, if (trip != old.lastTrip) old.trips + 1 else old.trips, trip)

    /** 0.0 .. 1.0 */
    fun progress(sum: Double, goal: Long): Float = if (goal <= 0) 0f else (sum / goal).coerceIn(0.0, 1.0).toFloat()

    fun money(d: Double): String = if (d % 1.0 == 0.0) "%,d".format(Locale.US, d.toLong()) else "%,.2f".format(Locale.US, d)
}
