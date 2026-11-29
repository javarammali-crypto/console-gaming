package com.consolegaming.admin

import android.app.Application
import com.consolegaming.admin.notify.Alerts

class AdminApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Alerts.createChannel(this)
        Alerts.schedule(this)
    }
}
