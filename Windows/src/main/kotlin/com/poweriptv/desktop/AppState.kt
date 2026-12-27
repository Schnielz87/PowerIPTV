package com.poweriptv.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.WindowState
import com.poweriptv.app.data.ContentItem
import com.poweriptv.app.data.ContentType
import com.poweriptv.app.data.Episode
import com.poweriptv.app.data.Profile
import com.poweriptv.desktop.data.DiskCachedSource
import com.poweriptv.desktop.data.LibraryStore
import com.poweriptv.desktop.data.ProfileStore
import com.poweriptv.desktop.data.SettingsStore
import com.poweriptv.desktop.data.WatchEntry
import com.poweriptv.desktop.data.createSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data class Browse(val type: ContentType) : Screen
    data object Favorites : Screen
    data object Search : Screen
    data object Settings : Screen
    data object Profiles : Screen
    data object Epg : Screen
    data object Recordings : Screen
    data object Downloads : Screen
    data object Recommendations : Screen
    data object Mediathek : Screen
    data object Parental : Screen
    data object Vpn : Screen
    data object MultiView : Screen
    data object Update : Screen
    data class Detail(val item: ContentItem) : Screen
}

/** Was der Player abspielen soll – inkl. Kontext fuer Senderwechsel und naechste Folge. */
data class PlayRequest(
    val item: ContentItem,
    val url: String,
    val title: String,
    val subtitle: String? = null,
    val startAt: Long = 0L,
    /** Serien: aktuelle Episode und alle Episoden (fuer "Naechste Folge"). */
    val episode: Episode? = null,
    val episodes: List<Episode> = emptyList(),
    val seriesCover: String? = null,
    /** Live: Sender der aktuellen Liste (fuer Senderwechsel). */
    val channels: List<ContentItem> = emptyList(),
    /** Catch-up/Timeshift einer vergangenen Sendung: spulbar wie ein Film. */
    val catchup: Boolean = false,
) {
    val isLive: Boolean get() = item.type == ContentType.LIVE && !catchup
}

class AppState(val window: WindowState) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val settings = SettingsStore()
    val profiles = ProfileStore()

    var profile by mutableStateOf<Profile?>(null); private set
    var source by mutableStateOf<DiskCachedSource?>(null); private set
    var library by mutableStateOf<LibraryStore?>(null); private set

    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()
    /** Schluessel fuer den gemerkten Seitenstand: Position im Verlauf + Seite. */
    val screenKey: String get() = "${stack.lastIndex}|${stack.last()}"
    val canGoBack: Boolean get() = stack.size > 1

    var playing by mutableStateOf<PlayRequest?>(null)
    /** Zuletzt gewaehlte Kategorie je Bereich (bleibt beim Hin- und Herwechseln erhalten). */
    val selectedCategory = androidx.compose.runtime.mutableStateMapOf<ContentType, String>()
    /** Filter & Sortierung je Bereich (bleiben erhalten, wie Android). */
    val browseFilters = androidx.compose.runtime.mutableStateMapOf<ContentType, com.poweriptv.app.ui.components.ContentFilter>()
    val categoryPrefs = com.poweriptv.desktop.data.CategoryPrefsStore()
    /** Programmfuehrer (XMLTV) – gleicher Lader wie in der Android-App. */
    val epg = com.poweriptv.app.data.EpgRepository(
        { java.io.File(com.poweriptv.desktop.data.AppDirs.cache, "epg") },
        { com.poweriptv.desktop.data.Http },
    ) {
        // "relaxed": unbekannte HTML-Zeichen wie &nbsp; in Anbieter-Programmdateien brechen sonst das ganze EPG ab
        org.kxml2.io.KXmlParser().apply { setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
    }
    val reminders = com.poweriptv.desktop.data.ReminderStore()

    // --- Dienste wie in der Android-App (zum grossen Teil derselbe Code) ---
    val parentalStore = com.poweriptv.desktop.data.JsonKeyValueStore("parental")
    val parental = com.poweriptv.app.parental.ParentalControl(parentalStore)
    val ai = com.poweriptv.app.ai.AiRecommender(
        { com.poweriptv.desktop.data.Http }, com.poweriptv.desktop.data.DesktopSecretStore,
        { settings.value.aiModel }, { settings.value.aiBaseUrl },
        { p, t, c -> parental.lockedIds(p, t, c) }, com.poweriptv.desktop.data.AppJson,
        chatGpt = com.poweriptv.app.ai.ChatGptAuth(
            { com.poweriptv.desktop.data.Http }, com.poweriptv.desktop.data.DesktopSecretStore, com.poweriptv.desktop.data.AppJson, scope,
            openBrowser = { url -> runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } },
        ),
    )
    val ageRatings = com.poweriptv.app.data.AgeRatingRepository({ com.poweriptv.desktop.data.Http }, com.poweriptv.desktop.data.DesktopSecretStore, com.poweriptv.desktop.data.AppJson)
    /** Mediatheken ARD/ZDF/Arte & Co. (MediathekView-Datenbank). */
    val mediathek = com.poweriptv.app.data.MediathekClient({ com.poweriptv.desktop.data.Http }, com.poweriptv.desktop.data.AppJson)
    val vpn = com.poweriptv.desktop.data.DesktopVpn(settings)
    val recordings = com.poweriptv.desktop.data.DesktopRecordings { recordingDir() }
    val downloads: com.poweriptv.app.download.DownloadRepository = com.poweriptv.app.download.DownloadRepository(
        com.poweriptv.desktop.data.AppDirs.file("downloads.json"), downloadDir(), com.poweriptv.desktop.data.AppJson,
        { com.poweriptv.desktop.data.Http }, { downloadConnections() },
    ) { startDownloadWorker() }
    val backup = com.poweriptv.desktop.data.BackupManager(profiles, settings, categoryPrefs, parentalStore)
    /** Updates direkt von GitHub (alle 24 h pruefen). */
    val updates = com.poweriptv.desktop.data.DesktopUpdates(scope, AppVersion)

    fun videosDir(): java.io.File = java.io.File(System.getProperty("user.home"), "Videos/Portiva")
    fun downloadDir(): java.io.File = settings.value.downloadDir.takeIf { it.isNotBlank() }?.let { java.io.File(it) } ?: java.io.File(videosDir(), "Downloads")
    fun recordingDir(): java.io.File = settings.value.recordingDir.takeIf { it.isNotBlank() }?.let { java.io.File(it) } ?: java.io.File(videosDir(), "Aufnahmen")

    /** Erlaubte gleichzeitige Verbindungen des Zugangs (Xtream max_connections; null = unbekannt). */
    @Volatile var maxConnections: Int? = null

    /** Wie Android: automatisch nach Account-Limit (max. 4), sonst Einstellung. */
    private fun downloadConnections(): Int {
        val set = settings.value.downloadConnections
        if (set > 0) return set
        val free = (maxConnections ?: 1) - recordings.running().size - (if (playing != null) 1 else 0)
        return free.coerceIn(1, 4)
    }

    private var downloadJob: kotlinx.coroutines.Job? = null
    private fun startDownloadWorker() {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch(Dispatchers.IO) {
            while (true) {
                val next = downloads.nextQueued() ?: break
                downloads.run(next) {}
            }
        }
    }

    /** Sleep-Timer (Ende der Wiedergabe, 0 = aus) und zuletzt gesehener Sender (Zap zurueck). */
    var sleepUntil by mutableStateOf(0L)
    var lastChannel: ContentItem? = null
    /** Mehrfachbildschirm aus dem Player: dieser Sender kommt ins erste Fenster. */
    var multiViewStart: ContentItem? = null
    var refreshing by mutableStateOf(false); private set
    var refreshError by mutableStateOf<String?>(null); private set
    /** Wird bei jeder Aktualisierung erhoeht, damit Listen neu laden. */
    var dataVersion by mutableStateOf(0); private set

    /** Faellige EPG-Erinnerung (Dialog "Sendung beginnt gleich"). */
    var dueReminder by mutableStateOf<com.poweriptv.desktop.data.Reminder?>(null)

    // (muss VOR init stehen: init ruft activate() auf, das den Cache leert)
    // --- Kurz-EPG je Sender (Xtream get_short_epg) – fuer die Live-TV-Kacheln, wenn der Programmfuehrer den Sender nicht kennt ---
    val shortEpgCache = androidx.compose.runtime.mutableStateMapOf<String, List<com.poweriptv.app.data.EpgEntry>>()
    private val shortEpgAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val shortEpgLimit = kotlinx.coroutines.sync.Semaphore(4)

    /** Muss das Kurz-EPG fuer diesen Sender (neu) geholt werden? Hoechstens alle 20 Minuten je Sender. */
    fun needsShortEpg(item: ContentItem, now: Long = System.currentTimeMillis()): Boolean {
        val at = shortEpgAt[item.key] ?: return true
        if (now - at < 20 * 60_000L) return false
        return shortEpgCache[item.key].orEmpty().none { now >= it.start && now < it.end }
    }

    /** Kurz-EPG im Hintergrund holen. Laeuft unabhaengig von der Kachel weiter (wird beim Neuaufbau der Liste nicht abgebrochen). */
    fun requestShortEpg(item: ContentItem) {
        val src = source ?: return
        if (!needsShortEpg(item)) return
        shortEpgAt[item.key] = System.currentTimeMillis()
        scope.launch {
            val list = shortEpgLimit.withPermit {
                kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { src.shortEpg(item) }.getOrDefault(emptyList()) }
            }
            if (source === src) shortEpgCache[item.key] = list
        }
    }

    init {
        // Erinnerungen pruefen (alle 30 s): Windows-Benachrichtigung + Hinweis in der App
        scope.launch {
            while (true) {
                reminders.takeDue().forEach { r ->
                    val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY).format(java.util.Date(r.start))
                    com.poweriptv.desktop.data.DesktopNotifier.show("Gleich auf ${r.channelName}", "${r.title} – um $time")
                    dueReminder = r
                }
                kotlinx.coroutines.delay(30_000)
            }
        }
        com.poweriptv.desktop.data.NetConfig.userAgent = settings.value.userAgent
        com.poweriptv.desktop.data.NetConfig.allowed = { !settings.value.vpnRequired || vpn.isProtected() }
        // Netzwerk/VPN ins Protokoll (nur Adapternamen, keine Adressen) – z.B. um "VPN aktiv" nachvollziehen zu koennen
        scope.launch(Dispatchers.IO) {
            runCatching {
                val found = vpn.detectedVpnAdapters()
                com.poweriptv.app.util.DiagLog.log("VPN", if (found.isEmpty()) "Kein VPN-Adapter aktiv" else "Aktiver VPN-Adapter: ${found.joinToString()}")
                com.poweriptv.app.util.DiagLog.log("Netz", "Eingeschaltete Adapter: ${vpn.adapterSummary()}")
            }
        }
        scope.launch { settings.state.collect { com.poweriptv.desktop.data.NetConfig.userAgent = it.userAgent } }
        if (settings.value.vpnAutoConnect && vpn.hasConfig.value && !vpn.isProtected()) scope.launch { vpn.connect() }
        updates.startAutoCheck()
        // Playlist + TV-Guide alle 24 h automatisch aktualisieren – auch wenn die App laenger offen ist
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(3600_000L)
                if (source?.isStale() == true) refresh()
            }
        }
        // Unterbrochene Downloads weiterlaufen lassen
        if (downloads.nextQueued() != null) startDownloadWorker()
        // Favoriten, Listen und Weiterschauen automatisch mit anderen Geraeten abgleichen
        startAutoSync()
        val last = settings.value.lastProfileId
        val p = profiles.profiles.value.firstOrNull { it.id == last } ?: profiles.profiles.value.firstOrNull()
        if (p != null) activate(p) else stack[0] = Screen.Profiles
    }

    fun activate(p: Profile) {
        profile = p
        shortEpgCache.clear(); shortEpgAt.clear()
        val lib = LibraryStore(p.id) { item -> parental.isAdultItem(p.id, item) }.also { it.purgeHistory() }
        source = DiskCachedSource(createSource(p) { settings.value.liveFormat })
        maxConnections = null
        source?.let { src ->
            scope.launch(Dispatchers.IO) {
                maxConnections = runCatching { src.accountInfo()?.maxConnections?.toIntOrNull() }.getOrNull()
                // Kategorien fuer die Kindersicherung kennen (Erwachsenen-Kategorien auch bei Einzeltiteln erkennen)
                ContentType.entries.forEach { t -> runCatching { parental.register(src.profile.id, t, src.categories(t)) } }
                // Erwachseneninhalte nie in "Zuletzt gesehen" (auch alte Eintraege entfernen)
                lib.purgeHistory()
            }
        }
        library = lib
        settings.update { it.copy(lastProfileId = p.id) }
        stack.clear(); stack += Screen.Home
        selectedCategory.clear()
        dataVersion++
        epg.clear()
        if (source?.isStale() == true) refresh() else loadEpg()
    }

    /** Kein Zugang mehr vorhanden -> Einrichtung. */
    fun deactivate() {
        profile = null; source = null; library = null
        stack.clear(); stack += Screen.Profiles
    }

    fun navigate(s: Screen, replace: Boolean = false) {
        if (replace || isTopLevel(s)) {
            stack.clear()
            if (s != Screen.Home && profile != null) stack += Screen.Home
        }
        if (stack.lastOrNull() != s) stack += s
    }

    private fun isTopLevel(s: Screen) = s !is Screen.Detail

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun refresh() {
        val src = source ?: return
        if (refreshing) return
        refreshing = true; refreshError = null
        scope.launch {
            runCatching { kotlinx.coroutines.withContext(Dispatchers.IO) { src.refreshAll() } }
                .onFailure { refreshError = it.message ?: "Unbekannter Fehler" }
            refreshing = false
            dataVersion++
            loadEpg(force = true)
        }
    }

    /** Nach dem Wiederherstellen: Zugang und Daten neu laden. */
    fun reloadAfterRestore() {
        val p = profiles.profiles.value.firstOrNull { it.id == settings.value.lastProfileId } ?: profile ?: profiles.profiles.value.firstOrNull()
        p?.let { activate(it) }
    }

    fun loadEpg(force: Boolean = false) {
        val src = source ?: return
        scope.launch(Dispatchers.IO) {
            epg.ensureLoaded(src, force)
            when (val st = epg.state.value) {
                is com.poweriptv.app.data.EpgState.Ready -> com.poweriptv.app.util.DiagLog.log("EPG", "Geladen: ${st.channels} Sender, ${st.programmes} Sendungen")
                is com.poweriptv.app.data.EpgState.Error -> com.poweriptv.app.util.DiagLog.log("EPG", "Fehler: ${st.message}")
                else -> Unit
            }
        }
    }

    /** Aufnahme oder Download vom PC abspielen. */
    fun playFile(title: String, file: java.io.File, subtitle: String? = null) {
        val item = ContentItem("file:" + file.absolutePath.hashCode(), title, ContentType.MOVIE)
        playing = PlayRequest(item, file.toURI().toString(), title, subtitle = subtitle, catchup = true)
    }

    /** Kostenloser Pluto-TV-Sender (z.B. DAZN Darts): Sitzung holen, dann als Live-Sender abspielen. */
    fun playPluto(ch: com.poweriptv.app.free.PlutoTv.Channel) {
        scope.launch {
            val url = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { com.poweriptv.app.free.PlutoTv.streamUrl(ch) } }
            url.onSuccess { u ->
                val item = ContentItem("pluto:" + ch.id, ch.title, ContentType.LIVE, url = u)
                playing = PlayRequest(item, u, ch.title)
            }.onFailure { com.poweriptv.app.util.DiagLog.log("Pluto", "${ch.title} nicht erreichbar: ${it.message}") }
        }
    }

    /** Vergangene Sendung (Catch-up) oder laufende von Beginn an (Timeshift). */
    fun playCatchup(channel: ContentItem, title: String, url: String) {
        playing = PlayRequest(channel, url, channel.name, subtitle = "$title (Catch-up)", catchup = true)
    }

    /** Sender zur Erinnerung suchen und abspielen. */
    fun playReminder(r: com.poweriptv.desktop.data.Reminder) {
        val src = source ?: return
        scope.launch {
            val ch = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { src.items(ContentType.LIVE, null) }.getOrDefault(emptyList()).firstOrNull { it.key == r.channelKey || it.name == r.channelName }
            }
            ch?.let { play(it) }
        }
    }

    // --- Wiedergabe ---

    /** Kindersicherung: gesperrter Titel -> PIN abfragen, danach abspielen. */
    var pinRequest by mutableStateOf<(() -> Unit)?>(null)
    /** Dialog „Zu Liste hinzufuegen“. */
    var listPickerFor by mutableStateOf<ContentItem?>(null)

    fun withPin(item: ContentItem?, action: () -> Unit) {
        val pid = profile?.id
        if (item != null && pid != null && parental.isItemBlocked(pid, item)) pinRequest = action else action()
    }

    fun play(item: ContentItem, channels: List<ContentItem> = emptyList(), startAt: Long? = null) {
        val pid = profile?.id
        if (pid != null && parental.isItemBlocked(pid, item)) { pinRequest = { play(item, channels, startAt) }; return }
        val src = source ?: return
        val lib = library ?: return
        if (item.type == ContentType.LIVE) playing?.item?.takeIf { it.type == ContentType.LIVE && it.key != item.key }?.let { lastChannel = it }
        val url = item.url ?: runCatching { src.streamUrl(item) }.getOrNull() ?: return
        val start = startAt ?: if (item.type == ContentType.MOVIE) lib.position(item.key) else 0L
        if (item.type == ContentType.LIVE) lib.addHistory(WatchEntry(item))
        playing = PlayRequest(item, url, item.name, startAt = start, channels = channels)
    }

    fun playEpisode(series: ContentItem, episode: Episode, episodes: List<Episode>, cover: String?, startAt: Long? = null) {
        val pid = profile?.id
        if (pid != null && parental.isItemBlocked(pid, series)) { pinRequest = { playEpisode(series, episode, episodes, cover, startAt) }; return }
        val src = source ?: return
        val lib = library ?: return
        val url = episode.directUrl ?: src.episodeUrl(episode)
        val start = startAt ?: lib.position(LibraryStore.episodeKey(episode.id))
        playing = PlayRequest(
            item = series, url = url, title = series.name,
            subtitle = "S${episode.season} · E${episode.episodeNum} – ${episode.title}",
            startAt = start, episode = episode, episodes = episodes, seriesCover = cover,
        )
    }

    // --- Vollbild: eigenes randloses Fenster ueber den ganzen Bildschirm (ohne Titel- und Taskleiste) ---
    private var fullscreenState by mutableStateOf(false)
    /** Hauptfenster (fuer den Bildschirm, auf dem das Vollbild erscheinen soll). */
    var mainWindow: java.awt.Window? = null

    fun toggleFullscreen() = setFullscreen(!fullscreenState)

    fun setFullscreen(on: Boolean) { fullscreenState = on }

    val isFullscreen: Boolean get() = fullscreenState

    // --- Player: bleibt beim Wechsel zwischen Fenster und Vollbild erhalten (Stream laeuft weiter) ---
    var player: com.poweriptv.desktop.player.PlayerController? = null; private set
    var playerAspect by mutableStateOf(settings.value.aspect)

    fun playerController(): com.poweriptv.desktop.player.PlayerController =
        player ?: com.poweriptv.desktop.player.PlayerController(settings.value.networkCaching, settings.value.hardwareDecoding)
            .apply {
                diagName = "Player"
                setVolumeTo(settings.value.volume)
                tuning = { settings.value.sharpen } // Bildschaerfe (wie Android)
            }.also { player = it }

    // ---------- Portiva Link (Zugang uebertragen, Wiedergabe weitergeben) – wie Android ----------
    val linkPairCode = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val linkReceived = kotlinx.coroutines.flow.MutableStateFlow<Profile?>(null)
    val link = com.poweriptv.app.link.LinkService(
        deviceName = { deviceName() }, platform = "windows",
        onPlay = { receivePlay(it) }, onPair = { receivePair(it) },
        onSync = { handleSync(it) },
    ).also { it.start() }

    // ---------- Synchronisieren (Favoriten, Listen, Weiterschauen) – wie Android ----------
    private val syncLock = Any()
    /** Kurze Meldung, nachdem ein anderes Geraet hier abgeglichen hat. */
    var syncNotice by mutableStateOf<String?>(null)

    fun canSync(p: Profile) = p.type != com.poweriptv.app.data.ProfileType.M3U_FILE && (p.username.isNotBlank() || p.m3uUrl.isNotBlank())
    private fun syncKey(p: Profile) = com.poweriptv.app.link.SyncCore.accountKey(p.serverUrl, p.username, p.password, p.m3uUrl)
    private fun libraryFor(p: Profile): LibraryStore = library?.takeIf { profile?.id == p.id } ?: LibraryStore(p.id) { parental.isAdultItem(p.id, it) }

    private fun handleSync(req: com.poweriptv.app.link.SyncRequest): com.poweriptv.app.link.SyncReply? {
        val p = profiles.profiles.value.firstOrNull { canSync(it) && syncKey(it) == req.account } ?: return null
        val merged = synchronized(syncLock) {
            val lib = libraryFor(p)
            val before = lib.exportSync()
            com.poweriptv.app.link.SyncCore.merge(before, req.data).also { lib.applySync(it, before) }
        }
        if (req.from.isNotBlank()) syncNotice = "Favoriten & Weiterschauen mit „${req.from}“ synchronisiert"
        return com.poweriptv.app.link.SyncReply(true, merged, deviceName(), tmdb = ageRatings.apiKey()?.takeIf { it.isNotBlank() && it.length <= 40 })
    }

    @Volatile private var lastSyncChanges = 0

    /** Automatisch abgleichen: kurz nach dem Start und dann alle 10 Minuten (still, Meldung nur bei Aenderungen). */
    private fun startAutoSync() {
        scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(20_000)
            while (true) {
                val msg = runCatching { syncAll() }.getOrNull()
                if (msg != null && lastSyncChanges > 0) syncNotice = msg.lineSequence().take(2).joinToString(" ")
                kotlinx.coroutines.delay(10 * 60_000L)
            }
        }
    }

    /** Mit allen Geraeten im Heimnetz abgleichen (blockierend). Liefert die Meldung fuer die Oberflaeche. */
    fun syncAll(progress: (String) -> Unit = {}): String {
        lastSyncChanges = 0
        val p = profile ?: return "Kein Zugang ausgewählt"
        if (!canSync(p)) return "Mit einer lokalen M3U-Datei ist kein Abgleich möglich."
        progress("Suche Geräte im Heimnetz …")
        val devices = com.poweriptv.app.link.LinkClient.discover(link.port, extraHosts = settings.value.linkHosts)
        if (devices.isEmpty()) { com.poweriptv.app.util.DiagLog.log("Sync", "Kein anderes Gerät gefunden"); return "Kein anderes Gerät mit PowerIPTV gefunden.\nIm gleichen Netzwerk? PowerIPTV dort geöffnet?" }
        val done = mutableListOf<String>(); val failed = mutableListOf<String>()
        var added = 0; var removed = 0
        devices.forEach { d ->
            progress("Gleiche ab mit „${d.name}“ …")
            val reply = synchronized(syncLock) {
                val lib = libraryFor(p)
                val before = lib.exportSync()
                val r = com.poweriptv.app.link.LinkClient.sync(d, com.poweriptv.app.link.SyncRequest(syncKey(p), before, deviceName()))
                val data = r.data
                if (r.ok && data != null) {
                    r.tmdb?.let { if (!ageRatings.hasApiKey()) ageRatings.setApiKey(it) }
                    val merged = com.poweriptv.app.link.SyncCore.merge(before, data)
                    lib.applySync(merged, before)
                    val (a, b) = com.poweriptv.app.link.SyncCore.changes(before, merged)
                    added += a; removed += b
                }
                r
            }
            when {
                reply.ok -> done += d.name
                reply.unknown -> Unit
                else -> failed += reply.error ?: d.name
            }
        }
        lastSyncChanges = added + removed
        com.poweriptv.app.util.DiagLog.log("Sync", "${devices.size} Geräte gefunden (${devices.joinToString { "${it.name} ${it.platform}" }}), abgeglichen: ${done.size}, Fehler: ${failed.joinToString("; ")}")
        return buildString {
            if (done.isEmpty()) append("Kein Gerät mit diesem Benutzer gefunden.\nAuf dem anderen Gerät muss derselbe Zugang eingerichtet und PowerIPTV geöffnet sein.")
            else {
                append("Synchronisiert mit ${done.joinToString(", ")}.")
                append(if (added == 0 && removed == 0) "\nAlles war schon aktuell." else "\n$added neu oder aktualisiert, $removed entfernt.")
            }
            if (failed.isNotEmpty()) append("\n\nNicht geklappt: ${failed.joinToString("; ")}")
        }
    }

    fun deviceName(): String = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() }?.let { "PC $it" } ?: "Windows-PC"

    /** Zugang von einem anderen Geraet speichern (gleicher Zugang wird aktualisiert). */
    fun importAccount(a: com.poweriptv.app.link.LinkAccount): Profile {
        val existing = profiles.profiles.value.firstOrNull {
            it.type.name == a.type && it.serverUrl.trimEnd('/') == a.serverUrl.trimEnd('/') && it.username == a.username && it.m3uUrl == a.m3uUrl
        }
        val p = com.poweriptv.app.link.LinkCodes.toProfile(a, existing?.id ?: java.util.UUID.randomUUID().toString())
        profiles.save(p)
        return p
    }

    private fun receivePair(p: com.poweriptv.app.link.LinkPair): Boolean {
        val code = linkPairCode.value ?: return false
        if (!com.poweriptv.app.link.LinkSecurity.sameCode(p.code, code)) return false
        linkPairCode.value = null
        linkReceived.value = importAccount(p.account)
        return true
    }

    private fun receivePlay(p: com.poweriptv.app.link.LinkPlay): Boolean {
        scope.launch {
            val item = ContentItem(id = "link:" + p.url.hashCode(), name = p.title, type = if (p.live) ContentType.LIVE else ContentType.MOVIE, logo = p.logo)
            closePlayer()
            playing = PlayRequest(item, p.url, p.title, subtitle = if (p.from.isNotBlank()) "Von „${p.from}“" else null, startAt = if (p.live) 0L else p.positionMs)
        }
        return true
    }

    /** Player schliessen: Einstellungen merken und VLC freigeben. */
    fun closePlayer() {
        player?.let { p -> settings.update { it.copy(volume = p.volume, aspect = playerAspect) }; p.release() }
        player = null
        playing = null
    }

    /** Startbildschirm nur einmal pro Programmstart. */
    var splashDone by mutableStateOf(System.getProperty("portiva.nosplash") != null)
}
