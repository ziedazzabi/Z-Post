package com.zied.zpost

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.zied.zpost.data.Store

class ZPostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_UPLOADS, "النشر الجاري", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_RESULTS, "نتائج النشر", NotificationManager.IMPORTANCE_DEFAULT))
    }

    companion object {
        const val CHANNEL_UPLOADS = "uploads"
        const val CHANNEL_RESULTS = "results"
    }
}
