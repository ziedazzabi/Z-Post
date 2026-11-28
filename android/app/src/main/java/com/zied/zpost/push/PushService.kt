package com.zied.zpost.push

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.zied.zpost.MainActivity
import com.zied.zpost.R
import com.zied.zpost.ZPostApp
import com.zied.zpost.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Receives "published" notifications from the server. */
class PushService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        CoroutineScope(Dispatchers.IO).launch { runCatching { Repo.saveFcmToken(token) } }
    }

    /** Called when the app is in the foreground (in the background, the system shows the notification itself). */
    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra("openHistory", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, ZPostApp.CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_stat_zpost)
            .setContentTitle(n.title)
            .setContentText(n.body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(System.currentTimeMillis().toInt(), notification)
    }
}
