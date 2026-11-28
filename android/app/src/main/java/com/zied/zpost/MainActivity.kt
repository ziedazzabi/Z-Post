package com.zied.zpost

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zied.zpost.ui.AppEvent
import com.zied.zpost.ui.MainScreen
import com.zied.zpost.ui.ZPostTheme

class MainActivity : ComponentActivity() {
    private var pendingEvent by mutableStateOf<AppEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            ZPostTheme {
                MainScreen(pendingEvent, onEventHandled = { pendingEvent = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val data = intent.data
        when {
            intent.action == Intent.ACTION_VIEW && data?.scheme == "zpost" -> pendingEvent = AppEvent.OAuthCallback(data)
            intent.action == Intent.ACTION_SEND && intent.type?.startsWith("video/") == true -> {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                }
                uri?.let { pendingEvent = AppEvent.SharedVideo(it) }
            }
            intent.getBooleanExtra("openHistory", false) -> pendingEvent = AppEvent.OpenHistory
        }
    }
}
