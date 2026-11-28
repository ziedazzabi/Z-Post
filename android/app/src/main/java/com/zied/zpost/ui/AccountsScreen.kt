package com.zied.zpost.ui

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store
import com.zied.zpost.data.Token
import com.zied.zpost.platforms.Auth

@Composable
fun AccountsScreen(accounts: Map<String, Token>, showMessage: (String) -> Unit, openSettings: () -> Unit) {
    val ctx = LocalContext.current

    fun connect(p: PlatformInfo) {
        if (Auth.missingKeys(p)) {
            showMessage("أضف مفاتيح ${p.label} من شاشة الإعدادات أولاً")
            openSettings()
            return
        }
        runCatching { CustomTabsIntent.Builder().build().launchUrl(ctx, Uri.parse(Auth.start(p.id))) }
            .onFailure { showMessage("تعذّر فتح صفحة الربط: ${it.localizedMessage}") }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("الحسابات المرتبطة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${accounts.size} من ${PlatformInfo.entries.size} منصات", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(PlatformInfo.entries, key = { it.id }) { p ->
            val a = accounts[p.id]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(p.color))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.label, fontWeight = FontWeight.SemiBold)
                            Text(
                                when {
                                    a != null -> a.username?.let { "${a.name} · @$it" } ?: a.name
                                    Auth.missingKeys(p) -> "المفاتيح غير مضافة بعد"
                                    else -> "غير مربوط"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (a == null) Button(onClick = { connect(p) }) { Text("ربط") }
                        else OutlinedButton(onClick = { connect(p) }) { Text("إعادة الربط") }
                    }
                    Text(
                        p.hint, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (a != null) {
                        TextButton(onClick = {
                            Store.removeToken(p.id)
                            showMessage("أُلغي ربط ${p.label}")
                        }) { Text("إلغاء الربط", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}
