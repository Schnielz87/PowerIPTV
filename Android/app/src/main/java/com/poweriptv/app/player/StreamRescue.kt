package com.poweriptv.app.player

import com.poweriptv.app.AppContainer
import com.poweriptv.app.PlayEntry

/**
 * Rettungsleiter, wenn ein Stream abbricht (Standard-Player und VLC):
 *  1.-2. neu verbinden
 *  3.-4. Live: anderes Format (Xtream .ts <-> .m3u8) bzw. Ausweich-Sender gleichen Namens (z.B. "Sky Sport HD" -> "Sky Sport HD Backup")
 *  5.    nochmal neu verbinden, danach Fehler – mit Hinweis, falls alle Verbindungen des Zugangs belegt sind.
 */
class StreamRescue(private val container: AppContainer) {
    sealed class Step {
        data class Reconnect(val attempt: Int) : Step()
        data class Format(val index: Int) : Step()
        data class Backup(val index: Int, val title: String) : Step()
        object GiveUp : Step()
    }

    var attempts = 0
        private set
    private val tried = mutableSetOf<String>()

    /** Nach erfolgreichem Start oder bei Senderwechsel durch den Nutzer. */
    fun reset() { attempts = 0; tried.clear() }

    /** Bild laeuft wieder -> Zaehler zuruecksetzen, aber bereits probierte Adressen merken. */
    fun recovered() { attempts = 0 }

    fun next(): Step {
        attempts++
        val queue = container.playQueue
        val i = container.playIndex
        val cur = queue.getOrNull(i) ?: return Step.GiveUp
        tried += cur.url
        if (cur.live && attempts in 3..4) {
            altFormatUrl(cur.url)?.takeIf { it !in tried }?.let { alt ->
                tried += alt
                container.playQueue = queue.toMutableList().also { it[i] = cur.copy(url = alt) }
                return Step.Format(i)
            }
            backupIndex(cur, queue)?.let { b -> tried += queue[b].url; return Step.Backup(b, queue[b].title) }
        }
        return if (attempts <= 5) Step.Reconnect(attempts) else Step.GiveUp
    }

    // ---------- Sender hakt wiederholt -> Ausweich-Sender (z.B. "Sport 1 HD" -> "Sport 1 FHD") ----------
    private val hiccups = ArrayDeque<Long>()
    private var hiccupUrl: String? = null

    /**
     * Haenger gemeldet (Dauer in ms), der von selbst wieder anlief. true = dieser Sender hakt zu oft (3x in 10 Min.)
     * oder zu lange (ab 5 s) -> auf einen Ausweich-Sender gleichen Namens wechseln. Vorher griff die Rettungsleiter
     * nur bei Abbruch bzw. 12 s Stillstand und wurde nach jedem Wiederanlaufen zurueckgesetzt – kurze, staendige
     * Haenger fuehrten deshalb nie zum Wechsel.
     */
    fun noteHiccup(url: String, ms: Long): Boolean {
        if (url != hiccupUrl) { hiccupUrl = url; hiccups.clear() }
        val now = System.currentTimeMillis()
        hiccups.addLast(now)
        while (hiccups.isNotEmpty() && now - hiccups.first() > 600_000L) hiccups.removeFirst()
        return ms >= 5_000L || hiccups.size >= 3
    }

    /**
     * Ausweich-Sender suchen: zuerst in der aktuellen Liste, sonst in der Kategorie des Senders (wird dann direkt
     * hinter dem Sender eingereiht). Index in der Warteschlange oder null.
     */
    suspend fun findBackup(): Int? {
        val queue = container.playQueue
        val i = container.playIndex
        val cur = queue.getOrNull(i)?.takeIf { it.live } ?: return null
        tried += cur.url
        backupIndex(cur, queue)?.let { tried += queue[it].url; return it }
        val item = cur.item ?: return null
        val src = container.source ?: return null
        val key = StreamRules.baseName(cur.title).ifEmpty { return null }
        val cand = runCatching { src.items(com.poweriptv.app.data.ContentType.LIVE, item.categoryId.ifEmpty { null }) }.getOrNull()
            ?.firstOrNull { c -> c.key != item.key && StreamRules.baseName(c.name) == key && src.streamUrl(c) !in tried } ?: return null
        val entry = PlayEntry(cand.name, src.streamUrl(cand), cand, live = true)
        if (container.playIndex != i) return null // inzwischen umgeschaltet
        container.playQueue = container.playQueue.toMutableList().also { it.add(i + 1, entry) }
        tried += entry.url
        return i + 1
    }

    private fun backupIndex(cur: PlayEntry, queue: List<PlayEntry>): Int? {
        val key = StreamRules.baseName(cur.title).ifEmpty { return null }
        return queue.indices.firstOrNull { j ->
            val e = queue[j]
            e.live && e.url !in tried && e.url != cur.url && StreamRules.baseName(e.title) == key
        }
    }

    companion object {
        fun altFormatUrl(url: String): String? = StreamRules.altFormatUrl(url)

        /** Hinweis, wenn der Zugang gerade keine freie Verbindung hat. */
        suspend fun connectionsFullMessage(container: AppContainer): String? = runCatching {
            val info = container.source?.accountInfo() ?: return null
            StreamRules.connectionsFullText(info.activeConnections, info.maxConnections)
        }.getOrNull()

        fun message(step: Step): String? = when (step) {
            is Step.Reconnect -> StreamRules.msgReconnect(step.attempt)
            is Step.Format -> StreamRules.MSG_FORMAT
            is Step.Backup -> StreamRules.msgBackup(step.title)
            Step.GiveUp -> null
        }
    }
}
