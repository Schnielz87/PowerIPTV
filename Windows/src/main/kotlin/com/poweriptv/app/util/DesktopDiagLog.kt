package com.poweriptv.app.util

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Protokoll fuer die Fehlersuche – Windows-Gegenstueck zu app/.../util/DiagLog.kt (Android), gleiche Funktionen:
 * die letzten Ereignisse von Player, Updates, Abgleich, EPG und Abstuerzen. Zugangsdaten werden nie gespeichert
 * (Benutzer/Passwort in Adressen werden durch *** ersetzt). Bleibt nur auf dem PC (%APPDATA%\Portiva\diag.log).
 */
object DiagLog {
    private const val MAX = 600
    private val lines = ArrayDeque<String>()
    private var file: File? = null
    private var header = ""
    private val time = SimpleDateFormat("dd.MM. HH:mm:ss", Locale.GERMANY)

    fun init(dir: File, version: String) {
        val f = File(dir, "diag.log")
        file = f
        val os = "${System.getProperty("os.name")} ${System.getProperty("os.version")}"
        val ram = Runtime.getRuntime().maxMemory() / 1024 / 1024
        header = "PowerIPTV $version · $os · Java ${System.getProperty("java.version")} · ${Runtime.getRuntime().availableProcessors()} Kerne, $ram MB · Windows-PC"
        synchronized(lines) {
            runCatching { if (f.exists()) f.readLines().takeLast(MAX).forEach { lines.addLast(it) } }
        }
        log("App", "Start – $header")
        // Abstuerze mitschreiben (danach wie gewohnt weiter)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            crash(e, t.name)
            previous?.uncaughtException(t, e)
        }
    }

    fun crash(e: Throwable, where: String) {
        runCatching {
            log("ABSTURZ", "${e.javaClass.simpleName}: ${e.message} ($where)")
            e.stackTrace.take(12).forEach { log("ABSTURZ", "  at $it") }
            generateSequence(e.cause) { it.cause }.take(2).forEach { c -> log("ABSTURZ", "Ursache: ${c.javaClass.simpleName}: ${c.message}") }
        }
    }

    /** Benutzer/Passwort aus Adressen entfernen (Xtream-Pfade und ?username=&password=). */
    fun redact(s: String): String = s
        .replace(Regex("(/(?:live|movie|series|timeshift|hls)/)[^/\\s]+/[^/\\s]+/"), "$1***/***/")
        .replace(Regex("(?i)\\b(username|password|user|pass|token)=[^&\\s]+"), "$1=***")

    fun log(tag: String, msg: String) {
        val line = synchronized(time) { "${time.format(Date())} $tag: ${redact(msg)}" }.take(400)
        synchronized(lines) {
            lines.addLast(line)
            val overflow = lines.size > MAX
            while (lines.size > MAX) lines.removeFirst()
            runCatching {
                val f = file ?: return
                if (overflow && f.length() > 200_000) f.writeText(lines.joinToString("\n", postfix = "\n"))
                else f.appendText(line + "\n")
            }
        }
    }

    fun text(lastLines: Int = MAX): String = synchronized(lines) {
        header + "\n" + lines.toList().takeLast(lastLines).joinToString("\n")
    }

    fun isEmpty() = synchronized(lines) { lines.isEmpty() }

    fun clear() {
        synchronized(lines) {
            lines.clear()
            runCatching { file?.writeText("") }
        }
    }

    /** Fuer QR-Codes: neueste Zeilen in Seiten (Seite 1 = neueste Ereignisse), wie Android. */
    fun pages(maxChars: Int = 1500, maxPages: Int = 6): List<String> {
        val all = synchronized(lines) { lines.toList() }.reversed()
        val pages = mutableListOf<MutableList<String>>()
        var cur = mutableListOf<String>()
        var size = 0
        for (l in all) {
            if (size + l.length + 1 > maxChars && cur.isNotEmpty()) {
                pages += cur
                if (pages.size >= maxPages) break
                cur = mutableListOf(); size = 0
            }
            cur += l; size += l.length + 1
        }
        if (cur.isNotEmpty() && pages.size < maxPages) pages += cur
        if (pages.isEmpty()) pages += mutableListOf("(Protokoll ist leer)")
        fun plain(t: String) = t.replace('„', '"').replace('“', '"').replace('–', '-').replace("…", "...").replace('→', '>')
        return pages.mapIndexed { i, p -> plain("$header\nSeite ${i + 1}/${pages.size}\n" + p.reversed().joinToString("\n")) }
    }
}
