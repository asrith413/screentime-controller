package com.screentime.controller.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

class Tab(val id: String, val label: String, val icon: ImageVector)

val Tabs = listOf(
    Tab("today", "Today", Icons.Today),
    Tab("insights", "Insights", Icons.Insights),
    Tab("focus", "Focus", Icons.Focus),
    Tab("settings", "Settings", Icons.Settings),
)

/** Floating bar. The current tab opens up to show its name. */
@Composable
fun NavBar(current: String, onSelect: (String) -> Unit) {
    val p = LocalPalette.current
    Surface(
        Modifier.navigationBarsPadding().padding(bottom = 16.dp), CircleShape, p.ink, p.paper, shadowElevation = 8.dp,
    ) {
        Row(Modifier.padding(6.dp), Arrangement.spacedBy(2.dp)) {
            Tabs.forEach { tab ->
                val on = tab.id == current
                val fill by animateColorAsState(if (on) p.paper else Color.Transparent, label = "tab")
                val content by animateColorAsState(if (on) p.ink else p.paper, label = "tabIcon")
                Surface(
                    Modifier.clip(CircleShape).selectable(on, role = Role.Tab) { onSelect(tab.id) },
                    CircleShape, fill, content,
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(tab.icon, if (on) null else tab.label)
                        AnimatedVisibility(on) {
                            Text(tab.label, Modifier.padding(start = 8.dp), maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
