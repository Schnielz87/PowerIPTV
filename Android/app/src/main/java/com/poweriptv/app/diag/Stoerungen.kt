package com.poweriptv.app.diag

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Datenrate des laufenden Streams (Bytes pro Sekunde der letzten 2 Minuten). Der Standard-Player meldet sie ueber
 * [interceptor] (OkHttp), VLC ueber [record] aus seiner Statistik.
 */
object StreamMeter {
    private val buckets = LongArray(120)
    private var bucketSec = 0L
    /** Wann zuletzt Daten vom Stream ankamen (0 = noch nie seit reset). */
    @Volatile var lastByteAt = 0L
        private set

    @Synchronized
    fun record(bytes: Long) {
        val now = System.currentTimeMillis() / 1000
        advance(now)
        buckets[(now % buckets.size).toInt()] += bytes
        if (bytes > 0) lastByteAt = System.currentTimeMillis()
    }

    private fun advance(now: Long) {
        if (bucketSec == 0L) bucketSec = now
        while (bucketSec < now) {
            bucketSec++
            buckets[(bucketSec % buckets.size).toInt()] = 0
        }
    }

    /** kbit/s ueber die letzten [seconds] Sekunden (ohne die laufende). */
    @Synchronized
    fun kbps(seconds: Int): Int {
        val now = System.currentTimeMillis() / 1000
        advance(now)
        var sum = 0L
        for (i in 1..seconds.coerceIn(1, buckets.size - 1)) sum += buckets[((now - i) % buckets.size).toInt()]
        return (sum * 8 / 1000 / seconds).toInt()
    }

    @Synchronized
    fun reset() { buckets.fill(0); bucketSec = 0L; lastByteAt = 0L }

    /** Wie lange schon keine Daten mehr kamen (ms); 0 wenn unbekannt. */
    fun gapMs(): Long = lastByteAt.takeIf { it > 0 }?.let { System.currentTimeMillis() - it } ?: 0L

    /** Zaehlt jedes gelesene Byte der Player-Verbindungen mit. */
    fun interceptor() = Interceptor { chain ->
        val resp = chain.proceed(chain.request())
        val body = resp.body ?: return@Interceptor resp
        val counting = object : ForwardingSource(body.source()) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                val n = super.read(sink, byteCount)
                if (n > 0) record(n)
                return n
            }
        }
        resp.newBuilder().body(counting.buffer().asResponseBody(body.contentType(), body.contentLength())).build()
    }
}

/**
 * Was der Player selbst im Moment der Stoerung sieht – damit "Unklar" genauer wird:
 * kamen ueberhaupt noch Daten, lag Vorrat im Puffer, hat das Geraet Bilder verworfen, wechselte das Bildformat?
 */
data class PlayerFacts(
    /** Seit wann keine Daten mehr vom Sender kamen (ms), 0 = unbekannt/laufend. */
    val gapMs: Long = 0L,
    /** Vorrat im Puffer (ms), -1 = unbekannt. */
    val bufferedMs: Long = -1L,
    /** Verworfene Bilder in den letzten ~20 s (Geraet kam nicht hinterher), -1 = unbekannt. */
    val droppedFrames: Int = -1,
    /** Bildformat-Wechsel kurz vorher, z.B. "1920x1080 → 960x540 (vor 25 s)". */
    val formatChange: String? = null,
    /** Bitrate laut Sender (kbit/s), 0 = unbekannt. */
    val streamKbps: Int = 0,
    /** Zustand: "lädt nach", "Bild steht, Ton läuft", "Bild und Ton stehen". */
    val state: String? = null,
)

/** Eine erkannte Stoerung mit den Pruefergebnissen. */
@Serializable
data class Stoerung(
    val at: Long,
    val title: String,
    val live: Boolean,
    /** "Hänger" (Bild steht, laedt nach) oder "Abbruch" (Fehler). */
    val kind: String,
    val player: String,
    /** Kurzes Ergebnis, z.B. "Anbieter-Server". */
    val cause: String,
    /** Ein Satz Begruendung. */
    val reason: String,
    /** Messwerte, je Zeile "Name: Wert". */
    val facts: List<String>,
)

/**
 * Stoerungs-Analyse: Bei jedem Haenger/Abbruch prueft die App selbst, woran es liegt – Internet/WLAN beim Nutzer,
 * Anbieter-Server, belegter Zugang oder App/Geraet – und legt das Ergebnis ab (letzte 60 Stoerungen). Daraus
 * werden eine Zusammenfassung und ein ausfuehrlicher Bericht (Text zum Kopieren/Teilen/Speichern) fuer den
 * Anbieter. Zugangsdaten stehen nie darin. Fuer den Internet-Test werden nur neutrale Adressen abgefragt
 * (Google-Verbindungstest, Cloudflare-Geschwindigkeitstest) – ohne Angaben dazu, was geschaut wird.
 */
object Stoerungen {
    private const val MAX = 60
    private const val PREFS = "stoerungen"
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Stoerung.serializer())
    private val time = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.GERMANY)
    @Volatile private var lastRun = 0L
    @Volatile var running = false
        private set

    fun list(ctx: Context): List<Stoerung> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("list", null)
            ?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    private fun save(ctx: Context, l: List<Stoerung>) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("list", json.encodeToString(serializer, l.takeLast(MAX))).apply()

    fun clear(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()

    /**
     * Stoerung pruefen und ablegen (hoechstens alle 45 s, laeuft im Hintergrund, ca. 5-15 s).
     * [normalKbps] = Datenrate, solange es lief; [stallKbps] = Datenrate im Moment der Stoerung.
     */
    suspend fun analyse(
        container: com.poweriptv.app.AppContainer,
        title: String,
        live: Boolean,
        kind: String,
        player: String,
        normalKbps: Int,
        stallKbps: Int,
        detail: String?,
        appProblem: Boolean = false,
        pf: PlayerFacts = PlayerFacts(),
    ) {
        val now = System.currentTimeMillis()
        if (running || now - lastRun < 45_000L) {
            // Kurz nach der letzten Pruefung: nicht erneut messen, aber trotzdem zaehlen (sonst fehlen Folge-Haenger)
            val ctx = container.appContext
            val prev = list(ctx).lastOrNull()?.takeIf { now - it.at < 180_000L } ?: return
            val s = Stoerung(
                now, title, live, kind, player, prev.cause,
                "Kurz nach der vorigen Störung (${(now - prev.at) / 1000} s) – Ergebnis der Prüfung von dort übernommen.",
                listOf("Datenrate vorher: ${mbit(normalKbps)}", "Datenrate im Moment der Störung: ${mbit(stallKbps)}", "Player: $player") +
                    listOfNotNull(detail?.takeIf { it.isNotBlank() }?.let { "Fehlermeldung des Players: ${com.poweriptv.app.util.DiagLog.redact(it).take(200)}" }),
            )
            save(ctx, list(ctx) + s)
            com.poweriptv.app.util.DiagLog.log("Störung", "${s.kind} bei „${s.title}“ → ${s.cause} (wie vorige Prüfung)")
            return
        }
        running = true
        lastRun = now
        try {
            val s = withContext(Dispatchers.IO) { check(container, now, title, live, kind, player, normalKbps, stallKbps, detail, appProblem, pf) }
            save(container.appContext, list(container.appContext) + s)
            com.poweriptv.app.util.DiagLog.log("Störung", "${s.kind} bei „${s.title}“ → ${s.cause}: ${s.reason}")
        } finally {
            running = false
        }
    }

    private suspend fun check(
        container: com.poweriptv.app.AppContainer, at: Long, title: String, live: Boolean, kind: String, player: String,
        normalKbps: Int, stallKbps: Int, detail: String?, appProblem: Boolean, pf: PlayerFacts,
    ): Stoerung {
        val facts = mutableListOf<String>()
        val ctx = container.appContext
        // 1) Verbindung am Geraet
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val netType = when {
            caps == null -> "keine Verbindung"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "LAN-Kabel"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WLAN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobilfunk"
            else -> "andere"
        }
        val vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        facts += "Verbindung am Gerät: $netType${if (vpn) " (über VPN)" else ""}"
        var rssi: Int? = null
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            @Suppress("DEPRECATION")
            runCatching {
                val wi = ctx.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)?.connectionInfo
                if (wi != null && wi.rssi > -127) {
                    rssi = wi.rssi
                    facts += "WLAN-Empfang: ${wi.rssi} dBm (${wifiWord(wi.rssi)}), Verbindungsrate ${wi.linkSpeed} Mbit/s"
                }
            }
        }
        // 2) Internet allgemein (neutrale Adresse, unabhaengig vom Anbieter)
        val http = container.http.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
        val net = timed { http.newCall(Request.Builder().url("https://connectivitycheck.gstatic.com/generate_204").build()).execute().use { it.code in 200..299 } }
        val internetOk = net.first == true
        facts += "Internet-Test (Google): " + (if (internetOk) "erreichbar in ${net.second} ms" else "NICHT erreichbar")
        // 3) Geschwindigkeit der Leitung (2 MB von Cloudflare)
        var speedMbit: Double? = null
        if (internetOk) {
            val t0 = System.nanoTime()
            val bytes = withTimeoutOrNull(12_000) {
                runCatching {
                    http.newCall(Request.Builder().url("https://speed.cloudflare.com/__down?bytes=2000000").build()).execute().use { r ->
                        if (!r.isSuccessful) null else r.body?.byteStream()?.use { s -> val b = ByteArray(16384); var n = 0L; while (true) { val k = s.read(b); if (k < 0) break; n += k }; n }
                    }
                }.getOrNull()
            }
            val secs = (System.nanoTime() - t0) / 1e9
            if (bytes != null && bytes > 200_000 && secs > 0) {
                speedMbit = bytes * 8 / secs / 1e6
                facts += "Internet-Geschwindigkeit (Cloudflare-Test): %.1f Mbit/s".format(Locale.GERMANY, speedMbit)
            } else facts += "Internet-Geschwindigkeit: Test nicht möglich"
        }
        // 4) Anbieter-Server (Zugangsabfrage) + belegte Verbindungen
        val src = container.source
        var providerOk: Boolean? = null
        var providerMs = 0L
        var full = false
        if (src != null) {
            val r = timed { withTimeoutOrNull(10_000) { src.accountInfo() } }
            providerMs = r.second
            val info = r.first
            providerOk = info != null
            facts += "Anbieter-Server (Zugangsabfrage): " + (if (info != null) "antwortet in $providerMs ms" else "antwortet NICHT (in ${providerMs / 1000} s)")
            if (info != null) {
                val a = info.activeConnections?.toIntOrNull(); val m = info.maxConnections?.toIntOrNull()
                if (a != null && m != null && m > 0) {
                    facts += "Verbindungen des Zugangs: $a von $m belegt"
                    full = a > m || (a >= m && m > 1)
                }
            }
        }
        // 5) Datenrate des Streams
        if (normalKbps > 0) facts += "Datenrate des Senders/Films vorher: ${mbit(normalKbps)}"
        facts += "Datenrate im Moment der Störung: ${mbit(stallKbps)}"
        if (pf.streamKbps > 0) facts += "Bitrate laut Sender: ${mbit(pf.streamKbps)}"
        pf.state?.let { facts += "Zustand des Bildes: $it" }
        if (pf.gapMs >= 1000) facts += "Letzte Daten vom Sender: vor ${pf.gapMs / 1000} s"
        else if (pf.gapMs > 0) facts += "Daten vom Sender: kamen bis zuletzt an"
        if (pf.bufferedMs >= 0) facts += "Vorrat im Puffer: %.1f s".format(Locale.GERMANY, pf.bufferedMs / 1000.0)
        if (pf.droppedFrames >= 0) facts += "Vom Gerät verworfene Bilder (letzte 20 s): ${pf.droppedFrames}"
        pf.formatChange?.let { facts += "Bildformat-Wechsel des Senders: $it" }
        detail?.takeIf { it.isNotBlank() }?.let { facts += "Fehlermeldung des Players: ${com.poweriptv.app.util.DiagLog.redact(it).take(200)}" }
        facts += "Player: $player"

        val needKbps = maxOf(normalKbps, pf.streamKbps, 3000)
        val needMbit = needKbps / 1000.0
        val lineOk = speedMbit != null && speedMbit >= needMbit * 1.3
        val lineText = speedMbit?.let { "%.1f Mbit/s".format(Locale.GERMANY, it) } ?: "normal"
        val stuckWithData = pf.bufferedMs >= 2000 && pf.gapMs in 0L..1_999L && pf.state != "lädt nach"
        val (cause, reason) = when {
            caps == null || !internetOk -> "Internet bei dir" to "Das Gerät hatte in diesem Moment keine funktionierende Internetverbindung (auch der neutrale Test schlug fehl) – Router, WLAN oder Leitung."
            appProblem -> "App/Gerät" to "Der Player selbst hatte einen Fehler (z.B. Decoder oder Speicher) – das liegt nicht am Anbieter."
            full -> "Zugang anderweitig belegt" to "Auf dem Zugang laufen gleichzeitig mehr Verbindungen, als erlaubt sind – ein anderes Gerät schaut mit."
            providerOk == false -> "Anbieter-Server" to "Das Internet funktionierte, aber der Server des Anbieters hat nicht geantwortet."
            providerMs > 4_000 -> "Anbieter-Server" to "Das Internet funktionierte, aber der Server des Anbieters antwortete sehr langsam (${providerMs / 1000} s)."
            speedMbit != null && speedMbit < needMbit * 1.3 ->
                if (rssi != null && rssi!! < -70) "WLAN bei dir" to "Die Internetgeschwindigkeit am Gerät war zu niedrig für den Sender und der WLAN-Empfang ist schwach – Fire TV näher an den Router, Repeater oder LAN-Kabel."
                else "Internet bei dir" to "Die Internetgeschwindigkeit am Gerät (%.1f Mbit/s) reichte für den Sender (braucht ca. %.1f Mbit/s) nicht aus.".format(Locale.GERMANY, speedMbit, needMbit)
            speedMbit != null && stallKbps * 2 < normalKbps.coerceAtLeast(1500) ->
                "Anbieter-Server" to "Die Internetleitung schaffte %.1f Mbit/s, der Anbieter lieferte aber nur %s – der Sender/Server des Anbieters kam nicht hinterher.".format(Locale.GERMANY, speedMbit, mbit(stallKbps))
            // Ab hier: Internet und Anbieter-Server antworteten normal – was sah der Player selbst?
            pf.gapMs >= 3_000 && lineOk ->
                "Sender beim Anbieter" to "Vom Sender kamen ${pf.gapMs / 1000} s lang überhaupt keine Daten, obwohl deine Leitung ($lineText) und der Anbieter-Server normal antworteten – die Quelle dieses Senders beim Anbieter ist ausgesetzt."
            pf.bufferedMs in 0L..999L && stallKbps < needKbps * 0.8 && lineOk ->
                "Sender beim Anbieter" to "Der Sender lieferte nur ${mbit(stallKbps)}, gebraucht werden ca. ${mbit(needKbps)} – der Puffer lief leer, obwohl deine Leitung $lineText schaffte. Der Anbieter liefert diesen Sender zu langsam."
            pf.formatChange != null ->
                "Sender beim Anbieter" to "Der Sender hat kurz vorher mitten im Stream das Bildformat gewechselt (${pf.formatChange}). Das macht der Anbieter (z.B. Umschalten der Quelle) – danach bleibt das Bild bei vielen Geräten kurz oder ganz stehen."
            pf.droppedFrames >= 30 ->
                "App/Gerät" to "Das Gerät hat ${pf.droppedFrames} Bilder verworfen – es kam beim Entschlüsseln des Bildes nicht hinterher (Gerät überlastet oder zu schwach für diesen Sender)."
            stuckWithData ->
                "Bilddaten oder Decoder" to "Es lagen genug Daten vor (%.1f s Vorrat, Daten kamen weiter an), trotzdem kam kein neues Bild. Entweder schickt der Anbieter fehlerhafte Bilddaten oder der Bild-Decoder des Geräts hängt. Tritt es nur bei bestimmten Sendern auf, liegt es eher am Anbieter; bei allen Sendern eher am Gerät.".format(Locale.GERMANY, pf.bufferedMs / 1000.0)
            rssi != null && rssi!! < -75 -> "WLAN bei dir" to "Der WLAN-Empfang ist sehr schwach – Aussetzer im WLAN sind wahrscheinlich."
            pf.gapMs in 1_000L..2_999L ->
                "Sender beim Anbieter" to "Vom Sender kamen ${pf.gapMs / 1000} s keine Daten, Internet und Anbieter-Server antworteten aber normal – kurzer Aussetzer der Quelle beim Anbieter."
            else -> "Unklar" to "Internet, Anbieter-Server und Datenfluss sahen normal aus, und es lag kein Fehler im Player vor. Wahrscheinlich ein sehr kurzer Aussetzer – die Messwerte unten zeigen den Zustand im Moment der Störung."
        }
        return Stoerung(at, title, live, kind, player, cause, reason, facts)
    }

    private inline fun <T> timed(block: () -> T?): Pair<T?, Long> {
        val t0 = System.currentTimeMillis()
        val r = runCatching { block() }.getOrNull()
        return r to (System.currentTimeMillis() - t0)
    }

    private fun mbit(kbps: Int) = if (kbps >= 1000) "%.1f Mbit/s".format(Locale.GERMANY, kbps / 1000.0) else "$kbps kbit/s"

    private fun wifiWord(rssi: Int) = when {
        rssi >= -55 -> "sehr gut"
        rssi >= -65 -> "gut"
        rssi >= -72 -> "mittel"
        else -> "schwach"
    }

    /** Kurze Zusammenfassung: Ursachen mit Anzahl, haeufigste Sender. */
    fun summary(list: List<Stoerung>): String {
        if (list.isEmpty()) return "Bisher keine Störungen erkannt. Sobald Live-TV oder ein Film hängt oder abbricht, prüft PowerIPTV selbst, woran es liegt."
        val sb = StringBuilder()
        sb.append("${list.size} Störung(en) seit ${time.format(Date(list.first().at))}\n\n")
        list.groupingBy { it.cause }.eachCount().entries.sortedByDescending { it.value }.forEach { (c, n) ->
            sb.append("• $c: $n× (${n * 100 / list.size} %)\n")
        }
        val top = list.groupingBy { it.title }.eachCount().entries.sortedByDescending { it.value }.take(3)
        if (top.isNotEmpty()) {
            sb.append("\nAm häufigsten betroffen:\n")
            top.forEach { (t, n) -> sb.append("• $t: $n×\n") }
        }
        val main = list.groupingBy { it.cause }.eachCount().maxByOrNull { it.value }?.key
        sb.append("\nEinschätzung: ").append(
            when (main) {
                "Anbieter-Server" -> "Die meisten Störungen kamen vom Anbieter – dein Internet war in diesen Momenten in Ordnung."
                "Internet bei dir" -> "Die meisten Störungen lagen an der Internetverbindung beim Gerät."
                "WLAN bei dir" -> "Die meisten Störungen lagen am WLAN-Empfang beim Gerät."
                "Zugang anderweitig belegt" -> "Meist lief gleichzeitig ein anderes Gerät auf dem Zugang."
                "App/Gerät" -> "Die meisten Störungen kamen aus dem Player auf dem Gerät."
                "Sender beim Anbieter" -> "Die meisten Störungen lagen am Sender selbst beim Anbieter (keine oder zu wenig Daten, Formatwechsel) – dein Internet war in Ordnung."
                "Bilddaten oder Decoder" -> "Meist lagen Daten vor, aber das Bild blieb stehen – fehlerhafte Bilddaten vom Anbieter oder Decoder des Geräts (siehe betroffene Sender)."
                else -> "Kein eindeutiges Muster – Internet und Anbieter antworteten meist normal."
            },
        )
        return sb.toString()
    }

    /** Ausfuehrlicher Bericht (Text-Datei) fuer den Anbieter. */
    fun report(ctx: Context, version: String): String {
        val list = list(ctx)
        val sb = StringBuilder()
        sb.append("Störungsbericht – PowerIPTV $version\n")
        sb.append("Erstellt: ${time.format(Date())}\n")
        sb.append("Gerät: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n")
        sb.append("Bei jeder Störung hat die App sofort geprüft: Internet allgemein (neutraler Test), Internet-Geschwindigkeit, " +
            "Antwort des Anbieter-Servers, belegte Verbindungen, die Datenrate des Streams sowie Datenfluss, Puffer, verworfene Bilder und Formatwechsel im Player. " +
            "„Anbieter“ meint hier immer den IPTV-Anbieter (Server mit den Sendern), nicht den Internetanbieter. Zugangsdaten sind nicht enthalten.\n\n")
        sb.append("=== ZUSAMMENFASSUNG ===\n").append(summary(list)).append("\n\n")
        if (list.isNotEmpty()) sb.append("=== EINZELNE STÖRUNGEN (neueste zuerst) ===\n")
        list.asReversed().forEachIndexed { i, s ->
            sb.append("\n${i + 1}. ${time.format(Date(s.at))} – ${s.kind} – ${if (s.live) "Live: " else ""}${s.title}\n")
            sb.append("   Ergebnis: ${s.cause} – ${s.reason}\n")
            s.facts.forEach { sb.append("   · $it\n") }
        }
        return sb.toString()
    }
}
