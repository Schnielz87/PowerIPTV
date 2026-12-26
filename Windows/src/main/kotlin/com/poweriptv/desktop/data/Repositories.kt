package com.poweriptv.desktop.data

import com.poweriptv.app.link.SyncData
import com.poweriptv.app.link.SyncEpisode
import com.poweriptv.app.link.SyncLists
import com.poweriptv.app.link.SyncMeta
import com.poweriptv.app.link.SyncResume
import com.poweriptv.app.link.toContent
import com.poweriptv.app.link.toSync
import com.poweriptv.app.data.ContentItem
import com.poweriptv.app.data.ContentType
import com.poweriptv.app.data.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** Zugaenge (Xtream / M3U). Passwoerter liegen DPAPI-verschluesselt auf der Platte. */
class ProfileStore {
    private val file = JsonFile(AppDirs.file("profiles.json"), ListSerializer(Profile.serializer())) { emptyList() }
    private val _profiles = MutableStateFlow(file.read().map { it.copy(password = SecretBox.open(it.password)) })
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    fun save(profile: Profile) {
        _profiles.update { list -> list.filterNot { it.id == profile.id } + profile }
        persist()
    }

    fun delete(id: String) {
        _profiles.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    private fun persist() = file.write(_profiles.value.map { it.copy(password = SecretBox.seal(it.password)) })
}

@Serializable
data class FavoriteList(val id: String, val name: String, val items: List<ContentItem> = emptyList())

@Serializable
data class DesktopSettings(
    val lastProfileId: String? = null,
    val introSound: Boolean = true,
    val volume: Int = 80,
    /** Bildformat: "fit" (Original), "fill" (Zoomen), "stretch" (Strecken). */
    val aspect: String = "fit",
    val hardwareDecoding: Boolean = true,
    /** Netzwerk-Puffer in ms (VLC). */
    val networkCaching: Int = 3000,
    /** Nicht mehr verwendet (Stabil-Modus entfernt) – bleibt, damit alte Einstellungsdateien lesbar bleiben. */
    val stableMode: String = "AUTO",
    /** Nicht mehr verwendet. */
    val stutterAt: Long = 0L,
    /** Per IP-Adresse eingetragene Portiva-Geraete (z.B. Enigma2-Receiver in anderem Netzbereich). */
    val linkHosts: List<String> = emptyList(),
    /** Bildschaerfe: OFF / LIGHT / STRONG. */
    val sharpen: String = "OFF",
    val autoNextEpisode: Boolean = true,
    val startFullscreen: Boolean = false,
    /** Bevorzugte Kategorie-Sprache (z.B. "DE"), leer = alle – wie in der Android-App. */
    val categoryLanguage: String = "",
    // --- wie Android: Netzwerk ---
    /** Live-Format bei Xtream: "ts" oder "m3u8". */
    val liveFormat: String = "ts",
    val userAgent: String = USER_AGENT,
    // --- Player ---
    /** Untertitel: KLEIN / NORMAL / GROSS / SEHR_GROSS und dunkler Hintergrund. */
    val subtitleSize: String = "NORMAL",
    val subtitleBackground: Boolean = false,
    /** Vorschaubilder beim Spulen: AUTO / ALWAYS / OFF. */
    val scrubPreview: String = "AUTO",
    /** Anbieter hat bei der Vorschau abgebrochen -> Automatik schaltet sie ab. */
    val scrubBlocked: Boolean = false,
    // --- Downloads & Aufnahmen ---
    /** Parallele Verbindungen pro Download (0 = automatisch nach Account-Limit). */
    val downloadConnections: Int = 0,
    val downloadDir: String = "",
    val recordingDir: String = "",
    // --- KI ---
    val aiModel: String = "gpt-4o-mini",
    val aiBaseUrl: String = "https://api.openai.com/v1",
    // --- VPN ---
    val vpnRequired: Boolean = false,
    val vpnAutoConnect: Boolean = false,
    val acceptExternalVpn: Boolean = true,
)

class SettingsStore {
    private val file = JsonFile(AppDirs.file("settings.json"), DesktopSettings.serializer()) { DesktopSettings() }
    private val _state = MutableStateFlow(file.read())
    val state: StateFlow<DesktopSettings> = _state.asStateFlow()
    val value: DesktopSettings get() = _state.value

    fun update(block: (DesktopSettings) -> DesktopSettings) {
        _state.update(block)
        file.write(_state.value)
    }
}

/** Ein Eintrag in "Weiterschauen" / "Zuletzt gesehen". */
@Serializable
data class WatchEntry(
    val item: ContentItem,
    /** Bei Serien: Episode, die zuletzt lief. */
    val episodeId: String? = null,
    val episodeTitle: String? = null,
    val season: Int? = null,
    val episodeNum: Int? = null,
    val episodeExt: String? = null,
    val position: Long = 0,
    val duration: Long = 0,
    val updated: Long = System.currentTimeMillis(),
) {
    val progress: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
}

/** Favoriten, Wiedergabe-Positionen, Verlauf und "gesehen"-Markierungen – je Zugang. */
private const val DEFAULT_LIST_ID = com.poweriptv.app.link.DEFAULT_LIST_ID

class LibraryStore(profileId: String, private val exclude: (ContentItem) -> Boolean = { false }) {
    private val favFile = JsonFile(AppDirs.file("favorites_$profileId.json"), ListSerializer(ContentItem.serializer())) { emptyList() }
    private val historyFile = JsonFile(AppDirs.file("history_$profileId.json"), ListSerializer(WatchEntry.serializer())) { emptyList() }
    private val posFile = JsonFile(AppDirs.file("positions_$profileId.json"), MapSerializer(String.serializer(), Long.serializer())) { emptyMap() }
    private val watchedFile = JsonFile(AppDirs.file("watched_$profileId.json"), ListSerializer(String.serializer())) { emptyList() }

    private val _favorites = MutableStateFlow(favFile.read())
    val favorites: StateFlow<List<ContentItem>> = _favorites.asStateFlow()

    private val _history = MutableStateFlow(historyFile.read())
    /** Neueste zuerst. */
    val history: StateFlow<List<WatchEntry>> = _history.asStateFlow()

    private val positions = posFile.read().toMutableMap()
    private val _watched = MutableStateFlow(watchedFile.read().toSet())
    val watched: StateFlow<Set<String>> = _watched.asStateFlow()

    fun isFavorite(item: ContentItem) = _favorites.value.any { it.key == item.key }

    fun toggleFavorite(item: ContentItem) {
        syncMeta.touch("I|$DEFAULT_LIST_ID|${item.key}", deleted = isFavorite(item))
        _favorites.update { list -> if (list.any { it.key == item.key }) list.filterNot { it.key == item.key } else listOf(item) + list }
        favFile.write(_favorites.value)
    }

    /** Merkt sich die Position (Film oder Episode) und fuehrt den Verlauf. */
    fun savePosition(key: String, position: Long, duration: Long, entry: WatchEntry) {
        val nearEnd = duration > 0 && (duration - position < 90_000 || position.toFloat() / duration > 0.95f)
        if (nearEnd) {
            positions.remove(key); markWatched(key, true)
        } else if (position > 10_000) {
            positions[key] = position
        }
        posFile.write(positions)
        addHistory(entry.copy(position = if (nearEnd) duration else position, duration = duration))
    }

    fun position(key: String): Long = positions[key] ?: 0L

    fun addHistory(entry: WatchEntry) {
        if (exclude(entry.item)) { purgeHistory(); return }  // Erwachseneninhalte nie in "Zuletzt gesehen"
        _history.update { list -> (listOf(entry.copy(updated = System.currentTimeMillis())) + list.filterNot { it.item.key == entry.item.key || exclude(it.item) }).take(200) }
        historyFile.write(_history.value)
    }

    /** Bereits gespeicherte Erwachseneninhalte aus dem Verlauf entfernen. */
    fun purgeHistory() {
        val before = _history.value
        val after = before.filterNot { exclude(it.item) }
        if (after.size != before.size) { _history.value = after; historyFile.write(after) }
    }

    fun removeHistory(item: ContentItem) {
        _history.update { list -> list.filterNot { it.item.key == item.key } }
        historyFile.write(_history.value)
        syncMeta.touch("H|${item.key}", deleted = true) // auch auf den anderen Geraeten entfernen
    }

    fun clearHistory(type: ContentType? = null) {
        val now = System.currentTimeMillis()
        _history.value.filter { type == null || it.item.type == type }.forEach { syncMeta.touch("H|${it.item.key}", deleted = true, at = now) }
        _history.update { list -> if (type == null) emptyList() else list.filterNot { it.item.type == type } }
        historyFile.write(_history.value)
    }

    fun markWatched(key: String, watched: Boolean) {
        _watched.update { if (watched) it + key else it - key }
        if (watched) positions.remove(key)
        watchedFile.write(_watched.value.toList())
        posFile.write(positions)
    }

    /** Laufende Filme/Serien, die noch nicht zu Ende sind. */
    fun continueWatching(): List<WatchEntry> = _history.value.filter { e ->
        e.item.type != ContentType.LIVE && e.duration > 0 && e.position > 10_000 && e.progress < 0.95f
    }

    // --- Eigene Listen (wie Android: Standard-Liste "Favoriten" + beliebig viele weitere) ---
    private val listsFile = JsonFile(AppDirs.file("lists_$profileId.json"), ListSerializer(FavoriteList.serializer())) { emptyList() }
    private val _lists = MutableStateFlow(listsFile.read())
    /** Eigene Listen (ohne die Standard-Favoriten). */
    val lists: StateFlow<List<FavoriteList>> = _lists.asStateFlow()

    fun createList(name: String): String {
        val id = java.util.UUID.randomUUID().toString()
        _lists.update { it + FavoriteList(id, name.trim().ifBlank { "Neue Liste" }) }
        listsFile.write(_lists.value)
        syncMeta.touch("L|$id")
        return id
    }

    fun renameList(id: String, name: String) {
        _lists.update { l -> l.map { if (it.id == id && name.isNotBlank()) it.copy(name = name.trim()) else it } }
        listsFile.write(_lists.value)
        if (name.isNotBlank()) syncMeta.touch("L|$id")
    }

    fun deleteList(id: String) {
        _lists.update { l -> l.filterNot { it.id == id } }
        listsFile.write(_lists.value)
        syncMeta.touch("L|$id", deleted = true)
    }

    fun isInList(id: String, item: ContentItem) = _lists.value.firstOrNull { it.id == id }?.items?.any { it.key == item.key } == true

    fun toggleInList(id: String, item: ContentItem) {
        syncMeta.touch("I|$id|${item.key}", deleted = isInList(id, item))
        _lists.update { l ->
            l.map {
                if (it.id != id) it
                else if (it.items.any { i -> i.key == item.key }) it.copy(items = it.items.filterNot { i -> i.key == item.key })
                else it.copy(items = listOf(item) + it.items)
            }
        }
        listsFile.write(_lists.value)
    }

    // --- Gelerntes Intro je Serie (Start, Ende in ms) ---
    private val introFile = JsonFile(AppDirs.file("intros_$profileId.json"), MapSerializer(String.serializer(), String.serializer())) { emptyMap() }
    private val intros = introFile.read().toMutableMap()

    fun setIntro(seriesKey: String, start: Long, end: Long) {
        intros[seriesKey] = "$start:$end"; introFile.write(intros)
    }

    // --- Gelernter Abspann je Serie: so viele ms vor Folgen-Ende beginnt er ---
    private val outroFile = JsonFile(AppDirs.file("outros_$profileId.json"), MapSerializer(String.serializer(), Long.serializer())) { emptyMap() }
    private val outros = outroFile.read().toMutableMap()

    fun setOutro(seriesKey: String, msBeforeEnd: Long) { outros[seriesKey] = msBeforeEnd; outroFile.write(outros) }
    fun outro(seriesKey: String): Long? = outros[seriesKey]

    fun intro(seriesKey: String): Pair<Long, Long>? {
        val (a, b) = intros[seriesKey]?.split(":")?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 } ?: return null
        return a to b
    }

    // --- Gelerntes fuer die ganze App (alle Zugaenge): nach Serienname + Jahr, wie Android ---
    fun intro(item: ContentItem): Pair<Long, Long>? = intro(item.key) ?: LearnedByName.intro(item)
    fun setIntro(item: ContentItem, start: Long, end: Long) { setIntro(item.key, start, end); LearnedByName.setIntro(item, start, end) }
    fun outro(item: ContentItem): Long? = outro(item.key) ?: LearnedByName.outro(item)
    fun setOutro(item: ContentItem, msBeforeEnd: Long) { setOutro(item.key, msBeforeEnd); LearnedByName.setOutro(item, msBeforeEnd) }

    // --- Synchronisieren (Favoriten, Listen, Weiterschauen) mit anderen Geraeten – Format wie Android ---
    private val syncFile = JsonFile(AppDirs.file("syncmeta_$profileId.json"), MapSerializer(String.serializer(), Long.serializer())) { emptyMap() }
    private val syncMeta = SyncMeta(load = { syncFile.read() }, store = { syncFile.write(it) })

    fun exportSync(): SyncData {
        val local = listOf(SyncLists.Local(DEFAULT_LIST_ID, "Favoriten", _favorites.value.map { it.toSync() })) +
            _lists.value.map { l -> SyncLists.Local(l.id, l.name, l.items.map { it.toSync() }) }
        val resume = _history.value.filter { it.item.type != ContentType.LIVE }.map { e ->
            val key = e.episodeId?.let { episodeKey(it) } ?: e.item.key
            SyncResume(
                e.item.key, e.position, e.duration, e.updated, key in _watched.value, e.item.toSync(),
                e.episodeId?.let { SyncEpisode(it, e.season ?: 0, e.episodeNum ?: 0, e.episodeTitle.orEmpty(), e.episodeExt) },
            )
        }
        // Zuletzt gesehen (Filme, Serien, Sender) fuer die Startseite + hier entfernte Eintraege
        val recent = _history.value.map { com.poweriptv.app.link.SyncRecent(it.item.key, it.updated, false, it.item.toSync()) } +
            syncMeta.all().filter { (k, v) -> v < 0 && k.startsWith("H|") && _history.value.none { e -> e.item.key == k.removePrefix("H|") } }
                .map { (k, v) -> com.poweriptv.app.link.SyncRecent(k.removePrefix("H|"), -v, true) }
        return SyncData(lists = SyncLists.export(local, syncMeta), resume = resume, recent = recent, learned = LearnedByName.export())
    }

    fun applySync(merged: SyncData, before: SyncData) {
        // Gelerntes Intro/Abspann gilt fuer die ganze App (nicht je Zugang)
        runCatching { LearnedByName.apply(merged.learned) }
        val (local, stamps) = SyncLists.apply(merged.lists)
        _favorites.value = local.firstOrNull { it.id == DEFAULT_LIST_ID }?.items.orEmpty().map { it.toContent() }
        favFile.write(_favorites.value)
        _lists.value = local.filter { it.id != DEFAULT_LIST_ID }.map { l -> FavoriteList(l.id, l.name, l.items.map { it.toContent() }) }
        listsFile.write(_lists.value)
        syncMeta.setAll(stamps)

        // Startseite "Zuletzt gesehen": neuere Eintraege anderer Geraete aufnehmen, dort entfernte hier entfernen
        if (merged.recent.isNotEmpty()) {
            val byKey = _history.value.associateBy { it.item.key }.toMutableMap()
            merged.recent.forEach { r ->
                val cur = byKey[r.k]
                if (r.del) {
                    if (cur != null && r.ts > cur.updated) byKey.remove(r.k)
                    syncMeta.touch("H|${r.k}", deleted = true, at = r.ts)
                } else if (cur == null) {
                    r.item?.let { byKey[r.k] = WatchEntry(it.toContent(), updated = r.ts) }
                } else if (r.ts > cur.updated) byKey[r.k] = cur.copy(updated = r.ts)
            }
            _history.value = byKey.values.filterNot { exclude(it.item) }.sortedByDescending { it.updated }.take(200)
            historyFile.write(_history.value)
        }

        val localTs = before.resume.associate { it.k to it.ts }
        val incoming = merged.resume.filter { r -> r.item != null && r.ts > (localTs[r.k] ?: 0L) }
        if (incoming.isEmpty()) return
        val entries = incoming.map { r ->
            val ep = r.ep
            val key = ep?.let { episodeKey(it.id) } ?: r.k
            if (r.done) { positions.remove(key); _watched.update { it + key } }
            else if (r.pos > 10_000) positions[key] = r.pos else positions.remove(key)
            WatchEntry(
                r.item!!.toContent(), ep?.id, ep?.title, ep?.season, ep?.num, ep?.ext,
                position = if (r.done) r.dur else r.pos, duration = r.dur, updated = r.ts,
            )
        }
        val keys = entries.map { it.item.key }.toSet()
        _history.value = (entries + _history.value.filterNot { it.item.key in keys })
            .filterNot { exclude(it.item) }.sortedByDescending { it.updated }.take(200)
        historyFile.write(_history.value)
        posFile.write(positions)
        watchedFile.write(_watched.value.toList())
    }

    /** Fuer Backup/Wiederherstellung. */
    fun rawPositions(): Map<String, Long> = positions.toMap()
    fun importPositions(map: Map<String, Long>) { positions.putAll(map); posFile.write(positions) }

    companion object {
        fun episodeKey(episodeId: String) = "EPISODE:$episodeId"
    }
}

@Serializable
private data class CategoryPrefsData(
    val hidden: Map<String, List<String>> = emptyMap(),
    val pinned: Map<String, List<String>> = emptyMap(),
)

/** Kategorien je Zugang und Bereich ausblenden oder oben anheften (wie Android). scope = "<profilId>|<Typ>". */
class CategoryPrefsStore {
    private val file = JsonFile(AppDirs.file("category_prefs.json"), CategoryPrefsData.serializer()) { CategoryPrefsData() }
    private var data = file.read()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun hidden(scope: String): Set<String> = data.hidden[scope].orEmpty().toSet()
    fun pinned(scope: String): List<String> = data.pinned[scope].orEmpty()

    fun setHidden(scope: String, id: String, hide: Boolean) {
        val set = hidden(scope).toMutableSet().apply { if (hide) add(id) else remove(id) }
        data = data.copy(hidden = data.hidden + (scope to set.toList()))
        if (hide) setPinned(scope, id, false) else save()
    }

    fun setPinned(scope: String, id: String, pin: Boolean) {
        val list = pinned(scope).filterNot { it == id }.let { if (pin) it + id else it }
        data = data.copy(pinned = data.pinned + (scope to list))
        save()
    }

    fun <T> arrange(scope: String, items: List<T>, id: (T) -> String): List<T> {
        val pins = pinned(scope)
        if (pins.isEmpty()) return items
        val byId = items.associateBy(id)
        return pins.mapNotNull { byId[it] } + items.filterNot { id(it) in pins }
    }

    private fun save() {
        file.write(data)
        _version.value++
    }

    /** Android-Format der Sicherung: "h|scope" = Menge, "p|scope" = Zeilen. */
    fun exportAndroid(): Map<String, kotlinx.serialization.json.JsonElement> {
        val out = mutableMapOf<String, kotlinx.serialization.json.JsonElement>()
        data.hidden.forEach { (sc, ids) ->
            out["h|$sc"] = kotlinx.serialization.json.buildJsonObject {
                put("t", kotlinx.serialization.json.JsonPrimitive("set")); put("v", kotlinx.serialization.json.JsonArray(ids.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            }
        }
        data.pinned.forEach { (sc, ids) ->
            out["p|$sc"] = kotlinx.serialization.json.buildJsonObject {
                put("t", kotlinx.serialization.json.JsonPrimitive("s")); put("v", kotlinx.serialization.json.JsonPrimitive(ids.joinToString("\n")))
            }
        }
        return out
    }

    fun importAndroid(values: Map<String, kotlinx.serialization.json.JsonObject>) {
        var d = data
        values.forEach { (k, o) ->
            val v = o["v"] ?: return@forEach
            when {
                k.startsWith("h|") -> d = d.copy(hidden = d.hidden + (k.removePrefix("h|") to (v as? kotlinx.serialization.json.JsonArray)?.map { (it as kotlinx.serialization.json.JsonPrimitive).content }.orEmpty()))
                k.startsWith("p|") -> d = d.copy(pinned = d.pinned + (k.removePrefix("p|") to (v as kotlinx.serialization.json.JsonPrimitive).content.split('\n').filter { it.isNotBlank() }))
            }
        }
        data = d
        save()
    }
}


/**
 * Gelerntes Intro/Abspann je Serie fuer ALLE Zugaenge: Schluessel ist der Serienname (ohne Sprachkennung/Jahr), das
 * Jahr wird mit abgelegt und verglichen. So gilt ein auf Zugang 1 gelerntes Intro auch auf Zugang 2, wo der Anbieter
 * der Serie eine andere Nummer gibt.
 */
object LearnedByName {
    private val SI = com.poweriptv.app.intro.SeriesIdentity
    private val introFile = JsonFile(AppDirs.file("intros_byname.json"), MapSerializer(String.serializer(), String.serializer())) { emptyMap() }
    private val outroFile = JsonFile(AppDirs.file("outros_byname.json"), MapSerializer(String.serializer(), String.serializer())) { emptyMap() }
    private val tsFile = JsonFile(AppDirs.file("learned_ts.json"), MapSerializer(String.serializer(), Long.serializer())) { emptyMap() }
    private val intros by lazy { introFile.read().toMutableMap() }
    private val outros by lazy { outroFile.read().toMutableMap() }
    private val stamps by lazy { tsFile.read().toMutableMap() }

    /** Gelerntes fuer den Abgleich mit anderen Geraeten. */
    @Synchronized fun export(): List<com.poweriptv.app.link.SyncLearned> =
        (intros.keys + outros.keys).map { k -> com.poweriptv.app.link.SyncLearned(k, intros[k], outros[k], stamps[k] ?: 0L) }

    /** Von anderen Geraeten Gelerntes uebernehmen: fehlt es hier oder ist es dort neuer. */
    @Synchronized fun apply(list: List<com.poweriptv.app.link.SyncLearned>): Int {
        var n = 0
        list.forEach { l ->
            val lt = stamps[l.n] ?: 0L
            var changed = false
            l.i?.takeIf { it.isNotBlank() && (l.n !in intros || l.ts > lt) && intros[l.n] != it }?.let { intros[l.n] = it; changed = true }
            l.o?.takeIf { it.isNotBlank() && (l.n !in outros || l.ts > lt) && outros[l.n] != it }?.let { outros[l.n] = it; changed = true }
            if (changed) { stamps[l.n] = maxOf(lt, l.ts); n++ }
        }
        if (n > 0) { introFile.write(intros); outroFile.write(outros); tsFile.write(stamps) }
        return n
    }

    private fun year(item: ContentItem) = SI.year(item.name, item.year)

    @Synchronized fun intro(item: ContentItem): Pair<Long, Long>? {
        val v = SI.key(item.name)?.let { intros[it] }?.split(":") ?: return null
        val (a, b) = v.take(2).mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 } ?: return null
        return if (SI.sameYear(v.getOrNull(2)?.toIntOrNull(), year(item))) a to b else null
    }

    @Synchronized fun setIntro(item: ContentItem, start: Long, end: Long, onlyIfMissing: Boolean = false) {
        val k = SI.key(item.name) ?: return
        if (onlyIfMissing && k in intros) return
        intros[k] = "$start:$end:${year(item) ?: ""}"; introFile.write(intros)
        if (!onlyIfMissing) { stamps[k] = System.currentTimeMillis(); tsFile.write(stamps) }
    }

    @Synchronized fun outro(item: ContentItem): Long? {
        val v = SI.key(item.name)?.let { outros[it] }?.split(":") ?: return null
        val ms = v.firstOrNull()?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return if (SI.sameYear(v.getOrNull(1)?.toIntOrNull(), year(item))) ms else null
    }

    @Synchronized fun setOutro(item: ContentItem, msBeforeEnd: Long, onlyIfMissing: Boolean = false) {
        val k = SI.key(item.name) ?: return
        if (onlyIfMissing && k in outros) return
        outros[k] = "$msBeforeEnd:${year(item) ?: ""}"; outroFile.write(outros)
        if (!onlyIfMissing) { stamps[k] = System.currentTimeMillis(); tsFile.write(stamps) }
    }

    /** Beim Start: bisher je Zugang (nach Nummer) Gelerntes uebernehmen – Namen kommen aus dem Verlauf aller Zugaenge. */
    fun backfill() = runCatching {
        val files = AppDirs.root.listFiles().orEmpty()
        files.filter { it.name.startsWith("history_") && it.name.endsWith(".json") }.forEach { hf ->
            val pid = hf.name.removePrefix("history_").removeSuffix(".json")
            val items = JsonFile(hf, ListSerializer(WatchEntry.serializer())) { emptyList() }.read()
                .map { it.item }.filter { it.type == ContentType.SERIES }.distinctBy { it.key }
            if (items.isEmpty()) return@forEach
            val ins = JsonFile(AppDirs.file("intros_$pid.json"), MapSerializer(String.serializer(), String.serializer())) { emptyMap() }.read()
            val outs = JsonFile(AppDirs.file("outros_$pid.json"), MapSerializer(String.serializer(), Long.serializer())) { emptyMap() }.read()
            items.forEach { item ->
                ins[item.key]?.split(":")?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 }?.let { (a, b) -> setIntro(item, a, b, onlyIfMissing = true) }
                outs[item.key]?.let { setOutro(item, it, onlyIfMissing = true) }
            }
        }
    }
}
