package com.zied.zpost.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Post
import com.zied.zpost.data.Repo
import com.zied.zpost.data.Target
import com.zied.zpost.data.postStatusLabel
import com.zied.zpost.data.targetStatusLabel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HistoryScreen(uid: String, posts: List<Post>, showMessage: (String) -> Unit) {
    if (posts.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("لا توجد منشورات بعد", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(posts, key = { it.id }) { PostCard(uid, it, showMessage) }
    }
}

@Composable
private fun PostCard(uid: String, post: Post, showMessage: (String) -> Unit) {
    val targets by remember(post.id) { Repo.targetsFlow(uid, post.id) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val date = remember(post.createdAt) {
        post.createdAt?.let { SimpleDateFormat("d MMM yyyy · HH:mm", Locale("ar")).format(it) } ?: "الآن"
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        post.caption.lineSequence().firstOrNull { it.isNotBlank() } ?: "بدون وصف",
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text("$date · ${postStatusLabel(post.status)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    scope.launch { runCatching { Repo.deletePost(uid, post.id) }.onFailure { showMessage("تعذّر الحذف") } }
                }) { Icon(Icons.Filled.Delete, contentDescription = "حذف من السجل") }
            }
            Spacer(Modifier.padding(4.dp))
            targets.forEach { t -> TargetRow(t, onOpen = {
                t.url?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
            }, onRetry = {
                scope.launch {
                    runCatching { Repo.retry(uid, post.id, t.platform) }
                        .onSuccess { showMessage("أُعيدت المحاولة على ${PlatformInfo.of(t.platform)?.label}") }
                        .onFailure { showMessage("تعذّرت إعادة المحاولة") }
                }
            }) }
        }
    }
}

@Composable
private fun TargetRow(t: Target, onOpen: () -> Unit, onRetry: () -> Unit) {
    val p = PlatformInfo.of(t.platform)
    val statusColor = when (t.status) {
        "published" -> Color(0xFF22C55E)
        "draft" -> Color(0xFFF59E0B)
        "failed" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(p?.color ?: Color.Gray))
            Spacer(Modifier.width(8.dp))
            Text(p?.label ?: t.platform, modifier = Modifier.weight(1f))
            AssistChip(onClick = {}, label = { Text(targetStatusLabel(t.status), color = statusColor) })
            if (t.url != null) TextButton(onClick = onOpen) { Text("فتح") }
            if (t.status == "failed") IconButton(onClick = onRetry) {
                Icon(Icons.Filled.Refresh, contentDescription = "إعادة المحاولة")
            }
        }
        (t.error ?: t.note)?.let {
            Text(
                it, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis,
                color = if (t.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 18.dp),
            )
        }
    }
}
