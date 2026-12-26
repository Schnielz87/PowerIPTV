package com.poweriptv.app.data

import android.content.Context

/**
 * Wiedergabeposition fuer Filme/Serien merken ("Weiterschauen").
 * Schluessel ist die Stream-URL (eindeutig pro Film/Episode).
 */
class ResumeRepository(context: Context) {
    private val prefs = context.getSharedPreferences("resume", Context.MODE_PRIVATE)
    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Aendert sich bei Gesehen-/Fortschritts-Aenderungen (fuer die Oberflaeche). */
    val version: kotlinx.coroutines.flow.StateFlow<Int> = _version

    /** Gespeicherte Position in ms (0 = von vorne). */
    fun get(url: String): Long = prefs.getLong(url, 0L)

    /** Position merken; am Anfang (< 30 s) oder kurz vor Schluss wird der Eintrag geloescht. */
    fun save(url: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0) return
        val nearEnd = positionMs >= durationMs - maxOf(60_000L, durationMs / 20)
        if (nearEnd) { clear(url); markWatched(url, true); return }
        if (positionMs < 30_000L) clear(url)
        else prefs.edit().putLong(url, positionMs).putLong("$url|d", durationMs).putLong("t|$url", System.currentTimeMillis()).apply()
        _version.value++
    }

    // ---------- Synchronisieren: wann wurde der Stand zuletzt geaendert (ms, 0 = unbekannt) ----------
    fun changedAt(url: String): Long = prefs.getLong("t|$url", 0L)
    fun duration(url: String): Long = prefs.getLong("$url|d", 0L)
    fun seriesChangedAt(seriesKey: String): Long = prefs.getLong("t|series|$seriesKey", 0L)

    /** Stand von einem anderen Geraet uebernehmen (mit dessen Zeitstempel). */
    fun applySynced(url: String, positionMs: Long, durationMs: Long, done: Boolean, ts: Long) {
        prefs.edit().apply {
            if (done) { putBoolean("w|$url", true); remove(url); remove("$url|d") }
            else if (positionMs >= 30_000L) { putLong(url, positionMs); putLong("$url|d", durationMs.coerceAtLeast(positionMs)) }
            else { remove(url); remove("$url|d") }
            putLong("t|$url", ts)
        }.apply()
        _version.value++
    }

    fun applySyncedSeries(seriesKey: String, url: String?, label: String, ts: Long) {
        prefs.edit().apply {
            if (url == null) remove("series|$seriesKey") else putString("series|$seriesKey", "$url\n$label")
            putLong("t|series|$seriesKey", ts)
        }.apply()
        _version.value++
    }

    /** Restzeit in ms (null = unbekannt). */
    fun remaining(url: String): Long? {
        val pos = get(url).takeIf { it > 0 } ?: return null
        val dur = prefs.getLong("$url|d", 0L).takeIf { it > 0 } ?: return null
        return (dur - pos).coerceAtLeast(0)
    }

    /** Fortschritt 0..1 fuer die Anzeige (null = nicht angefangen). */
    fun progress(url: String): Float? {
        val pos = get(url).takeIf { it > 0 } ?: return null
        val dur = prefs.getLong("$url|d", 0L).takeIf { it > 0 } ?: return null
        return (pos.toFloat() / dur).coerceIn(0f, 1f)
    }

    /** Zuletzt gesehene Folge einer Serie merken (fuer "Weiterschauen"). */
    fun setLastEpisode(seriesKey: String, url: String, label: String) {
        prefs.edit().putString("series|$seriesKey", "$url\n$label").putLong("t|series|$seriesKey", System.currentTimeMillis()).apply()
    }

    /** (URL, Anzeigename z.B. "S2E5 Titel") der zuletzt gesehenen Folge. */
    fun lastEpisode(seriesKey: String): Pair<String, String>? {
        val v = prefs.getString("series|$seriesKey", null) ?: return null
        return v.substringBefore('\n') to v.substringAfter('\n', "")
    }

    /** Gelerntes Intro einer Serie (Start, Ende in ms) – aus dem Spulverhalten des Nutzers. */
    fun setIntro(seriesKey: String, start: Long, end: Long) {
        prefs.edit().putString("intro|$seriesKey", "$start:$end").apply()
    }

    fun intro(seriesKey: String): Pair<Long, Long>? {
        val v = prefs.getString("intro|$seriesKey", null) ?: return null
        val (a, b) = v.split(":").mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 } ?: return null
        return a to b
    }

    // --- Gelerntes je Serie fuer die ganze App: nach Nummer (wie bisher) UND nach Serienname (+ Jahr) ---
    // So gilt ein auf Zugang 1 gelerntes Intro sofort auch auf Zugang 2, wo der Anbieter der Serie eine andere Nummer gibt.

    fun intro(item: ContentItem): Pair<Long, Long>? {
        intro(item.key)?.let { return it }
        val nk = com.poweriptv.app.intro.SeriesIdentity.key(item.name) ?: return null
        val v = prefs.getString("introN|$nk", null)?.split(":") ?: return null
        val (a, b) = v.take(2).mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 } ?: return null
        val y = v.getOrNull(2)?.toIntOrNull()
        return if (com.poweriptv.app.intro.SeriesIdentity.sameYear(y, yearOf(item))) a to b else null
    }

    fun setIntro(item: ContentItem, start: Long, end: Long) {
        setIntro(item.key, start, end)
        val nk = com.poweriptv.app.intro.SeriesIdentity.key(item.name) ?: return
        prefs.edit().putString("introN|$nk", "$start:$end:${yearOf(item) ?: ""}").putLong("learnT|$nk", System.currentTimeMillis()).apply()
    }

    fun outro(item: ContentItem): Long? {
        outro(item.key)?.let { return it }
        val nk = com.poweriptv.app.intro.SeriesIdentity.key(item.name) ?: return null
        val v = prefs.getString("outroN|$nk", null)?.split(":") ?: return null
        val ms = v.firstOrNull()?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return if (com.poweriptv.app.intro.SeriesIdentity.sameYear(v.getOrNull(1)?.toIntOrNull(), yearOf(item))) ms else null
    }

    fun setOutro(item: ContentItem, msBeforeEnd: Long) {
        setOutro(item.key, msBeforeEnd)
        val nk = com.poweriptv.app.intro.SeriesIdentity.key(item.name) ?: return
        prefs.edit().putString("outroN|$nk", "$msBeforeEnd:${yearOf(item) ?: ""}").putLong("learnT|$nk", System.currentTimeMillis()).apply()
    }

    /** Bisher nur nach Nummer Gelerntes zusaetzlich nach Serienname ablegen (einmalig beim Start, ueberschreibt nichts). */
    fun backfillByName(item: ContentItem) {
        val nk = com.poweriptv.app.intro.SeriesIdentity.key(item.name) ?: return
        val y = yearOf(item) ?: ""
        val e = prefs.edit()
        var changed = false
        if (!prefs.contains("introN|$nk")) intro(item.key)?.let { (a, b) -> e.putString("introN|$nk", "$a:$b:$y"); changed = true }
        if (!prefs.contains("outroN|$nk")) outro(item.key)?.let { e.putString("outroN|$nk", "$it:$y"); changed = true }
        if (changed) e.apply()
    }

    /** Gelerntes (nach Serienname) fuer den Abgleich mit anderen Geraeten. */
    fun exportLearned(): List<com.poweriptv.app.link.SyncLearned> {
        val all = prefs.all
        val names = all.keys.filter { it.startsWith("introN|") || it.startsWith("outroN|") }.map { it.substringAfter('|') }.toSet()
        return names.map { nk ->
            com.poweriptv.app.link.SyncLearned(nk, all["introN|$nk"] as? String, all["outroN|$nk"] as? String, (all["learnT|$nk"] as? Long) ?: 0L)
        }
    }

    /** Von anderen Geraeten Gelerntes uebernehmen: fehlt es hier oder ist es dort neuer. */
    fun applyLearned(list: List<com.poweriptv.app.link.SyncLearned>): Int {
        if (list.isEmpty()) return 0
        val e = prefs.edit()
        var n = 0
        list.forEach { l ->
            val lt = prefs.getLong("learnT|${l.n}", 0L)
            var changed = false
            l.i?.takeIf { it.isNotBlank() && (!prefs.contains("introN|${l.n}") || l.ts > lt) && prefs.getString("introN|${l.n}", null) != it }
                ?.let { e.putString("introN|${l.n}", it); changed = true }
            l.o?.takeIf { it.isNotBlank() && (!prefs.contains("outroN|${l.n}") || l.ts > lt) && prefs.getString("outroN|${l.n}", null) != it }
                ?.let { e.putString("outroN|${l.n}", it); changed = true }
            if (changed) { e.putLong("learnT|${l.n}", maxOf(lt, l.ts)); n++ }
        }
        if (n > 0) e.apply()
        return n
    }

    private fun yearOf(item: ContentItem) = com.poweriptv.app.intro.SeriesIdentity.year(item.name, item.year)

    /** Gelernter Abspann einer Serie: so viele ms vor Folgen-Ende beginnt er (aus "Naechste Folge" waehrend des Abspanns). */
    fun setOutro(seriesKey: String, msBeforeEnd: Long) {
        prefs.edit().putLong("outro|$seriesKey", msBeforeEnd).apply()
    }

    fun outro(seriesKey: String): Long? = prefs.getLong("outro|$seriesKey", 0L).takeIf { it > 0 }

    /** Film/Folge als gesehen (oder wieder ungesehen) markieren. */
    fun markWatched(url: String, watched: Boolean) {
        prefs.edit().apply { if (watched) putBoolean("w|$url", true) else remove("w|$url"); putLong("t|$url", System.currentTimeMillis()) }.apply()
        if (watched) clear(url)
        _version.value++
    }

    fun isWatched(url: String) = prefs.getBoolean("w|$url", false)

    /** Serie aus "Weiterschauen" nehmen (Fortschritt der Folgen bleibt). */
    fun clearLastEpisode(seriesKey: String) {
        prefs.edit().remove("series|$seriesKey").putLong("t|series|$seriesKey", System.currentTimeMillis()).apply()
        _version.value++
    }

    fun clear(url: String) {
        if (!prefs.contains(url)) return
        prefs.edit().remove(url).remove("$url|d").putLong("t|$url", System.currentTimeMillis()).apply()
        _version.value++
    }
}
