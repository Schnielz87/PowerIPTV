package com.poweriptv.app.ui.screens

import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.poweriptv.app.ui.components.TvOutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.poweriptv.app.AppContainer
import com.poweriptv.app.BuildConfigInfo
import com.poweriptv.app.data.LiveFormat
import com.poweriptv.app.data.Orientation
import com.poweriptv.app.data.VideoScale
import com.poweriptv.app.data.PlayerEngine
import com.poweriptv.app.util.LocalIsTv
import com.poweriptv.app.ui.components.DiagLogSection
import com.poweriptv.app.ui.components.StoerungenSection
import com.poweriptv.app.data.SettingsRepository
import com.poweriptv.app.ui.components.PowerTopBar
import com.poweriptv.app.ui.components.tvFocus
import com.poweriptv.app.parental.PinDialog
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch

@Composable
fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().tvFocus().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tvFocus().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onVpn: () -> Unit,
    onParental: () -> Unit,
    onRecordings: () -> Unit,
) {
    var unlocked by remember { mutableStateOf(!container.parental.settingsNeedPin()) }
    if (!unlocked) {
        PinDialog(container.parental, message = "Die Einstellungen sind mit einer PIN geschuetzt", onDismiss = onBack, onSuccess = { unlocked = true })
        return
    }
    val s = container.settings
    // Reiter + Wischen: links/rechts blaettert zwischen den Karten (am Fernseher per Reiter-Leiste)
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { SETTINGS_TABS.size })
    val isTvDevice = LocalIsTv.current
    var tvTab by remember { mutableStateOf(0) }
    val tab = if (isTvDevice) tvTab else pager.currentPage
    val tabScope = rememberCoroutineScope()
    val scope = rememberCoroutineScope()
    val aiModel by s.aiModel.collectAsState()
    val aiUrl by s.aiBaseUrl.collectAsState()
    var keyInput by remember { mutableStateOf("") }
    var modelInput by remember { mutableStateOf(aiModel) }
    var urlInput by remember { mutableStateOf(aiUrl) }
    var aiStatus by remember { mutableStateOf<String?>(if (container.ai.hasApiKey()) "ChatGPT-Konto verbunden" else null) }
    val liveFormat by s.liveFormat.collectAsState()
    val ua by s.userAgent.collectAsState()
    var uaInput by remember { mutableStateOf(ua) }

    Scaffold(
        topBar = { PowerTopBar("Einstellungen", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Reiter: am Fernseher wechselt der Inhalt schon beim Ansteuern mit links/rechts
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, containerColor = MaterialTheme.colorScheme.background) {
                SETTINGS_TABS.forEachIndexed { i, (label, icon) ->
                    Tab(
                        selected = tab == i, onClick = { if (isTvDevice) tvTab = i else tabScope.launch { pager.animateScrollToPage(i) } },
                        modifier = Modifier.onFocusChanged { if (it.isFocused && isTvDevice) tvTab = i },
                        text = { Text(label, maxLines = 1) },
                        icon = { Icon(icon, null) },
                    )
                }
            }
        val isTv = LocalIsTv.current
        val pageContent: @androidx.compose.runtime.Composable (Int) -> Unit = { page ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (page) {
                0 -> {
                    SettingsSection("Player") {
                        val engine by s.playerEngine.collectAsState()
                        Text(
                            "Wiedergabe-Engine. Der Standard-Player (ExoPlayer mit FFmpeg – wie bei IPTV Smarters) startet schnell und spult " +
                                "flüssig; er spielt auch AC3/DTS-Ton und SD-Sender (MPEG-2). Klappt ein Titel trotzdem nicht, wechselt " +
                                "„Automatisch“ von selbst zu VLC.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PlayerEngine.entries.forEach { e ->
                            Row(
                                Modifier.fillMaxWidth().tvFocus().clickable { s.setPlayerEngine(e) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = engine == e.name, onClick = { s.setPlayerEngine(e) })
                                Text(e.label)
                            }
                        }
                        TextButton(onClick = { s.clearVlcStreams() }) { Text("Gemerkte VLC-Sender zuruecksetzen") }
                        val vlcPerf by s.vlcPerformance.collectAsState()
                        Text("VLC-Leistung (wirkt beim naechsten Start des VLC-Players)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        listOf(
                            "AUTO" to "Automatisch (TV-Sticks & schwache Geraete: schnell)",
                            "FAST" to "Schnell – fluessig auf schwachen Geraeten",
                            "QUALITY" to "Qualitaet – beste Bildaufbereitung (starke Geraete)",
                        ).forEach { (k, l) ->
                            Row(
                                Modifier.fillMaxWidth().tvFocus().clickable { s.setVlcPerformance(k) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = vlcPerf == k, onClick = { s.setVlcPerformance(k) })
                                Text(l)
                            }
                        }
                        val afr by s.autoFrameRate.collectAsState()
                        val scale by s.videoScale.collectAsState()
                        SwitchRow(
                            "Bildwiederholrate automatisch anpassen (AFR)",
                            "Der Fernseher schaltet passend zum Video um (z.B. 50 Hz fuer TV, 24 Hz fuer Filme) – kein Ruckeln. " +
                                "Auf Fire TV zusaetzlich unter Einstellungen → Display → \"Originalbildfrequenz anpassen\" aktivieren.",
                            afr,
                        ) { s.setAutoFrameRate(it) }
                        val scrub by s.scrubPreview.collectAsState()
                        Text("Vorschaubilder beim Spulen auf dem Zeitstrahl", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        com.poweriptv.app.player.ScrubPreviewMode.entries.forEach { m ->
                            Row(
                                Modifier.fillMaxWidth().tvFocus().clickable { s.setScrubPreview(m) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = scrub == m.name, onClick = { s.setScrubPreview(m) })
                                Text(m.label)
                            }
                        }
                        Text("Bildformat (im Player auch per blauer Taste wechselbar)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        VideoScale.entries.forEach { v ->
                            Row(
                                Modifier.fillMaxWidth().tvFocus().clickable { s.setVideoScale(v) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = scale == v.name, onClick = { s.setVideoScale(v) })
                                Text(v.label)
                            }
                        }
                    }
                    SettingsSection("Live-TV Stream-Format (Xtream)") {
                        LiveFormat.entries.forEach { f ->
                            Row(
                                Modifier.fillMaxWidth().tvFocus().clickable { s.setLiveFormat(f); container.source?.clearCache() },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = liveFormat == f.name, onClick = { s.setLiveFormat(f) })
                                Text(f.label)
                            }
                        }
                    }
                }
                1 -> {
                    SettingsSection("Bild & Verbindung") {
                        val saver by s.dataSaver.collectAsState()
                        SettingChoice(
                            "Mobile-Daten-Modus",
                            "Spart Datenvolumen unterwegs: nimmt die SD-Version eines Senders (falls vorhanden) und bei mehrstufigen " +
                                "Streams die kleinere Stufe. Im WLAN bleibt die volle Qualität.",
                            saver, listOf("AUTO" to "Automatisch (nur im Mobilfunknetz)", "ON" to "Immer an", "OFF" to "Aus"),
                        ) { s.setDataSaver(it) }
                        val sharp by s.sharpen.collectAsState()
                        SettingChoice(
                            "Bildschärfe",
                            "Dezenter Schärfe-Filter, vor allem für SD-Sender. Wirkt beim nächsten Start des Players. " +
                                "Auf schwachen TV-Sticks ggf. ausschalten, falls es ruckelt.",
                            sharp, listOf("OFF" to "Aus", "LIGHT" to "Leicht", "STRONG" to "Stark"),
                        ) { s.setSharpen(it) }
                        Text("User-Agent (nur ändern, wenn dein Anbieter es verlangt)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TvOutlinedTextField(
                            value = uaInput,
                            onValueChange = { uaInput = it },
                            label = { Text("User-Agent") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row {
                            TextButton(onClick = { s.setUserAgent(uaInput) }) { Text("Speichern") }
                            TextButton(onClick = {
                                uaInput = SettingsRepository.DEFAULT_UA; s.setUserAgent(uaInput)
                            }) { Text("Standard") }
                        }
                    }
                }
                2 -> {
                    SettingsSection("Sicherheit") {
                        if (com.poweriptv.app.BuildConfigInfo.VPN_AVAILABLE) Row(
                            Modifier.fillMaxWidth().tvFocus().clickable(onClick = onVpn).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("VPN & Kill-Switch")
                                Text(
                                    "App-Daten per WireGuard-VPN absichern",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                        NavRow("Kindersicherung", "PIN, gesperrte Kategorien, Erwachseneninhalte", onParental)
                        NavRow("Aufnahmen", "Geplante und fertige Aufnahmen verwalten", onRecordings)
                    }
                }
                3 -> {
                    SettingsSection("Sichern & Wiederherstellen") {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        var withSecrets by remember { mutableStateOf(true) }
                        var backupPw by remember { mutableStateOf("") }
                        var backupStatus by remember { mutableStateOf<String?>(null) }
                        var pendingRestore by remember { mutableStateOf<String?>(null) }
                        fun restart() {
                            val i = android.content.Intent(ctx, com.poweriptv.app.MainActivity::class.java)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            ctx.startActivity(i)
                            Runtime.getRuntime().exit(0)
                        }
                        fun doRestore(text: String) {
                            scope.launch {
                                backupStatus = "Stelle wieder her..."
                                val r = runCatching {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { container.backup.restore(text, backupPw.ifBlank { null }) }
                                }
                                r.onSuccess {
                                    pendingRestore = null
                                    backupStatus = "Wiederhergestellt – App startet neu"
                                    kotlinx.coroutines.delay(1200); restart()
                                }.onFailure { backupStatus = "Fehler: ${it.message}" }
                            }
                        }
                        val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
                        ) { uri ->
                            if (uri == null) return@rememberLauncherForActivityResult
                            scope.launch {
                                backupStatus = "Sichere..."
                                backupStatus = runCatching {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { container.backup.export(uri, withSecrets, backupPw.ifBlank { null }) }
                                    if (backupPw.isBlank() && withSecrets) "Gesichert (unverschluesselt – Datei enthaelt Zugangsdaten, sicher aufbewahren!)"
                                    else "Sicherung erstellt"
                                }.getOrElse { "Fehler: ${it.message}" }
                            }
                        }
                        val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                        ) { uri ->
                            if (uri == null) return@rememberLauncherForActivityResult
                            scope.launch {
                                val text = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { container.backup.readText(uri) } }
                                    .getOrElse { backupStatus = "Fehler: ${it.message}"; return@launch }
                                pendingRestore = text
                                if (container.backup.isEncrypted(text) && backupPw.isBlank()) backupStatus = "Diese Sicherung ist verschluesselt – Passwort eingeben und \"Wiederherstellen\" tippen"
                                else backupStatus = "Sicherung geladen – \"Wiederherstellen\" tippen (aktuelle Einstellungen werden ueberschrieben)"
                            }
                        }
                        Text(
                            "Profile, Favoriten, Listen, Verlauf, Weiterschauen, Kategorien, Kindersicherung und Einstellungen als Datei sichern – " +
                                "z.B. fuer den Umzug vom Handy auf den Fire TV.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SwitchRow("Zugangsdaten mitsichern", "Profile (Benutzer/Passwort), VPN-Konfiguration und API-Schluessel", withSecrets) { withSecrets = it }
                        TvOutlinedTextField(
                            value = backupPw, onValueChange = { backupPw = it },
                            label = { Text("Passwort (optional, verschluesselt die Datei)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        val tvBackup = LocalIsTv.current
                        fun backupName() = "PowerIPTV-Sicherung-" + java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.GERMANY).format(java.util.Date()) + ".json"
                        fun exportDirect() {
                            scope.launch {
                                backupStatus = "Sichere..."
                                backupStatus = runCatching {
                                    val where = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        container.backup.exportToDownloads(backupName(), withSecrets, backupPw.ifBlank { null })
                                    }
                                    "Gespeichert in $where" + if (backupPw.isBlank() && withSecrets) " (unverschluesselt – enthaelt Zugangsdaten)" else ""
                                }.getOrElse { "Fehler: ${it.message}" }
                            }
                        }
                        val storagePermission = androidx.activity.compose.rememberLauncherForActivityResult(
                            androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                        ) { granted -> if (granted) exportDirect() else backupStatus = "Ohne Speicher-Berechtigung kann die Sicherung nicht gespeichert werden" }
                        Row {
                            TextButton(onClick = {
                                if (tvBackup) {
                                    // Fernseher: direkt in "Download" (das System-Fenster ist per Fernbedienung kaum bedienbar)
                                    val need = android.os.Build.VERSION.SDK_INT < 29 && androidx.core.content.ContextCompat.checkSelfPermission(
                                        ctx, android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (need) storagePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) else exportDirect()
                                } else runCatching { exportLauncher.launch(backupName()) }.onFailure { backupStatus = "Dateiauswahl ist auf diesem Geraet nicht verfuegbar" }
                            }) { Text(if (tvBackup) "Sicherung in „Download“ speichern" else "Sicherung erstellen") }
                            TextButton(onClick = {
                                runCatching { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }
                                    .onFailure { backupStatus = "Dateiauswahl ist auf diesem Geraet nicht verfuegbar" }
                            }) { Text("Sicherung laden") }
                            pendingRestore?.let { t -> TextButton(onClick = { doRestore(t) }) { Text("Wiederherstellen") } }
                        }
                        backupStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                    }
                    SettingsSection("Downloads") {
                        val conn by s.downloadConnections.collectAsState()
                        Text(
                            "Parallele Verbindungen pro Download. Viele IPTV-Server drosseln jede einzelne Verbindung – " +
                                "mehrere Verbindungen beschleunigen den Download deutlich. \"Automatisch\" nutzt so viele, " +
                                "wie dein Account erlaubt. Waehrend ein Download alle Verbindungen nutzt, kann gleichzeitiges Schauen blockiert sein.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        listOf(0 to "Automatisch (nach Account-Limit)", 1 to "1 Verbindung", 2 to "2 Verbindungen", 3 to "3 Verbindungen", 4 to "4 Verbindungen").forEach { (v, label) ->
                            Row(
                                Modifier.fillMaxWidth().tvFocus().clickable { s.setDownloadConnections(v) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = conn == v, onClick = { s.setDownloadConnections(v) })
                                Text(label)
                            }
                        }
                    }
                }
                4 -> {
                    SettingsSection("KI-Empfehlungen (ChatGPT)") {
                        ChatGptLoginSection(container)
                        Text(
                            "Oder mit eigenem API-Schluessel (platform.openai.com → API keys) – wird nur genutzt, wenn du nicht mit ChatGPT angemeldet bist. " +
                                "Uebertragen werden nur Titel aus Verlauf, Favoriten und Katalog – keine Zugangsdaten.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TvOutlinedTextField(
                            value = keyInput, onValueChange = { keyInput = it },
                            label = { Text(if (container.ai.hasApiKey()) "Neuer API-Schluessel (sk-...)" else "API-Schluessel (sk-...)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(), phoneLabel = "KI-API-Schlüssel (sk-...)",
                        )
                        TvOutlinedTextField(
                            value = modelInput, onValueChange = { modelInput = it },
                            label = { Text("Modell") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        TvOutlinedTextField(
                            value = urlInput, onValueChange = { urlInput = it },
                            label = { Text("API-Adresse (OpenAI-kompatibel)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        Row {
                            TextButton(onClick = {
                                if (keyInput.isNotBlank()) container.ai.setApiKey(keyInput)
                                s.setAiModel(modelInput); s.setAiBaseUrl(urlInput)
                                keyInput = ""
                                aiStatus = "Pruefe Verbindung..."
                                scope.launch {
                                    aiStatus = runCatching { container.ai.testConnection() }.getOrElse { "Fehler: ${it.message}" }
                                }
                            }) { Text("Speichern & testen") }
                            if (container.ai.hasApiKey()) TextButton(onClick = {
                                container.ai.setApiKey(null); aiStatus = "Verbindung entfernt"
                            }) { Text("Trennen") }
                        }
                        aiStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                    }
                    SettingsSection("Altersfreigaben (FSK) & deutsche Beschreibungen (TMDB)") {
                        var tmdbInput by remember { mutableStateOf("") }
                        var tmdbStatus by remember { mutableStateOf<String?>(if (container.ageRatings.hasApiKey()) "TMDB verbunden – offizielle FSK und deutsche Beschreibungen werden angezeigt" else null) }
                        Text(
                            "Die FSK wird auf der Film-/Serienseite angezeigt. Ohne Schluessel nur, wenn dein Anbieter eine Altersangabe liefert. " +
                                "Fuer die offizielle deutsche FSK bei (fast) allen Titeln: kostenlosen Schluessel bei themoviedb.org anlegen " +
                                "(Konto → Einstellungen → API) und hier eintragen. Damit zeigt die Film-/Serienseite auch die deutsche " +
                                "Beschreibung und deutsche Genres, wenn dein Anbieter nur den englischen Text liefert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TvOutlinedTextField(
                            value = tmdbInput, onValueChange = { tmdbInput = it },
                            label = { Text(if (container.ageRatings.hasApiKey()) "Neuer TMDB-API-Schluessel" else "TMDB-API-Schluessel") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            visualTransformation = PasswordVisualTransformation(), phoneLabel = "TMDB-API-Schlüssel",
                        )
                        Row {
                            TextButton(onClick = {
                                if (tmdbInput.isNotBlank()) container.ageRatings.setApiKey(tmdbInput)
                                tmdbInput = ""
                                tmdbStatus = "Pruefe Verbindung..."
                                scope.launch { tmdbStatus = runCatching { container.ageRatings.test() }.getOrElse { "Fehler: ${it.message}" } }
                            }) { Text("Speichern & testen") }
                            if (container.ageRatings.hasApiKey()) TextButton(onClick = {
                                container.ageRatings.setApiKey(null); tmdbStatus = "Verbindung entfernt"
                            }) { Text("Trennen") }
                        }
                        tmdbStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                5 -> {
                    SettingsSection("Darstellung & Klang") {
                        if (!isTv) {
                            val orientation by s.orientation.collectAsState()
                            Text("Bildschirmausrichtung", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Orientation.entries.forEach { o ->
                                Row(
                                    Modifier.fillMaxWidth().tvFocus().clickable { s.setOrientation(o) },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = orientation == o.name, onClick = { s.setOrientation(o) })
                                    Text(o.label)
                                }
                            }
                        }
                        val introSound by s.introSound.collectAsState()
                        SwitchRow("Start-Klang", "Kurzer Klang beim Oeffnen der App", introSound) { s.setIntroSound(it) }
                    }
                    SettingsSection("Info") {
                        Text("PowerIPTV ${container.updates.currentVersion}")
                        Text(
                            "Zugangsdaten und VPN-Konfiguration werden verschluesselt (AES-256, Android Keystore) gespeichert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                6 -> {
                    SettingsSection("Störungen beim Abspielen") { StoerungenSection(container) }
                    SettingsSection("Protokoll für die Fehlersuche") { DiagLogSection() }
                }
            }
        }
        }
        if (isTv) {
            // Fernseher: nur den gewaehlten Reiter zeigen (kein Pager – der sprang beim Navigieren mit den Pfeiltasten
            // zwischen den Seiten hin und her)
            androidx.compose.runtime.key(tvTab) { pageContent(tvTab) }
        } else {
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1,
                verticalAlignment = Alignment.Top,
            ) { page -> pageContent(page) }
        }
        }
    }
}

private val SETTINGS_TABS = listOf(
    "Wiedergabe" to Icons.Filled.PlayCircle,
    "Bild & Netz" to Icons.Filled.Tune,
    "Sicherheit" to Icons.Filled.Lock,
    "Daten" to Icons.Filled.Save,
    "Dienste" to Icons.Filled.AutoAwesome,
    "System" to Icons.Filled.Info,
    "Störungen" to Icons.Filled.ReportProblem,
)

/** Auswahl mit Titel, Erklaerung und Optionen (Einstellungen → Bild & Verbindung). */
@Composable
private fun SettingChoice(title: String, hint: String, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    Text(title)
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    options.forEach { (k, label) ->
        Row(
            Modifier.fillMaxWidth().tvFocus().clickable { onPick(k) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = value == k, onClick = { onPick(k) })
            Text(label)
        }
    }
}

/** "Mit ChatGPT anmelden" wie in der Mathe-/Englisch-App: Anmeldung im Browser, danach laeuft die KI ueber das ChatGPT-Abo. */
@Composable
private fun ChatGptLoginSection(container: AppContainer) {
    val gpt = container.chatGpt
    val st by gpt.state.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    // Auf Fernsehern ohne Browser geht die Anmeldung nicht (Rueckruf muss auf demselben Geraet ankommen)
    // Handys/Tablets haben immer einen Browser; nur Fernseher pruefen
    val isTv = LocalIsTv.current
    val hasBrowser = remember(isTv) {
        !isTv || android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://auth.openai.com"))
            .addCategory(android.content.Intent.CATEGORY_BROWSABLE).resolveActivity(ctx.packageManager) != null
    }
    var models by remember { mutableStateOf<List<com.poweriptv.app.ai.ChatGptAuth.Model>>(emptyList()) }
    var model by remember { mutableStateOf(gpt.model) }
    var menu by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(st) {
        if (st is com.poweriptv.app.ai.ChatGptAuth.State.SignedIn) {
            models = runCatching { gpt.models() }.getOrDefault(emptyList())
            if (model == null) models.firstOrNull()?.let { gpt.model = it.id; model = it.id }
        }
    }
    when (val a = st) {
        is com.poweriptv.app.ai.ChatGptAuth.State.SignedIn -> {
            Text("✓ Mit ChatGPT angemeldet: ${a.email}", color = androidx.compose.ui.graphics.Color(0xFF2EE59D), fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.layout.Box {
                TextButton(onClick = { menu = true }) { Text("Modell: " + (models.firstOrNull { it.id == model }?.name ?: model ?: "automatisch")) }
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    models.forEach { m ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(m.name) }, onClick = { gpt.model = m.id; model = m.id; menu = false })
                    }
                }
            }
            Row {
                TextButton(onClick = {
                    info = "Teste …"
                    scope.launch { info = runCatching { container.ai.testConnection() }.getOrElse { "Fehler: ${it.message}" } }
                }) { Text("Testen") }
                TextButton(onClick = { scope.launch { gpt.signOut(); info = "Abgemeldet" } }) { Text("Abmelden") }
            }
        }
        com.poweriptv.app.ai.ChatGptAuth.State.InProgress -> Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), strokeWidth = 2.dp)
            Text("Bitte im Browser bei ChatGPT anmelden …", Modifier.weight(1f))
            TextButton(onClick = { gpt.cancel() }) { Text("Abbrechen") }
        }
        else -> {
            if (a is com.poweriptv.app.ai.ChatGptAuth.State.Error) Text(a.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (hasBrowser) {
                androidx.compose.material3.Button(onClick = { gpt.signIn() }, modifier = Modifier.fillMaxWidth()) { Text("Mit ChatGPT anmelden") }
                Text(
                    "Nutzt dein ChatGPT-Abo (Plus oder Pro) – kein API-Schluessel noetig. Die Anmeldung oeffnet sich im Browser, danach geht es automatisch zurueck zu PowerIPTV.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "„Mit ChatGPT anmelden“ braucht einen Browser auf diesem Geraet – auf diesem Fernseher ist keiner installiert. " +
                        "Nutze hier den API-Schluessel (per QR-Code bequem am Handy eingeben) oder die KI-Empfehlungen am Handy/PC.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
}
