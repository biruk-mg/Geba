package com.geba.app

import android.app.Application

class GebaApp : Application() {
    lateinit var store: TripStore
    lateinit var speaker: Speaker
    lateinit var license: License
    override fun onCreate() {
        super.onCreate()
        store = TripStore(this)
        speaker = Speaker(this)
        license = License(this)
    }
}
