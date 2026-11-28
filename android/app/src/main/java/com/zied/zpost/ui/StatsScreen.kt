package com.zied.zpost.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zied.zpost.data.Post

/** Publishing summary now; the full analytics dashboard (views, engagement per platform) comes in phase 4. */
@Composable
fun StatsScreen(posts: List<Post>) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الإحصائيات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("منشورات", posts.size.toString(), Modifier.weight(1f))
            StatTile("على كل المنصات", posts.count { it.status == "done" }.toString(), Modifier.weight(1f))
            StatTile("تحتاج متابعة", posts.count { it.status == "partial" || it.status == "failed" }.toString(), Modifier.weight(1f))
        }
        Card(Modifier.fillMaxWidth()) {
            Text(
                "لوحة المشاهدات والتفاعل لكل منصة، ومقارنة الفيديو نفسه عبر المنصات، تأتي في المرحلة الرابعة.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}
