package com.geba.app

import android.app.Application

class GebaApp : Application() {
    lateinit var store: TripStore
    lateinit var speaker: Speaker
    lateinit var license: License
    lateinit var goal: Goal
    override fun onCreate() {
        super.onCreate()
        // Save any crash so the app can show it on next start (so the developer can read it)
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { getSharedPreferences("crash", 0).edit().putString("trace", android.util.Log.getStackTraceString(e).take(3000)).commit() } catch (_: Throwable) {}
            old?.uncaughtException(t, e)
        }
        store = TripStore(this)
        speaker = Speaker(this)
        Lang.init(this)
        license = License(this)
        goal = Goal(this)
        ReportWorker.schedule(this)
        if (license.collectorKey != null) PaymentQueue.schedule(this, periodic = true) // resend anything still waiting
    }
}
