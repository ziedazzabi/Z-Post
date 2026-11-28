package com.zied.zpost.work

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.zied.zpost.MainActivity
import com.zied.zpost.R
import com.zied.zpost.ZPostApp
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.TargetState
import com.zied.zpost.platforms.Auth
import com.zied.zpost.platforms.PublishJob
import com.zied.zpost.platforms.composeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Publishes one post to the given platforms, one after another, straight from the phone.
 * Runs as a foreground job so it keeps going when the app is closed.
 */
class PublishWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val postId = inputData.getString(KEY_POST) ?: return@withContext Result.failure()
        val platforms = inputData.getStringArray(KEY_PLATFORMS)?.toList() ?: emptyList()
        val post = Store.post(postId) ?: return@withContext Result.failure()
        val video = File(post.videoPath)

        runCatching { setForeground(foregroundInfo("جارٍ التحضير…")) }

        for (id in platforms) {
            val info = PlatformInfo.of(id) ?: continue
            Store.updateTarget(postId, id, TargetState("processing"))
            setProgress(workDataOf(KEY_STAGE to info.label))
            notifier().notify(PROGRESS_ID, progressNotification("النشر على ${info.label}…"))
            try {
                if (!video.exists()) throw Exception("ملف الفيديو لم يعد موجوداً على الهاتف")
                val token = Auth.validToken(id)
                val result = Auth.apis.getValue(id).publish(PublishJob(post, composeText(post, info), video, token))
                Store.updateTarget(postId, id, TargetState(result.status, result.url, result.note))
            } catch (e: Exception) {
                Store.updateTarget(postId, id, TargetState("failed", error = (e.message ?: e.toString()).take(500)))
            }
        }

        val done = Store.post(postId)
        if (done != null) {
            val total = done.targets.size
            val ok = done.targets.values.count { it.status == "published" || it.status == "draft" }
            val title = when (done.status) {
                "done" -> "تم النشر ✅"
                "partial" -> "نُشر جزئياً ⚠️"
                else -> "فشل النشر ❌"
            }
            notifier().notify(postId.hashCode(), resultNotification(title, "نُشر على $ok من $total منصات"))
            // Keep the video while any platform still needs a retry.
            if (done.status == "done") video.delete()
        }
        Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo("جارٍ النشر…")

    private fun foregroundInfo(text: String): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_ID, progressNotification(text), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_ID, progressNotification(text))
        }

    private fun progressNotification(text: String) =
        NotificationCompat.Builder(applicationContext, ZPostApp.CHANNEL_UPLOADS)
            .setSmallIcon(R.drawable.ic_stat_zpost)
            .setContentTitle("Z-Post")
            .setContentText(text)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun resultNotification(title: String, text: String) =
        NotificationCompat.Builder(applicationContext, ZPostApp.CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_stat_zpost)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    applicationContext, 0,
                    Intent(applicationContext, MainActivity::class.java).putExtra("openHistory", true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

    private fun notifier() = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val TAG = "publish"
        const val KEY_POST = "postId"
        const val KEY_PLATFORMS = "platforms"
        const val KEY_STAGE = "stage"
        private const val PROGRESS_ID = 4101

        fun enqueue(ctx: Context, postId: String, platforms: List<String>) {
            val req = OneTimeWorkRequestBuilder<PublishWorker>()
                .setInputData(workDataOf(KEY_POST to postId, KEY_PLATFORMS to platforms.toTypedArray()))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(TAG)
                .build()
            WorkManager.getInstance(ctx)
                .enqueueUniqueWork("publish-$postId-${platforms.joinToString("-")}", ExistingWorkPolicy.KEEP, req)
        }
    }
}
