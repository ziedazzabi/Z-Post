package com.zied.zpost.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.zied.zpost.data.PlatformInfo
import com.zied.zpost.data.Store

/** Developer keys for each platform. They stay on this phone and never go to GitHub. */
@Composable
fun SettingsScreen(showMessage: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val values = remember {
        mutableStateMapOf<String, String>().apply {
            PlatformInfo.entries.flatMap { it.keyFields }.forEach { (k, _) -> put(k, Store.key(k)) }
        }
    }
    var tiktokDirect by remember { mutableStateOf(Store.tiktokDirect) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("مفاتيح المنصات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "تُحفظ على هذا الهاتف فقط. انسخها من صفحة المطوّرين في كل منصة.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("عنوان الرجوع (Redirect URI) — سجّله في كل منصة", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(Store.REDIRECT_URI, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(Store.REDIRECT_URI))
                    showMessage("نُسخ العنوان")
                }) { Text("نسخ") }
            }
        }

        PlatformInfo.entries.forEach { p ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(p.label, fontWeight = FontWeight.SemiBold)
                    p.keyFields.forEach { (key, label) ->
                        val secret = key.endsWith("secret")
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = values[key] ?: "",
                                onValueChange = { values[key] = it },
                                label = { Text(label) },
                                singleLine = true,
                                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (p == PlatformInfo.TIKTOK) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "نشر علني مباشر (فعّله بعد موافقة تيك توك)",
                                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                            )
                            Switch(checked = tiktokDirect, onCheckedChange = { tiktokDirect = it })
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                values.forEach { (k, v) -> Store.setKey(k, v) }
                Store.tiktokDirect = tiktokDirect
                showMessage("حُفظت المفاتيح")
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("حفظ", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(24.dp))
    }
}
