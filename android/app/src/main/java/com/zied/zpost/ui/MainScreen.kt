package com.zied.zpost.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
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
import com.google.firebase.auth.FirebaseUser
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Repo
import kotlinx.coroutines.launch

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("نشر", Icons.Filled.Add),
    Tab("السجل", Icons.AutoMirrored.Filled.List),
    Tab("الحسابات", Icons.Filled.Person),
    Tab("الإحصائيات", Icons.Filled.Star),
)

/** Events coming from outside the screen (sign-in return, shared video, notification tap). */
sealed interface AppEvent {
    data class Connected(val platform: String, val ok: Boolean, val msg: String) : AppEvent
    data class SharedVideo(val uri: android.net.Uri) : AppEvent
    data object OpenHistory : AppEvent
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(user: FirebaseUser, event: AppEvent?, onEventHandled: () -> Unit) {
    val uid = user.uid
    val composeVm: ComposeViewModel = viewModel()
    val accounts by remember(uid) { Repo.accountsFlow(uid) }.collectAsState(initial = emptyMap())
    val posts by remember(uid) { Repo.postsFlow(uid) }.collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val show: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(uid) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        runCatching { Repo.saveFcmToken() }
    }

    LaunchedEffect(event) {
        when (event) {
            is AppEvent.Connected -> {
                tab = 2
                val label = PlatformInfo.of(event.platform)?.label ?: ""
                show(if (event.ok) "تم ربط $label: ${event.msg}" else "تعذّر ربط $label ${event.msg}")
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
        val m = Modifier.padding(padding)
        androidx.compose.foundation.layout.Box(m) {
            when (tab) {
                0 -> ComposeScreen(composeVm, accounts, show)
                1 -> HistoryScreen(uid, posts, show)
                2 -> AccountsScreen(accounts, user.email, show)
                else -> StatsScreen(posts)
            }
        }
    }
}
