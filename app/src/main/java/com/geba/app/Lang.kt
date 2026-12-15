package com.geba.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App language: Amharic (default) or English. Changing it redraws every screen and switches the voice. */
object Lang {
    var am by mutableStateOf(true)
    private var ctx: Context? = null
    fun init(c: Context) { ctx = c.applicationContext; am = c.applicationContext.getSharedPreferences("geba", 0).getBoolean("am", true) }
    fun set(v: Boolean) { am = v; ctx?.getSharedPreferences("geba", 0)?.edit()?.putBoolean("am", v)?.apply() }
}

/** t("አማርኛ", "English") returns the text for the chosen language. */
fun t(am: String, en: String): String = if (Lang.am) am else en
fun cur(): String = t("ብር", "birr")
