package com.zied.zpost.upload

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import com.zied.zpost.R
import com.zied.zpost.ZPostApp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.File

/**
 * Uploads the video to Firebase Storage, then writes the post document.
 * The server takes over from there (one job per platform).
 * Runs as a foreground job so the upload survives leaving the app.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val postId = inputData.getString(KEY_POST_ID) ?: return Result.failure()
        val uid = Firebase.auth.currentUser?.uid ?: return Result.failure()
        val video = videoFile(applicationContext, postId)
        val meta = metaFile(applicationContext, postId)
        if (!video.exists() || !meta.exists()) return Result.failure()

        // Android 12+ refuses a foreground start if the app is already in the background; upload anyway.
        runCatching { setForeground(foregroundInfo(0)) }
        return try {
            val path = "uploads/$uid/$postId.mp4"
            val task = Firebase.storage.reference.child(path).putFile(
                Uri.fromFile(video),
                StorageMetadata.Builder().setContentType("video/mp4").build(),
            )
            val progress = MutableStateFlow(0)
            task.addOnProgressListener { snap ->
                progress.value = (100 * snap.bytesTransferred / maxOf(1L, snap.totalByteCount)).toInt()
            }
            coroutineScope {
                val reporter = launch {
                    progress.collect { pct ->
                        setProgress(workDataOf(KEY_PROGRESS to pct))
                        notificationManager().notify(NOTIFICATION_ID, notification(pct))
                    }
                }
                task.await()
                reporter.cancel()
            }

            val json = JSONObject(meta.readText())
            val doc = hashMapOf<String, Any>(
                "storagePath" to path,
                "caption" to json.getString("caption"),
                "captions" to json.getJSONObject("captions").toMap(),
                "youtubeTitle" to json.optString("youtubeTitle", ""),
                "hashtags" to json.getJSONArray("hashtags").toStringList(),
                "aiGenerated" to json.getBoolean("aiGenerated"),
                "platforms" to json.getJSONArray("platforms").toStringList(),
                "status" to "uploaded",
                "createdAt" to FieldValue.serverTimestamp(),
            )
            Firebase.firestore.document("users/$uid/posts/$postId").set(doc).await()
            video.delete()
            meta.delete()
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure(workDataOf(KEY_ERROR to (e.message ?: "upload failed")))
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(0)

    private fun foregroundInfo(pct: Int): ForegroundInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification(pct), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification(pct))
        }

    private fun notification(pct: Int) =
        NotificationCompat.Builder(applicationContext, ZPostApp.CHANNEL_UPLOADS)
            .setSmallIcon(R.drawable.ic_stat_zpost)
            .setContentTitle("جارٍ رفع الفيديو")
            .setContentText("$pct%")
            .setProgress(100, pct, pct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun notificationManager() =
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val TAG = "upload"
        const val KEY_POST_ID = "postId"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        private const val NOTIFICATION_ID = 4101

        private fun dir(ctx: Context) = File(ctx.cacheDir, "uploads").apply { mkdirs() }
        fun videoFile(ctx: Context, postId: String) = File(dir(ctx), "$postId.mp4")
        fun metaFile(ctx: Context, postId: String) = File(dir(ctx), "$postId.json")

        fun enqueue(ctx: Context, postId: String) {
            val req = OneTimeWorkRequestBuilder<UploadWorker>()
                .setInputData(workDataOf(KEY_POST_ID to postId))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag(TAG)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("upload-$postId", ExistingWorkPolicy.KEEP, req)
        }
    }
}

private fun JSONObject.toMap(): Map<String, String> =
    keys().asSequence().associateWith { getString(it) }

private fun org.json.JSONArray.toStringList(): List<String> =
    (0 until length()).map { getString(it) }
