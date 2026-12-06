package com.poweriptv.app

import com.poweriptv.app.data.ContentType
import com.poweriptv.app.data.MarvelChronology
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * NUR Marvel-Variante (Zweig marvel-variante, einmalig): baut aus der Liste "Marvel" zwei echte Listen
 *   "Marvel – Chronologisch"  (Filme + Serien in Handlungs-Reihenfolge, fehlende aus dem Angebot ergaenzt)
 *   "Marvel – Übrige Filme"   (alle anderen Titel der Liste, nach Erscheinungsjahr)
 * Die alte Liste "Marvel" wird nur geloescht, wenn jeder ihrer Titel in einer der neuen Listen steckt.
 * Laeuft im Abgleich-Thread (nach dem automatischen Synchronisieren) – so kommen sich Abgleich und Umbau nicht in die Quere.
 */
object MarvelMigration {
    /** Ergebnis fuer den Hinweis in der App (null = nichts anzeigen). */
    val report = MutableStateFlow<String?>(null)

    /** true = umgebaut (danach erneut synchronisieren). */
    fun runIfNeeded(c: AppContainer): Boolean {
        val src = c.source ?: return false
        val pid = src.profile.id
        val prefs = c.app.getSharedPreferences("marvel_migration", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(pid, false)) return false
        val lists = c.favorites.lists.value
        val original = lists.firstOrNull { it.name.trim().equals("Marvel", ignoreCase = true) } ?: return false
        // Schon vorhanden (z.B. auf einem anderen Geraet umgebaut und hierher synchronisiert)? Dann nichts tun.
        if (lists.any { it.name.startsWith("Marvel – Chronologisch") }) { prefs.edit().putBoolean(pid, true).apply(); return false }

        val movies = runCatching { kotlinx.coroutines.runBlocking { src.items(ContentType.MOVIE, null) } }.getOrDefault(emptyList())
        val series = runCatching { kotlinx.coroutines.runBlocking { src.items(ContentType.SERIES, null) } }.getOrDefault(emptyList())
        if (movies.isEmpty()) return false // Angebot (noch) nicht ladbar -> spaeter erneut versuchen

        val items = original.items
        val a = MarvelChronology.arrange(items)
        val (found, notFound) = MarvelChronology.findMissing(a.missing, movies, series)
        val foundBy = found.groupBy { MarvelChronology.match(it) }
        val have = a.chrono.toMap()
        val chrono = MarvelChronology.entries.flatMap { e -> have[e].orEmpty() + foundBy[e].orEmpty() }
        // Marvel ausserhalb des MCU (X-Men, Deadpool, Spider-Man, Venom, Fantastic Four …): fehlende ergaenzen, nach Jahr
        val (foundOther, notFoundOther) = MarvelChronology.findMissing(a.missingOther, movies, series)
        val others = MarvelChronology.sortByYear(a.others + foundOther)

        c.favorites.createListWithItems("Marvel – Chronologisch", chrono)
        c.favorites.createListWithItems("Marvel – Übrige Filme", others)
        val keys = (chrono + others).map { it.key }.toSet()
        val allKept = items.all { it.key in keys }
        if (allKept) c.favorites.deleteList(original.id)
        prefs.edit().putBoolean(pid, true).apply()

        val msg = buildString {
            append("„Marvel – Chronologisch“: ${chrono.size} Titel (davon ${found.size} neu aus deinem Angebot ergänzt).\n")
            append("„Marvel – Übrige Filme“: ${others.size} Titel (davon ${foundOther.size} neu ergänzt: X-Men, Deadpool, Spider-Man, Venom & Co.).\n")
            append(if (allKept) "Alle ${items.size} Titel der alten Liste „Marvel“ sind übernommen – die alte Liste wurde gelöscht."
                   else "Nicht alle Titel konnten zugeordnet werden – die alte Liste „Marvel“ bleibt deshalb erhalten.")
            if (notFound.isNotEmpty()) {
                append("\n\nChronologie – bei deinem Anbieter nicht gefunden:\n")
                append(notFound.joinToString("\n") { "• ${it.title} (${it.year}${if (it.series) ", Serie" else ""})" })
            }
            if (notFoundOther.isNotEmpty()) {
                append("\n\nÜbrige Marvel-Filme – bei deinem Anbieter nicht gefunden:\n")
                append(notFoundOther.joinToString("\n") { "• ${it.title} (${it.year})" })
            }
        }
        com.poweriptv.app.util.DiagLog.log("Marvel", msg.replace("\n", " | "))
        report.value = msg
        return true
    }
}
