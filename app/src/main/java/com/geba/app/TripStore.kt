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

    private fun load(): Snapshot {
        val arr = JSONArray(sp.getString("payments", "[]"))
        val list = (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Payment(o.getString("id"), o.getString("name"), o.getDouble("amount"), o.getLong("time"), o.getInt("trip"))
        }
        return Snapshot(sp.getInt("trip", 1), list)
    }

    private fun save(s: Snapshot) {
        val arr = JSONArray()
        s.payments.takeLast(500).forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("amount", it.amount)
                .put("time", it.time).put("trip", it.trip))
        }
        sp.edit().putString("payments", arr.toString()).putInt("trip", s.trip).apply()
    }

    /** false if this transaction was already recorded (duplicate SMS). */
    @Synchronized fun add(p: Parsed): Boolean {
        val s = state.value
        if (s.payments.any { it.id == p.txId }) return false
        val n = s.copy(payments = s.payments + Payment(p.txId, p.name, p.amount, System.currentTimeMillis(), s.trip))
        save(n); state.value = n; return true
    }

    @Synchronized fun newTrip() { val n = state.value.copy(trip = state.value.trip + 1); save(n); state.value = n }
}
