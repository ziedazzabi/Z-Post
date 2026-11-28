package com.zied.zpost.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zied.zpost.data.Store
import com.zied.zpost.platforms.Auth
import kotlinx.coroutines.launch

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("نشر", Icons.Filled.Add),
    Tab("السجل", Icons.AutoMirrored.Filled.List),
    Tab("الحسابات", Icons.Filled.Person),
    Tab("الإعدادات", Icons.Filled.Settings),
)

/** Events from outside the screen: sign-in return, a shared video, a notification tap. */
sealed interface AppEvent {
    data class OAuthCallback(val uri: Uri) : AppEvent
    data class SharedVideo(val uri: Uri) : AppEvent
    data object OpenHistory : AppEvent
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(event: AppEvent?, onEventHandled: () -> Unit) {
    val composeVm: ComposeViewModel = viewModel()
    val accounts by Store.tokens.collectAsState()
    val posts by Store.posts.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val show: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(event) {
        when (event) {
            is AppEvent.OAuthCallback -> {
                tab = 2
                runCatching { Auth.complete(event.uri) }
                    .onSuccess { (p, t) -> show("تم ربط ${p.label}: ${t.name}") }
                    .onFailure { show("تعذّر الربط: ${it.message}") }
            }
            is AppEvent.SharedVideo -> { tab = 0; composeVm.onVideoPicked(event.uri) }
            AppEvent.OpenHistory -> tab = 1
            null -> return@LaunchedEffect
        }
        onEventHandled()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Z-Post · ${tabs[tab].title}", fontWeight = FontWeight.Bold) }) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Icon(t.icon, contentDescription = t.title) },
                        label = { Text(t.title) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> ComposeScreen(composeVm, accounts, show)
                1 -> HistoryScreen(posts, show)
                2 -> AccountsScreen(accounts, show, openSettings = { tab = 3 })
                else -> SettingsScreen(show)
            }
        }
    }
}
