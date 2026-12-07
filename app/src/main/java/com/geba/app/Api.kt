package com.geba.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Api {
    const val BASE = "https://YOUR-SERVER.onrender.com"   // <- put your server address here
    const val SUPPORT = "+251900000000"                     // <- your support phone number

    private fun call(method: String, path: String, body: String? = null): JSONObject {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 15000; c.readTimeout = 60000 // free hosting can wake slowly
        if (body != null) {
            c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
        return JSONObject(c.inputStream.bufferedReader().readText())
    }
    private fun post(path: String, body: JSONObject, key: String? = null): Int {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 15000; c.readTimeout = 60000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        if (key != null) c.setRequestProperty("x-key", key)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        return c.responseCode
    }
    fun startTrial(id: String) = post("/trial", JSONObject().put("deviceId", id))
    fun redeem(id: String, tx: String) = post("/redeem", JSONObject().put("deviceId", id).put("tx", tx))
    /** Collector phone only: send a received payment to the server (retries 3 times). */
    fun forward(key: String, p: Parsed) {
        repeat(3) {
            val ok = runCatching { post("/collector/payment", JSONObject().put("tx", p.txId).put("amount", p.amount).put("name", p.name), key) }.getOrNull()
            if (ok == 200) return
            Thread.sleep(3000)
        }
    }
    fun status(id: String, v: Int) = call("GET", "/status/$id?v=$v")
    fun pay(id: String, plan: String) =
        call("POST", "/pay", JSONObject().put("deviceId", id).put("plan", plan).toString()).getString("url")
}
