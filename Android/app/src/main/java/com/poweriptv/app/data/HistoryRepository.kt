package com.poweriptv.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Zuletzt gesehen (pro Profil) – Basis fuer "Weiterschauen" und KI-Empfehlungen. */
class HistoryRepository(context: Context, private val json: Json) {
    private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)
    private val serializer = ListSerializer(ContentItem.serializer())
    /** Zeitpunkt je Eintrag (fuer den Abgleich mit anderen Geraeten); negativ = hier entfernt. */
    private val tsPrefs = context.getSharedPreferences("history_ts", Context.MODE_PRIVATE)
    private val tsSerializer = kotlinx.serialization.builtins.MapSerializer(String.serializer(), Long.serializer())

    fun stamps(profileId: String): Map<String, Long> =
        tsPrefs.getString(profileId, null)?.let { runCatching { json.decodeFromString(tsSerializer, it) }.getOrNull() }.orEmpty()

    private fun stamp(profileId: String, changes: Map<String, Long>) {
        val cutoff = System.currentTimeMillis() - 60L * 86_400_000L
        val map = (stamps(profileId) + changes).filterValues { it > 0 || -it > cutoff }
        tsPrefs.edit().putString(profileId, json.encodeToString(tsSerializer, map)).apply()
    }
    private val _items = MutableStateFlow<List<ContentItem>>(emptyList())
    val items: StateFlow<List<ContentItem>> = _items
    private var profileId: String? = null

    /** Titel, die nie in "Zuletzt gesehen" landen (Erwachseneninhalte, siehe ParentalControl.isAdultItem). */
    var exclude: (profileId: String, item: ContentItem) -> Boolean = { _, _ -> false }

    fun bind(profileId: String?) {
        this.profileId = profileId
        _items.value = profileId?.let { id ->
            prefs.getString(id, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
        }.orEmpty()
        purge()
    }

    fun add(item: ContentItem) {
        val id = profileId ?: return
        if (exclude(id, item)) { purge(); return }
        val list = (listOf(item) + _items.value.filterNot { it.key == item.key || exclude(id, it) }).take(MAX)
        prefs.edit().putString(id, json.encodeToString(serializer, list)).apply()
        _items.value = list
        stamp(id, mapOf(item.key to System.currentTimeMillis()))
    }

    /**
     * Abgleich: zusammengefuehrten Stand "Zuletzt gesehen" uebernehmen (neueste zuerst). Eintraege, die auf einem
     * anderen Geraet entfernt wurden, verschwinden auch hier.
     */
    fun applySyncedRecent(profileId: String, merged: List<com.poweriptv.app.link.SyncRecent>, toItem: (com.poweriptv.app.link.SyncItem) -> ContentItem) {
        if (merged.isEmpty()) return
        val local = itemsFor(profileId).associateBy { it.key }
        val list = merged.filter { !it.del }.sortedByDescending { it.ts }
            .mapNotNull { r -> local[r.k] ?: r.item?.let(toItem) }
            .filterNot { exclude(profileId, it) }
        val gone = merged.filter { it.del }.map { it.k }.toSet()
        // Lokale Eintraege, die der Abgleich nicht kennt (z.B. sehr alte), hinten behalten
        val rest = itemsFor(profileId).filterNot { it.key in gone || list.any { l -> l.key == it.key } }
        val out = (list + rest).take(MAX)
        prefs.edit().putString(profileId, json.encodeToString(serializer, out)).apply()
        if (profileId == this.profileId) _items.value = out
        stamp(profileId, merged.associate { it.k to (if (it.del) -it.ts else it.ts) })
    }

    /** Bereits gespeicherte Erwachseneninhalte entfernen (z. B. nachdem die Kategorien bekannt sind). */
    fun purge() {
        val id = profileId ?: return
        val list = _items.value.filterNot { exclude(id, it) }
        if (list.size != _items.value.size) save(list)
    }

    /** Verlauf eines (auch nicht aktiven) Profils. */
    /** Verlauf aller Zugaenge (fuer die Uebernahme von Gelerntem nach Serienname). */
    fun allItems(): List<ContentItem> = prefs.all.values.flatMap { v ->
        (v as? String)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
    }

    fun itemsFor(profileId: String): List<ContentItem> =
        if (profileId == this.profileId) _items.value
        else prefs.getString(profileId, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    /** Titel von einem anderen Geraet vorne einfuegen (neueste zuerst uebergeben). */
    fun addSynced(profileId: String, newestFirst: List<ContentItem>) {
        if (newestFirst.isEmpty()) return
        val keys = newestFirst.map { it.key }.toSet()
        val list = (newestFirst + itemsFor(profileId).filterNot { it.key in keys }).filterNot { exclude(profileId, it) }.take(MAX)
        prefs.edit().putString(profileId, json.encodeToString(serializer, list)).apply()
        if (profileId == this.profileId) _items.value = list
    }

    fun remove(key: String) {
        save(_items.value.filterNot { it.key == key })
        profileId?.let { stamp(it, mapOf(key to -System.currentTimeMillis())) }
    }

    fun clearType(type: ContentType) {
        val now = System.currentTimeMillis()
        val gone = _items.value.filter { it.type == type }.associate { it.key to -now }
        save(_items.value.filterNot { it.type == type })
        profileId?.let { stamp(it, gone) }
    }

    private fun save(list: List<ContentItem>) {
        val id = profileId ?: return
        prefs.edit().putString(id, json.encodeToString(serializer, list)).apply()
        _items.value = list
    }

    fun clear() {
        profileId?.let { prefs.edit().remove(it).apply() }
        _items.value = emptyList()
    }

    companion object { private const val MAX = 100 }
}
