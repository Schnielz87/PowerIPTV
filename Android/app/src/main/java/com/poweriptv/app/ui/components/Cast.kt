package com.poweriptv.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.poweriptv.app.AppContainer
import com.poweriptv.app.PlayEntry
import com.poweriptv.app.ui.theme.BrandCyan

/**
 * Cast-Symbol (Chromecast / Google TV). Unsichtbar, wenn Cast auf dem Geraet nicht moeglich ist.
 * [entry] = was beim Tippen auf "Auf dem TV abspielen" uebertragen wird (null = nur verbinden).
 */
@Composable
fun CastButton(
    container: AppContainer,
    entry: PlayEntry? = null,
    poster: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onCasting: () -> Unit = {},
    /** Dialog offen/zu – der Player blendet seine Leiste solange nicht aus (sonst schliesst sich der Dialog mit). */
    onOpenChange: (Boolean) -> Unit = {},
    /** Portiva Link: an ein anderes Portiva-Geraet senden (nur im Player). */
    link: PortivaLinkTarget? = null,
) {
    val available by container.cast.available.collectAsState()
    var open by remember { mutableStateOf(false) }
    DisposableEffect(open) { onOpenChange(open); onDispose { if (open) onOpenChange(false) } }
    // Ohne Google Cast (z.B. Fire TV) trotzdem anzeigen, wenn an Portiva-Geraete gesendet werden kann
    if (!available && link == null) return
    val connected by container.cast.connectedTo.collectAsState()
    IconButton(onClick = { open = true }, modifier = Modifier.tvFocus(CircleShape)) {
        Icon(
            if (connected != null) Icons.Filled.CastConnected else Icons.Filled.Cast,
            "Auf Fernseher uebertragen",
            tint = if (connected != null) BrandCyan else tint,
        )
    }
    if (open) CastDialog(container, entry, poster, link, onDismiss = { open = false }, onCasting = { open = false; onCasting() })
}

/** Was der Player fuer "An Portiva-Geraet senden" mitgibt. */
class PortivaLinkTarget(
    val position: () -> Long,
    val duration: () -> Long,
    /** Wurde gesendet -> hier stoppen (Name des Zielgeraets). */
    val onSent: (String) -> Unit,
)

@Composable
private fun CastDialog(
    container: AppContainer,
    entry: PlayEntry?,
    poster: String?,
    link: PortivaLinkTarget?,
    onDismiss: () -> Unit,
    onCasting: () -> Unit,
) {
    val castAvailable by container.cast.available.collectAsState()
    val cast = container.cast
    val devices by cast.devices.collectAsState()
    val searching by cast.searching.collectAsState()
    val context = LocalContext.current
    val connected by cast.connectedTo.collectAsState()
    val casting = entry != null && !entry.url.startsWith("/")

    DisposableEffect(Unit) {
        if (castAvailable) cast.startDiscovery()
        onDispose { if (castAvailable) cast.stopDiscovery() }
    }
    // Portiva Link: andere Portiva-Geraete im Heimnetz (TV-Stick, Tablet, PC)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var linkRound by remember { mutableStateOf(0) }
    var linkDevices by remember { mutableStateOf<List<com.poweriptv.app.link.LinkDevice>?>(null) }
    var linkStatus by remember { mutableStateOf<String?>(null) }
    val canLink = link != null && entry != null && entry.url.startsWith("http", ignoreCase = true)
    androidx.compose.runtime.LaunchedEffect(linkRound) {
        if (!canLink) return@LaunchedEffect
        linkDevices = null
        linkDevices = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.poweriptv.app.link.LinkClient.discover(container.link.port, extraHosts = container.settings.linkHosts()) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Breiter (Querformat), damit Geraeteliste und Knoepfe ohne Scrollen sichtbar sind
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 620.dp),
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(if (connected != null) "Verbunden mit $connected" else "Auf Fernseher uebertragen", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (connected != null) {
                    if (casting) {
                        Button(onClick = { if (cast.cast(entry!!, poster)) onCasting() }, modifier = Modifier.fillMaxWidth().tvFocus(RoundedCornerShape(50))) {
                            Icon(Icons.Filled.Tv, null); Spacer(Modifier.width(8.dp)); Text("Auf dem TV abspielen")
                        }
                    } else if (entry != null) {
                        Text("Heruntergeladene Dateien koennen nicht uebertragen werden.", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { cast.disconnect(); onDismiss() }, modifier = Modifier.fillMaxWidth().tvFocus(RoundedCornerShape(50))) {
                        Text("Verbindung trennen")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!castAvailable) {
                            Text("Geräte im Heimnetz", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        } else if (searching) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Suche im WLAN...", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        } else {
                            Text("${devices.size} Cast-Gerät(e) gefunden", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = { if (castAvailable) cast.rescan(); linkRound++ }, modifier = Modifier.tvFocus(RoundedCornerShape(50))) {
                            Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Neu suchen")
                        }
                    }
                    devices.forEach { d ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .tvFocus(RoundedCornerShape(10.dp))
                                .clickable {
                                    cast.connect(d, entry?.takeIf { casting }, poster)
                                    if (casting) onCasting() else onDismiss()
                                }
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(if (d.videoCapable) Icons.Filled.Tv else Icons.Filled.Speaker, null,
                                tint = if (d.videoCapable) BrandCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(d.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    listOfNotNull(d.description, if (!d.videoCapable) "nur Ton" else null).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (canLink) {
                        Text("PowerIPTV-Geräte (TV-Stick, Tablet, PC) – dort an derselben Stelle weiterschauen", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                        val ld = linkDevices
                        when {
                            ld == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("Suche PowerIPTV-Geräte …", style = MaterialTheme.typography.bodySmall)
                            }
                            ld.isEmpty() -> Text(
                                "Keins gefunden – PowerIPTV muss auf dem anderen Gerät laufen (gleiches Heimnetz, WLAN oder LAN-Kabel). Sonst im Player über „An Gerät senden“ die IP-Adresse eingeben.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            else -> ld.forEach { d ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).tvFocus(RoundedCornerShape(10.dp))
                                        .clickable {
                                            linkStatus = "Sende an ${d.name} …"
                                            scope.launch {
                                                val dur = link!!.duration()
                                                val play = com.poweriptv.app.link.LinkPlay(
                                                    entry!!.title, entry.url, entry.live, if (entry.live) 0 else link.position(), if (dur > 0) dur else 0,
                                                    poster, container.deviceName(),
                                                )
                                                val err = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.poweriptv.app.link.LinkClient.sendPlay(d, play) }
                                                if (err == null) { onDismiss(); link.onSent(d.name) } else linkStatus = err
                                            }
                                        }
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(if (d.platform == "windows") Icons.Filled.Computer else if (d.platform.contains("tv")) Icons.Filled.Tv else Icons.Filled.PhoneAndroid, null, tint = BrandCyan)
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(d.name, fontWeight = FontWeight.SemiBold)
                                        Text("PowerIPTV", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        linkStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (castAvailable) Text(
                        "Google Cast: Chromecast, Google TV und Fernseher mit \"Chromecast built-in\" im selben WLAN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // Samsung-TV, Fire TV & Co.: kein Google Cast -> Bildschirmspiegelung (Smart View / Miracast)
                    OutlinedButton(
                        onClick = { openScreenMirroring(context); onDismiss() },
                        modifier = Modifier.fillMaxWidth().tvFocus(RoundedCornerShape(50)),
                    ) {
                        Icon(Icons.Filled.ScreenShare, null); Spacer(Modifier.width(8.dp)); Text("Bildschirm spiegeln (Smart View)")
                    }
                    Text(
                        "Fuer Samsung-Fernseher und Fire TV (dort \"Display-Mirroring\" einschalten), die kein Google Cast koennen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "Hinweis: Der Fernseher laedt den Stream selbst (nicht ueber das VPN der App).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.tvFocus(RoundedCornerShape(50))) { Text("Schliessen") } },
    )
}

/**
 * Oeffnet die Bildschirmspiegelung des Systems.
 * Samsung: Smart View direkt starten (NICHT die Google-Cast-Einstellungen, die zeigen nur Cast-Geraete).
 * Andere Geraete: "Bildschirm uebertragen" / Miracast.
 */
fun openScreenMirroring(context: Context) {
    fun tryStart(i: Intent) = runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    val samsung = android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    val pkg = "com.samsung.android.smartmirroring"
    val pm = context.packageManager
    val hasSmartView = runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
    if (hasSmartView) {
        // Bekannte Einstiegspunkte von Smart View
        val known = listOf(
            "$pkg.CaptureActivity",
            "$pkg.SmartViewActivity",
            "$pkg.controller.SmartMirroringActivity",
        )
        for (cls in known) if (tryStart(Intent().setClassName(pkg, cls))) return
        // Sonst: alle exportierten Activities der Smart-View-App durchprobieren
        val activities = runCatching {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_ACTIVITIES).activities
        }.getOrNull().orEmpty()
            .filter { it.exported }
            .sortedByDescending { a -> listOf("Capture", "Mirror", "SmartView", "Main").count { a.name.contains(it, true) } }
        for (a in activities) if (tryStart(Intent().setClassName(pkg, a.name))) return
        pm.getLaunchIntentForPackage(pkg)?.let { if (tryStart(it)) return }
    }
    if (!samsung) {
        if (tryStart(Intent("android.settings.WIFI_DISPLAY_SETTINGS"))) return
        if (tryStart(Intent(Settings.ACTION_CAST_SETTINGS))) return
    }
    Toast.makeText(
        context,
        if (samsung) "Bitte die Schnelleinstellungen (von oben wischen) oeffnen und \"Smart View\" antippen"
        else "Bitte in den Schnelleinstellungen \"Bildschirm uebertragen\" antippen",
        Toast.LENGTH_LONG,
    ).show()
}

/** Steuerung waehrend der Uebertragung: "Laeuft auf <TV>" mit Zurueck/Pause/Vor/Stopp. */
@Composable
fun CastingBar(container: AppContainer, modifier: Modifier = Modifier, onStop: () -> Unit = {}) {
    val now by container.cast.nowCasting.collectAsState()
    val device by container.cast.connectedTo.collectAsState()
    val paused by container.cast.paused.collectAsState()
    val title = now ?: return
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xE6101A2E))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.CastConnected, null, tint = BrandCyan)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text("Laeuft auf ${device ?: "Fernseher"}", style = MaterialTheme.typography.labelMedium, color = BrandCyan)
            Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = { container.cast.seekBy(-10_000) }, modifier = Modifier.tvFocus(CircleShape)) { Icon(Icons.Filled.Replay10, "10 s zurueck", tint = Color.White) }
        IconButton(onClick = { container.cast.togglePause() }, modifier = Modifier.tvFocus(CircleShape)) {
            Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, "Pause/Weiter", tint = Color.White)
        }
        IconButton(onClick = { container.cast.seekBy(30_000) }, modifier = Modifier.tvFocus(CircleShape)) { Icon(Icons.Filled.Forward10, "Vor", tint = Color.White) }
        IconButton(onClick = { container.cast.stopCasting(); onStop() }, modifier = Modifier.tvFocus(CircleShape)) { Icon(Icons.Filled.Stop, "Uebertragung beenden", tint = Color.White) }
    }
}
