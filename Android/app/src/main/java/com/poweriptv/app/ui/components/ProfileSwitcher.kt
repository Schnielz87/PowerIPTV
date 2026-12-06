package com.poweriptv.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.poweriptv.app.data.ProfileType
import com.poweriptv.app.player.StreamRules
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.poweriptv.app.AppContainer
import com.poweriptv.app.data.Profile
import com.poweriptv.app.ui.theme.Accent
import com.poweriptv.app.ui.theme.BrandCyan

/**
 * Benutzer-Maennchen fuer den schnellen Wechsel zwischen Zugaengen – nur Wechseln,
 * Bearbeiten/Loeschen bleibt unter "Benutzer wechseln".
 */
@Composable
fun ProfileSwitcher(container: AppContainer, onSwitched: (Profile) -> Unit) {
    val profiles by container.profiles.profiles.collectAsState()
    val activeId = container.source?.profile?.id
    var open by remember { mutableStateOf(false) }
    // Belegung je Zugang: fragt beim Oeffnen den Anbieter, wie viele Verbindungen gerade offen sind
    val usage = remember { mutableStateMapOf<String, String?>() }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        usage.clear()
        // Solange die Liste offen ist: alle 5 Sekunden neu fragen (alter Stand bleibt bis zur Antwort stehen)
        while (true) {
            coroutineScope {
                profiles.filter { it.type == ProfileType.XTREAM }.map { p ->
                    async {
                        val info = withTimeoutOrNull(8_000) { runCatching { container.createSource(p).accountInfo() }.getOrNull() }
                        usage[p.id] = info?.let { "${it.activeConnections}|${it.maxConnections}" } ?: "?|?"
                    }
                }.awaitAll()
            }
            kotlinx.coroutines.delay(5_000)
        }
    }
    Box {
        // Gleiches Format wie die anderen Symbole der Kopfzeile (kein Extra-Kreis)
        IconButton(onClick = { open = true }, modifier = Modifier.tvFocus(CircleShape, 1.15f)) {
            Icon(Icons.Filled.Person, "Benutzer wechseln", tint = BrandCyan)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            Text(
                "Benutzer wechseln",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            profiles.forEach { p ->
                val active = p.id == activeId
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(p.name, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, color = if (active) BrandCyan else MaterialTheme.colorScheme.onSurface)
                            if (p.type == ProfileType.XTREAM) UsageLine(usage[p.id])
                        }
                    },
                    leadingIcon = { Icon(Icons.Filled.Person, null, tint = if (active) BrandCyan else MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = { if (active) Icon(Icons.Filled.Check, "Aktiv", tint = BrandCyan) },
                    onClick = {
                        open = false
                        if (!active) {
                            container.activate(p)
                            onSwitched(p)
                        }
                    },
                    modifier = Modifier.tvFocus(),
                )
            }
        }
    }
}

/** Punkt + Text: frei (gruen), teilweise belegt (gelb), in Benutzung (rot), unbekannt (grau). */
@Composable
private fun UsageLine(raw: String?) {
    val (text, color) = if (raw == null) "prüfe Belegung …" to Color(0xFF8D9AB3)
    else {
        val a = raw.substringBefore('|').takeIf { it != "?" && it != "null" }
        val m = raw.substringAfter('|').takeIf { it != "?" && it != "null" }
        val c = when (StreamRules.usage(a, m)) {
            StreamRules.Usage.FREE -> Color(0xFF3DDC84)
            StreamRules.Usage.PARTIAL -> Color(0xFFFFC107)
            StreamRules.Usage.FULL -> Color(0xFFFF5252)
            StreamRules.Usage.UNKNOWN -> Color(0xFF8D9AB3)
        }
        StreamRules.usageText(a, m) to c
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
