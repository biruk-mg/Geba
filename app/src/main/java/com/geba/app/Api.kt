package com.geba.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Api {
    val BASE = Config.BASE
    val SUPPORT = Config.SUPPORT

    /** 0912345678, 912345678, +251912345678 -> 251912345678. Returns null if it is not an Ethiopian mobile number. */
    fun normPhone(s: String): String? {
        val d = s.filter { it.isDigit() }
        val p = when {
            d.length == 10 && (d.startsWith("09") || d.startsWith("07")) -> "251" + d.drop(1)
            d.length == 9 && (d.startsWith("9") || d.startsWith("7")) -> "251$d"
            else -> d
        }
        return if (Regex("^251[79]\\d{8}$").matches(p)) p else null
    }

    /** Wakes the free server. A sleeping server answers after up to a minute. */
    fun ping(): Boolean {
        val c = URL(BASE + "/").openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 70000
        return try { c.responseCode == 200 } finally { c.disconnect() }
    }

    private fun call(method: String, path: String, body: String? = null): JSONObject {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 30000; c.readTimeout = 90000 // free hosting can wake slowly
        if (body != null) {
            c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
        return JSONObject(c.inputStream.bufferedReader().readText())
    }
    private fun post(path: String, body: JSONObject, key: String? = null): Int {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 30000; c.readTimeout = 90000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        if (key != null) c.setRequestProperty("x-key", key)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        return c.responseCode
    }
    /** Returns the HTTP code: 200 ok, 409 this phone already used a trial, 403 blocked / too many phones. */
    fun startTrial(phone: String, androidId: String) = post("/trial", JSONObject().put("phone", phone).put("deviceId", androidId))
    /** [link] is the receipt link from the crew's own payment message (optional). The server never opens it; it only takes the code from it. */
    fun redeem(phone: String, tx: String, link: String? = null) =
        post("/redeem", JSONObject().put("phone", phone).put("tx", TelebirrParser.anyCode(tx)).apply { if (link != null) put("link", link) })
    /** Collector phone only. One attempt; PaymentQueue keeps retrying. */
    fun forwardOnce(key: String, tx: String, amount: Double, name: String) =
        post("/collector/payment", JSONObject().put("tx", tx).put("amount", amount).put("name", name), key)
    fun refInfo(phone: String, id: String) = call("GET", "/ref?p=$phone&d=$id")
    fun refApply(phone: String, id: String, code: String) = post("/ref/apply", JSONObject().put("phone", phone).put("deviceId", id).put("code", code))
    fun refPayout(phone: String, id: String) = post("/ref/payout", JSONObject().put("phone", phone).put("deviceId", id))
    fun myPayments(phone: String, id: String) = call("GET", "/my/payments?p=$phone&d=$id")
    fun latest() = call("GET", "/latest")
    fun status(phone: String, androidId: String, v: Int) = call("GET", "/status?p=$phone&d=$androidId&v=$v")
    fun pay(phone: String, plan: String) =
        call("POST", "/pay", JSONObject().put("phone", phone).put("plan", plan).toString()).getString("url")
}
