package com.geba.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Api {
    const val BASE = "https://geba-server.onrender.com"   // <- put your server address here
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
    fun status(id: String) = call("GET", "/status/$id")
    fun pay(id: String, plan: String) =
        call("POST", "/pay", JSONObject().put("deviceId", id).put("plan", plan).toString()).getString("url")
}
