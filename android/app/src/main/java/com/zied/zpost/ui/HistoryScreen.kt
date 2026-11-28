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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zied.zpost.data.LocalPost
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.TargetState
import com.zied.zpost.data.postStatusLabel
import com.zied.zpost.data.targetStatusLabel
import com.zied.zpost.work.PublishWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(posts: List<LocalPost>, showMessage: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("منشورات", posts.size.toString(), Modifier.weight(1f))
                StatTile("على كل المنصات", posts.count { it.status == "done" }.toString(), Modifier.weight(1f))
                StatTile("تحتاج متابعة", posts.count { it.status == "partial" || it.status == "failed" }.toString(), Modifier.weight(1f))
            }
        }
        if (posts.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    Text("لا توجد منشورات بعد", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(posts, key = { it.id }) { PostCard(it, showMessage) }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PostCard(post: LocalPost, showMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val date = remember(post.createdAt) {
        SimpleDateFormat("d MMM yyyy · HH:mm", Locale("ar")).format(Date(post.createdAt))
    }
    val targets = post.targets.entries.sortedBy { PlatformInfo.of(it.key)?.ordinal ?: 99 }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        post.caption.lineSequence().firstOrNull { it.isNotBlank() } ?: "بدون وصف",
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "$date · ${postStatusLabel(post.status)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { Store.deletePost(post.id) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "حذف من السجل")
                }
            }
            Spacer(Modifier.height(6.dp))
            targets.forEach { (platform, t) ->
                TargetRow(
                    platform, t,
                    onOpen = { t.url?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } },
                    onRetry = {
                        Store.updateTarget(post.id, platform, TargetState("queued"))
                        PublishWorker.enqueue(ctx, post.id, listOf(platform))
                        showMessage("أُعيدت المحاولة على ${PlatformInfo.of(platform)?.label}")
                    },
                )
            }
        }
    }
}

@Composable
private fun TargetRow(platform: String, t: TargetState, onOpen: () -> Unit, onRetry: () -> Unit) {
    val p = PlatformInfo.of(platform)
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
            Text(p?.label ?: platform, modifier = Modifier.weight(1f))
            AssistChip(onClick = {}, label = { Text(targetStatusLabel(t.status), color = statusColor) })
            if (t.url != null) TextButton(onClick = onOpen) { Text("فتح") }
            if (t.status == "failed") IconButton(onClick = onRetry) {
                Icon(Icons.Filled.Refresh, contentDescription = "إعادة المحاولة")
            }
        }
        (t.error ?: t.note)?.let {
            Text(
                it, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis,
                color = if (t.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 18.dp),
            )
        }
    }
}
