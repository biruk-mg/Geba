package com.geba.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Payment(val id: String, val name: String, val amount: Double, val time: Long, val trip: Int)
data class Snapshot(val trip: Int, val payments: List<Payment>)

class TripStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("geba", Context.MODE_PRIVATE)
    val state = MutableStateFlow(load())
    private val days: MutableMap<String, DayAgg> = loadDays(state.value)

    private fun load(): Snapshot {
        val arr = JSONArray(sp.getString("payments", "[]"))
        val list = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Payment(o.getString("id"), o.getString("name"), o.getDouble("amount"), o.getLong("time"), o.getInt("trip"))
        }
        return Snapshot(sp.getInt("trip", 1), list)
    }

    /** Day totals are kept for a year, so weekly and monthly reports and the equb ring never lose old days. */
    private fun loadDays(s: Snapshot): MutableMap<String, DayAgg> {
        val out = HashMap<String, DayAgg>()
        val raw = sp.getString("days", null)
        if (raw != null) {
            val o = JSONObject(raw)
            for (k in o.keys()) { val d = o.getJSONObject(k); out[k] = DayAgg(d.getDouble("t"), d.getInt("s"), d.getInt("r"), d.getInt("l")) }
        } else { // first start of this version: build the days from the payments already saved
            for (p in s.payments) out[Stats.dayKey(p.time)] = Stats.add(out[Stats.dayKey(p.time)], p.amount, p.trip)
        }
        return out
    }

    private fun save(s: Snapshot) {
        val arr = JSONArray()
        s.payments.takeLast(1500).forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("amount", it.amount)
                .put("time", it.time).put("trip", it.trip))
        }
        val o = JSONObject()
        days.keys.sortedDescending().take(400).forEach { k ->
            val d = days[k]!!
            o.put(k, JSONObject().put("t", d.total).put("s", d.seats).put("r", d.trips).put("l", d.lastTrip))
        }
        sp.edit().putString("payments", arr.toString()).putString("days", o.toString()).putInt("trip", s.trip).apply()
    }

    @Synchronized fun days(): Map<String, DayAgg> = HashMap(days)

    /** false if this transaction was already recorded (duplicate SMS). */
    @Synchronized fun add(p: Parsed): Boolean {
        val s = state.value
        if (s.payments.any { it.id == p.txId }) return false
        val now = System.currentTimeMillis()
        val key = Stats.dayKey(now)
        days[key] = Stats.add(days[key], p.amount, s.trip)
        val n = s.copy(payments = s.payments + Payment(p.txId, p.name, p.amount, now, s.trip))
        save(n); state.value = n; return true
    }

    @Synchronized fun newTrip() { val n = state.value.copy(trip = state.value.trip + 1); save(n); state.value = n }
}
