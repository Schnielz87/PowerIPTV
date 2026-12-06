package com.poweriptv.app

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.poweriptv.app.data.ContentSource
import com.poweriptv.app.data.ContentType
import com.poweriptv.app.data.Episode
import com.poweriptv.app.data.Profile
import com.poweriptv.app.data.ProfileType
import com.poweriptv.app.link.LinkClient
import com.poweriptv.app.link.SyncCore
import com.poweriptv.app.link.SyncData
import com.poweriptv.app.link.SyncEpisode
import com.poweriptv.app.link.SyncLists
import com.poweriptv.app.link.SyncReply
import com.poweriptv.app.link.SyncRequest
import com.poweriptv.app.link.SyncResume
import com.poweriptv.app.link.toContent
import com.poweriptv.app.link.toSync

/**
 * "Synchronisieren": Favoriten, eigene Listen und Weiterschauen mit allen Geraeten im Heimnetz abgleichen,
 * auf denen derselbe Zugang (Server + Benutzer + Passwort bzw. M3U-Link) eingerichtet ist.
 */
class SyncManager(private val c: AppContainer) {
    private val lock = Any()

    /** Lokale M3U-Dateien haben keine gemeinsame Kennung -> nicht abgleichbar. */
    fun canSync(p: Profile) = p.type != ProfileType.M3U_FILE && (p.username.isNotBlank() || p.m3uUrl.isNotBlank())

    fun key(p: Profile) = SyncCore.accountKey(p.serverUrl, p.username, p.password, p.m3uUrl)

    private fun sourceFor(p: Profile): ContentSource = c.source?.takeIf { it.profile.id == p.id } ?: c.createSource(p)

    fun export(p: Profile): SyncData {
        val src = sourceFor(p)
        val resume = c.history.itemsFor(p.id).mapNotNull { item ->
            when (item.type) {
                ContentType.MOVIE -> {
                    val url = src.streamUrl(item)
                    val ts = c.resume.changedAt(url).takeIf { it > 0 } ?: return@mapNotNull null
                    SyncResume(item.key, c.resume.get(url), c.resume.duration(url), ts, c.resume.isWatched(url), item.toSync())
                }
                ContentType.SERIES -> {
                    val sts = c.resume.seriesChangedAt(item.key)
                    val last = c.resume.lastEpisode(item.key)
                    val epTs = last?.let { c.resume.changedAt(it.first) } ?: 0L
                    val ts = maxOf(sts, epTs).takeIf { it > 0 } ?: return@mapNotNull null
                    SyncResume(
                        item.key, last?.let { c.resume.get(it.first) } ?: 0L, last?.let { c.resume.duration(it.first) } ?: 0L, ts, false,
                        item.toSync(), last?.let { SyncLists.episodeFromUrl(it.first, it.second) },
                    )
                }
                ContentType.LIVE -> null
            }
        }
        // Zuletzt gesehen (auch Sender) mit Zeitpunkt; ohne Zeitpunkt (aus aelteren Versionen) nach Reihenfolge
        val stamps = c.history.stamps(p.id)
        val now = System.currentTimeMillis()
        val history = c.history.itemsFor(p.id)
        val recent = history.mapIndexed { i, item ->
            com.poweriptv.app.link.SyncRecent(item.key, stamps[item.key]?.takeIf { it > 0 } ?: (now - 86_400_000L - i * 60_000L), false, item.toSync())
        } + stamps.filter { (k, v) -> v < 0 && history.none { it.key == k } }.map { (k, v) -> com.poweriptv.app.link.SyncRecent(k, -v, true) }
        return SyncData(lists = c.favorites.exportSync(p.id), resume = resume, recent = recent)
    }

    private fun episodeUrl(src: ContentSource, e: SyncEpisode): String =
        if (e.id.startsWith("http")) e.id
        else src.episodeUrl(Episode(e.id, e.title, e.season, e.num, e.ext, null, null, null))

    /** Zusammengefuehrten Stand uebernehmen; Weiterschauen nur, wo das andere Geraet neuer ist. */
    fun apply(p: Profile, merged: SyncData, before: SyncData) {
        c.favorites.applySync(p.id, merged.lists)
        val src = sourceFor(p)
        val local = before.resume.associate { it.k to it.ts }
        val added = mutableListOf<Pair<Long, com.poweriptv.app.data.ContentItem>>()
        // Der Zeitstand haengt hier an der Film-Adresse inkl. Dateiendung (.mkv/.mp4). Fehlt die Endung beim anderen
        // Geraet, die eigene aus Verlauf bzw. Katalog nehmen – sonst wuerde der Film doch wieder von vorne starten.
        val known = c.history.itemsFor(p.id).associateBy { it.key }
        val catalogExt: Map<String, String?> by lazy {
            runCatching {
                kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(20_000) { src.items(ContentType.MOVIE, null) } }
            }.getOrNull()?.associate { it.key to it.containerExtension }.orEmpty()
        }
        merged.resume.forEach { r ->
            if (r.ts <= (local[r.k] ?: 0L)) return@forEach
            val synced = r.item?.toContent() ?: return@forEach
            val item = known[synced.key]?.takeIf { synced.type != ContentType.MOVIE || it.containerExtension != null }
                ?: if (synced.type == ContentType.MOVIE && synced.url == null && synced.containerExtension == null)
                    synced.copy(containerExtension = catalogExt[synced.key]) else synced
            when (item.type) {
                ContentType.MOVIE -> {
                    c.resume.applySynced(src.streamUrl(item), r.pos, r.dur, r.done, r.ts)
                    if (r.pos > 0 && !r.done) added += r.ts to item
                }
                ContentType.SERIES -> {
                    val ep = r.ep
                    val url = ep?.let { episodeUrl(src, it) }
                    c.resume.applySyncedSeries(item.key, url, ep?.let { SyncLists.episodeLabel(it) }.orEmpty(), r.ts)
                    if (url != null) {
                        if (r.pos > 0) c.resume.applySynced(url, r.pos, r.dur, false, r.ts)
                        added += r.ts to item
                    }
                }
                ContentType.LIVE -> Unit
            }
        }
        c.history.addSynced(p.id, added.sortedByDescending { it.first }.map { it.second })
        // Startseite "Zuletzt gesehen" (Filme, Serien, Sender) wie auf den anderen Geraeten
        c.history.applySyncedRecent(p.id, merged.recent) { it.toContent() }
    }

    /** Server-Seite (/portiva/sync, Hintergrund-Thread). null = Benutzer hier nicht eingerichtet. */
    fun handle(req: SyncRequest): SyncReply? {
        val p = c.profiles.profiles.value.firstOrNull { canSync(it) && key(it) == req.account } ?: run {
            com.poweriptv.app.util.DiagLog.log("Sync", "Anfrage von „${req.from}“: dieser Benutzer ist hier nicht eingerichtet")
            return null
        }
        val merged = synchronized(lock) {
            val before = export(p)
            SyncCore.merge(before, req.data).also { apply(p, it, before) }
        }
        if (req.from.isNotBlank()) Handler(Looper.getMainLooper()).post {
            Toast.makeText(c.app, "Favoriten & Weiterschauen mit „${req.from}“ synchronisiert", Toast.LENGTH_SHORT).show()
        }
        return SyncReply(true, merged, c.deviceName(), tmdb = c.ageRatings.apiKey()?.takeIf { it.isNotBlank() && it.length <= 40 })
    }

    /** Aenderungen beim letzten Abgleich (neu/aktualisiert + entfernt). */
    @Volatile var lastChanges = 0
        private set
    @Volatile private var lastAuto = 0L

    /**
     * Automatisch abgleichen (beim Oeffnen/Zurueckkehren in die App, hoechstens alle 5 Minuten), damit die Geraete
     * auch ohne Knopfdruck auf demselben Stand sind – sobald zwei Geraete gleichzeitig an sind. Still; nur wenn sich
     * etwas geaendert hat, kommt eine kurze Meldung.
     */
    fun autoSync() {
        val p = c.source?.profile ?: return
        if (!canSync(p)) return
        val now = System.currentTimeMillis()
        if (now - lastAuto < 5 * 60_000L) return
        lastAuto = now
        Thread {
            var msg = runCatching { syncAll(p) }.getOrNull()
            // Marvel-Variante: einmaliger Umbau der Liste "Marvel", danach gleich an die anderen Geraete verteilen
            if (runCatching { synchronized(lock) { MarvelMigration.runIfNeeded(c) } }.getOrDefault(false)) {
                msg = runCatching { syncAll(p) }.getOrNull()
            }
            if (msg == null) return@Thread
            if (lastChanges > 0) Handler(Looper.getMainLooper()).post {
                Toast.makeText(c.app, msg.lineSequence().take(2).joinToString(" "), Toast.LENGTH_LONG).show()
            }
        }.apply { isDaemon = true }.start()
    }

    /** Mit allen gefundenen Geraeten abgleichen (blockierend, im Hintergrund aufrufen). Liefert die Meldung. */
    fun syncAll(p: Profile, progress: (String) -> Unit = {}): String {
        lastChanges = 0
        if (!canSync(p)) return "Mit einer lokalen M3U-Datei ist kein Abgleich möglich."
        progress("Suche Geräte im Heimnetz …")
        val devices = LinkClient.discover(c.link.port, extraHosts = c.settings.linkHosts())
        if (devices.isEmpty()) return "Kein anderes Gerät mit Portiva gefunden.\nIm gleichen WLAN? Portiva dort geöffnet?"
        val done = mutableListOf<String>()
        val failed = mutableListOf<String>()
        var added = 0
        var removed = 0
        devices.forEach { d ->
            progress("Gleiche ab mit „${d.name}“ …")
            val reply = synchronized(lock) {
                val before = export(p)
                val r = LinkClient.sync(d, SyncRequest(key(p), before, c.deviceName()))
                val data = r.data
                if (r.ok && data != null) {
                    r.tmdb?.let { if (!c.ageRatings.hasApiKey()) c.ageRatings.setApiKey(it) }
                    val merged = SyncCore.merge(before, data)
                    apply(p, merged, before)
                    val (a, b) = SyncCore.changes(before, merged)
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
        lastChanges = added + removed
        com.poweriptv.app.util.DiagLog.log("Sync", "${devices.size} Geräte gefunden (${devices.joinToString { "${it.name} ${it.platform}" }}), abgeglichen: ${done.size}, Fehler: ${failed.joinToString("; ")}")
        return buildString {
            if (done.isEmpty()) append("Kein Gerät mit diesem Benutzer gefunden.\nAuf dem anderen Gerät muss derselbe Zugang eingerichtet und Portiva geöffnet sein.")
            else {
                append("Synchronisiert mit ${done.joinToString(", ")}.")
                append(if (added == 0 && removed == 0) "\nAlles war schon aktuell." else "\n$added neu oder aktualisiert, $removed entfernt.")
            }
            if (failed.isNotEmpty()) append("\n\nNicht geklappt: ${failed.joinToString("; ")}")
        }
    }
}
