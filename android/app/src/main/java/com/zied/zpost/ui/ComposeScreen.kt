package com.zied.zpost.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.zied.zpost.data.Token
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.work.PublishWorker
import java.util.Locale

@Composable
fun ComposeScreen(vm: ComposeViewModel, accounts: Map<String, Token>, showMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(vm::onVideoPicked)
    }
    val uploads by remember { WorkManager.getInstance(ctx).getWorkInfosByTagFlow(PublishWorker.TAG) }
        .collectAsState(initial = emptyList())
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(accounts.keys) { vm.onAccounts(accounts.keys) }
    LaunchedEffect(vm.message) { vm.message?.let { showMessage(it); vm.message = null } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Publishing in progress
        uploads.filter { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }.forEach { w ->
            val stage = w.progress.getString(PublishWorker.KEY_STAGE)
            Card {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        when {
                            w.state == WorkInfo.State.ENQUEUED -> "في انتظار الاتصال بالإنترنت…"
                            stage != null -> "جارٍ النشر على $stage…"
                            else -> "جارٍ التحضير…"
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // Video
        val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
        if (vm.videoUri == null) {
            OutlinedCard(Modifier.fillMaxWidth().height(180.dp).clickable { pick() }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("＋", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                        Text("اختر الفيديو من المعرض")
                    }
                }
            }
        } else {
            Card {
                Column {
                    vm.thumbnail?.let {
                        Image(
                            bitmap = it.asImageBitmap(), contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                        )
                    } ?: Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "المدة ${formatDuration(vm.durationSec)} · ${formatSize(vm.sizeBytes)}",
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = pick) { Text("تغيير") }
                    }
                }
            }
        }

        OutlinedTextField(
            value = vm.caption, onValueChange = { vm.caption = it },
            label = { Text("الوصف (يُستخدم لكل المنصات)") },
            minLines = 4, modifier = Modifier.fillMaxWidth(),
            supportingText = { Text("${vm.caption.codePointCount(0, vm.caption.length)} حرفاً") },
        )
        OutlinedTextField(
            value = vm.hashtags, onValueChange = { vm.hashtags = it },
            label = { Text("الوسوم، مثل: #تكتيكو #كرة_القدم") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (vm.selected["youtube"] == true) {
            OutlinedTextField(
                value = vm.youtubeTitle, onValueChange = { vm.youtubeTitle = it.take(91) },
                label = { Text("عنوان يوتيوب (اختياري)") },
                supportingText = { Text("يُضاف #Shorts تلقائياً · ${vm.youtubeTitle.length}/91") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }

        // Platforms
        Text("المنصات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Card(colors = CardDefaults.cardColors()) {
            PlatformInfo.entries.forEachIndexed { i, p ->
                val account = accounts[p.id]
                val on = vm.selected[p.id] == true
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, enabled = account != null, onCheckedChange = { vm.toggle(p.id, it) })
                        Box(Modifier.size(10.dp).clip(CircleShape).background(p.color))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.label, fontWeight = FontWeight.Medium)
                            Text(
                                account?.let { it.username?.let { u -> "@$u" } ?: it.name } ?: "غير مربوط — من شاشة الحسابات",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (on) TextButton(onClick = { expanded[p.id] = expanded[p.id] != true }) {
                            Text(if (vm.overrides[p.id].isNullOrBlank()) "وصف خاص" else "وصف خاص ✓")
                        }
                    }
                    if (on && expanded[p.id] == true) {
                        val text = vm.overrides[p.id] ?: ""
                        val len = (text.ifBlank { vm.caption }).let { it.codePointCount(0, it.length) }
                        OutlinedTextField(
                            value = text, onValueChange = { vm.overrides[p.id] = it },
                            label = { Text("وصف ${p.label} (فارغ = الوصف العام)") },
                            minLines = 2, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            supportingText = {
                                Text(
                                    if (len > p.limit) "$len/${p.limit} — سيُختصر تلقائياً" else "$len/${p.limit}",
                                    color = if (len > p.limit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                }
                if (i < PlatformInfo.entries.size - 1) HorizontalDivider()
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("محتوى مولّد بالذكاء الاصطناعي")
                Text(
                    "يُفعّل علامة الإفصاح على تيك توك ويوتيوب",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = vm.aiGenerated, onCheckedChange = { vm.aiGenerated = it })
        }

        vm.warnings().forEach {
            Text(
                "⚠️ $it",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).padding(4.dp),
            )
        }

        Button(
            onClick = vm::publish,
            enabled = !vm.busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text("انشر على ${vm.selected.count { it.value }} منصات", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun formatDuration(sec: Long) = String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)

private fun formatSize(bytes: Long): String =
    if (bytes >= 1024 * 1024) String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    else String.format(Locale.US, "%d KB", bytes / 1024)
