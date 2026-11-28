package com.zied.zpost

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class ZPostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPLOADS, "رفع الفيديو", NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULTS, "نتائج النشر", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    companion object {
        const val CHANNEL_UPLOADS = "uploads"
        const val CHANNEL_RESULTS = "results"
    }
}
