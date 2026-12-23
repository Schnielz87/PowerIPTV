package com.poweriptv.app.link

import com.poweriptv.app.data.Profile
import com.poweriptv.app.data.ProfileType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/*
 * "Portiva Link": Geraete im Heimnetz finden, Zugaenge uebertragen und Wiedergabe weitergeben –
 * ohne Konto, ohne Cloud, ohne Chromecast. Geteilt zwischen Android und Windows (reines Kotlin/JVM);
 * die Samsung-TV-App spricht dasselbe Protokoll per XMLHttpRequest.
 *
 * Empfaenger (Android/Windows) betreiben einen kleinen HTTP-Dienst auf Port 47800 (TCP):
 *   GET  /portiva/hello            -> wer bin ich (Name, Plattform)
 *   POST /portiva/play             -> Film/Sender hier weiterschauen (LinkPlay)
 *   POST /portiva/pair             -> Zugang uebernehmen, nur mit dem gerade angezeigten Code (LinkPair)
 *   GET  /portiva/offer/<code>     -> Zugang abholen (fuer Samsung-TV, der selbst keinen Dienst anbieten darf)
 * Gefunden wird per UDP-Rundruf (Port 47801) und zusaetzlich per Suche im eigenen Netz (/24).
 */

const val LINK_PORT = 47800
const val LINK_UDP_PORT = 47801
private const val DISCOVER_MSG = "PORTIVA_DISCOVER"

@Serializable
data class LinkAccount(
    val name: String,
    val type: String,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val epgUrl: String = "",
)

@Serializable
data class LinkHello(
    val app: String = "portiva",
    val name: String,
    val platform: String,
    val port: Int,
    val receive: Boolean = true,
)

@Serializable
data class LinkPlay(
    val title: String,
    val url: String,
    val live: Boolean,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val logo: String? = null,
    val from: String = "",
)

@Serializable
data class LinkPair(val code: String, val account: LinkAccount, val from: String = "")

data class LinkDevice(val name: String, val platform: String, val host: String, val port: Int)

/** Inhalt der QR-Codes. */
object LinkCodes {
    private const val ACCOUNT_PREFIX = "PORTIVA1:"
    private const val PAIR_PREFIX = "PORTIVA-PAIR:"
    private val random = SecureRandom()
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Lokale Dateien (M3U-Datei) lassen sich nicht uebertragen. */
    fun canTransfer(p: Profile) = p.type != ProfileType.M3U_FILE

    fun toAccount(p: Profile) = LinkAccount(p.name, p.type.name, p.serverUrl, p.username, p.password, p.m3uUrl, p.epgUrl)

    fun toProfile(a: LinkAccount, id: String) = Profile(
        id = id, name = a.name.ifBlank { "Zugang" },
        type = runCatching { ProfileType.valueOf(a.type) }.getOrDefault(if (a.m3uUrl.isNotBlank()) ProfileType.M3U_URL else ProfileType.XTREAM),
        serverUrl = a.serverUrl, username = a.username, password = a.password, m3uUrl = a.m3uUrl, epgUrl = a.epgUrl,
    )

    /** QR eines Zugangs (zum Scannen mit Handy/Tablet). */
    fun accountQr(a: LinkAccount): String = ACCOUNT_PREFIX + base64UrlEncode(json.encodeToString(a).toByteArray(Charsets.UTF_8))

    fun parseAccountQr(text: String): LinkAccount? {
        val t = text.trim()
        if (!t.startsWith(ACCOUNT_PREFIX)) return null
        return runCatching { json.decodeFromString<LinkAccount>(String(base64UrlDecode(t.removePrefix(ACCOUNT_PREFIX)), Charsets.UTF_8)) }.getOrNull()
    }

    /** QR des empfangenden Geraets: Adresse + Einmal-Code. port = 0 -> Geraet holt selbst ab (Samsung-TV). */
    fun pairQr(ip: String, port: Int, code: String) = "$PAIR_PREFIX$ip:$port:$code"

    data class PairTarget(val host: String, val port: Int, val code: String)

    fun parsePairQr(text: String): PairTarget? {
        val t = text.trim()
        if (!t.startsWith(PAIR_PREFIX)) return null
        val parts = t.removePrefix(PAIR_PREFIX).split(":")
        // 4. Teil (Geraetenummer aus Version 1.1.143) wird ignoriert
        if (parts.size != 3 && parts.size != 4) return null
        val port = parts[1].toIntOrNull() ?: return null
        return PairTarget(parts[0], port, parts[2])
    }

    fun isPortivaQr(text: String) = text.trim().let { it.startsWith(ACCOUNT_PREFIX) || it.startsWith(PAIR_PREFIX) }

    fun newCode(): String = (100000 + random.nextInt(900000)).toString()

    /** IPv4-Adresse im Heimnetz (WLAN/LAN). */
    /**
     * Alle eigenen Heimnetz-Adressen (IPv4). Wichtig, wenn das Geraet in zwei Netzen haengt – z.B. Handy im
     * Reha-/Hotel-WLAN UND mit eigenem Hotspot fuer den TV-Stick: gesucht werden muss dann in beiden Netzen.
     */
    fun localIpv4s(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }
            .distinct()
    }.getOrDefault(emptyList())

    fun localIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .sortedBy { n -> val nm = n.name.lowercase(); if (nm.startsWith("wlan") || nm.startsWith("eth") || nm.startsWith("en") || nm.startsWith("wi")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()

    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun base64UrlEncode(data: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xff
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xff else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xff else -1
            sb.append(B64[b0 shr 2])
            sb.append(B64[((b0 and 3) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            if (b1 >= 0) sb.append(B64[((b1 and 15) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)])
            if (b2 >= 0) sb.append(B64[b2 and 63])
            i += 3
        }
        return sb.toString()
    }

    fun base64UrlDecode(s: String): ByteArray {
        val clean = s.trim().replace('+', '-').replace('/', '_').trimEnd('=')
        val out = ByteArrayOutputStream()
        var buf = 0
        var bits = 0
        for (c in clean) {
            val v = B64.indexOf(c)
            if (v < 0) continue
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buf shr bits) and 0xff)
            }
        }
        return out.toByteArray()
    }
}

/**
 * Schutz des Empfangs-Dienstes (geteilt Android/Windows):
 *  - nur Geraete aus dem eigenen Heimnetz (private/lokale Adressen) werden bedient,
 *  - Webseiten im Browser duerfen keine Befehle schicken (Origin-Pruefung, Schutz vor DNS-Rebinding per Host-Pruefung),
 *  - falsche Codes werden gezaehlt: nach 5 Fehlversuchen ist das Geraet 10 Minuten gesperrt (kein Durchprobieren),
 *  - nur gueltige Stream-Adressen (http/https/rtsp/rtmp) und begrenzte Feldlaengen werden angenommen.
 */
object LinkSecurity {
    private const val WINDOW_MS = 10 * 60_000L
    private const val MAX_FAILS_PER_HOST = 5
    private const val MAX_FAILS_TOTAL = 25
    private val fails = ConcurrentHashMap<String, MutableList<Long>>()
    private val totalFails = java.util.Collections.synchronizedList(mutableListOf<Long>())

    /** Adresse aus dem Heimnetz? (10/8, 172.16/12, 192.168/16, 169.254/16, Loopback, IPv6 fe80::/10 und fc00::/7) */
    fun isLocal(a: InetAddress?): Boolean {
        if (a == null) return false
        if (a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress) return true
        if (a is java.net.Inet6Address) {
            val b0 = a.address[0].toInt() and 0xff
            if (b0 and 0xfe == 0xfc) return true // Unique Local Address (fc00::/7)
        }
        return false
    }

    /** Anfrage aus einer Webseite im Browser (CSRF)? Apps (Android, Windows, iOS, Receiver) schicken keinen Origin,
     *  die Samsung-TV-App "file://" bzw. "null". */
    fun isWebsiteOrigin(origin: String?): Boolean {
        val o = origin?.trim()?.lowercase() ?: return false
        return o.startsWith("http://") || o.startsWith("https://")
    }

    /** Host-Kopfzeile muss eine IP-Adresse oder ein lokaler Name sein – Schutz gegen DNS-Rebinding. */
    fun isLocalHostHeader(host: String?): Boolean {
        if (host.isNullOrBlank()) return true
        var h = host.trim().lowercase()
        if (h.startsWith("[")) return h.substringBefore(']').length > 1 // IPv6-Literal
        h = h.substringBefore(':')
        if (h.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))) return true
        if (!h.contains('.')) return true // localhost, Geraetename
        return listOf(".local", ".lan", ".home", ".home.arpa", ".fritz.box", ".box", ".internal").any { h.endsWith(it) }
    }

    private fun recent(list: MutableList<Long>, now: Long): Int {
        synchronized(list) { list.removeAll { it < now - WINDOW_MS }; return list.size }
    }

    /** Gesperrt wegen zu vieler falscher Codes? */
    fun blocked(host: String): Boolean {
        val now = System.currentTimeMillis()
        val l = fails[host]
        return (l != null && recent(l, now) >= MAX_FAILS_PER_HOST) || recent(totalFails, now) >= MAX_FAILS_TOTAL
    }

    fun fail(host: String) {
        val now = System.currentTimeMillis()
        val l = fails.getOrPut(host) { java.util.Collections.synchronizedList(mutableListOf()) }
        synchronized(l) { l.add(now) }
        synchronized(totalFails) { totalFails.add(now) }
    }

    fun success(host: String) { fails.remove(host) }

    private fun okUrl(u: String?, max: Int = 4096, schemes: List<String> = listOf("http://", "https://")): Boolean {
        if (u.isNullOrEmpty()) return true
        if (u.length > max || u.any { it.code < 0x20 }) return false
        val l = u.lowercase()
        return schemes.any { l.startsWith(it) }
    }

    fun validPlay(p: LinkPlay): Boolean =
        p.url.isNotBlank() && okUrl(p.url, schemes = listOf("http://", "https://", "rtsp://", "rtmp://")) &&
            okUrl(p.logo, 2048) && p.title.length <= 300 && p.from.length <= 100 &&
            p.positionMs >= 0 && p.durationMs >= 0

    /** Zugangs-Adresse: auch ohne "http://" erlaubt (wird spaeter ergaenzt), aber kein fremdes Schema (file:, content:, …). */
    private fun okServer(u: String, max: Int = 4096): Boolean {
        if (u.isEmpty()) return true
        if (u.length > max || u.any { it.code < 0x20 }) return false
        val l = u.lowercase()
        return if (Regex("^[a-z][a-z0-9+.-]*:(?!\\d)").containsMatchIn(l)) l.startsWith("http://") || l.startsWith("https://") else true
    }

    fun validAccount(a: LinkAccount): Boolean =
        a.name.length <= 100 && a.username.length <= 256 && a.password.length <= 256 &&
            okServer(a.serverUrl, 2048) && okServer(a.m3uUrl) && okServer(a.epgUrl) && a.type.length <= 20

    /** Codes in gleichbleibender Zeit vergleichen. */
    fun sameCode(a: String?, b: String?): Boolean =
        a != null && b != null && java.security.MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
}

/**
 * Empfangs-Dienst (Android/Windows). Laeuft im Hintergrund, solange die App offen ist.
 * onPlay/onPair werden auf einem Hintergrund-Thread aufgerufen und liefern true bei Erfolg.
 */
class LinkService(
    private val deviceName: () -> String,
    private val platform: String,
    private val onPlay: (LinkPlay) -> Boolean,
    private val onPair: (LinkPair) -> Boolean,
    /** Synchronisieren: Stand des anderen Geraets zusammenfuehren; null = Zugang hier nicht vorhanden. */
    private val onSync: ((SyncRequest) -> SyncReply?)? = null,
) {
    private val json = LinkCodes.json
    @Volatile var port: Int = 0
        private set
    @Volatile private var server: ServerSocket? = null
    @Volatile private var udp: DatagramSocket? = null
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "portiva-link").apply { isDaemon = true } }
    /** Zugaenge zum Abholen (Samsung-TV): Code -> (Zugang, gueltig bis). */
    private val offers = ConcurrentHashMap<String, Pair<LinkAccount, Long>>()
    /** Wird aufgerufen, wenn ein angebotener Zugang abgeholt wurde. */
    @Volatile var onOfferTaken: ((LinkAccount) -> Unit)? = null

    /** Handy-Eingabe (QR am Fernseher): Einmal-Token -> (Feldname, Empfaenger, gueltig bis). */
    private class PhoneInput(val label: String, val onText: (String) -> Unit, val until: Long)
    private val inputs = ConcurrentHashMap<String, PhoneInput>()

    /**
     * Eingabe uebers Handy oeffnen: liefert die Adresse fuer den QR-Code (oder null ohne WLAN/Dienst).
     * Das Handy oeffnet sie im Browser, tippt/fuegt den Text ein und schickt ihn ab -> onText (Hintergrund-Thread).
     */
    fun openPhoneInput(label: String, onText: (String) -> Unit): Pair<String, String>? {
        val ip = LinkCodes.localIpv4() ?: return null
        if (port == 0) return null
        val b = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val token = b.joinToString("") { "%02x".format(it) }
        inputs.entries.removeIf { it.value.until < System.currentTimeMillis() }
        inputs[token] = PhoneInput(label.take(80), onText, System.currentTimeMillis() + 10 * 60_000L)
        return token to "http://$ip:$port/portiva/input/$token"
    }

    fun closePhoneInput(token: String) { inputs.remove(token) }

    private fun htmlEscape(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun inputPage(label: String, msg: String? = null, done: Boolean = false): String = """<!doctype html>
<html lang="de"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Portiva – Eingabe</title>
<style>body{font-family:system-ui,sans-serif;background:#0A1020;color:#fff;margin:0;padding:24px}
h1{font-size:20px}label{display:block;margin:16px 0 8px;color:#9FB1C9}
textarea{width:100%;box-sizing:border-box;font-size:18px;padding:12px;border-radius:10px;border:1px solid #2A3A55;background:#121A2E;color:#fff;min-height:90px}
button{margin-top:16px;width:100%;font-size:18px;padding:14px;border:0;border-radius:10px;background:#1E6BFF;color:#fff}
.ok{color:#4ADE80;font-size:18px}</style></head><body>
<h1>Portiva – Eingabe für den Fernseher</h1>
${if (done) "<p class=\"ok\">✓ Übertragen – du kannst diese Seite schließen.</p>" else """<form method="post">
<label for="t">${htmlEscape(label)}</label>
<textarea id="t" name="text" autofocus autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="Hier tippen oder einfügen"></textarea>
<button type="submit">An den Fernseher senden</button></form>"""}
${msg?.let { "<p>${htmlEscape(it)}</p>" } ?: ""}
</body></html>"""

    /** GET zeigt das Formular, POST uebergibt den Text. Token ist Einmal-Schluessel (128 Bit) gegen fremde Anfragen. */
    private fun routeInput(method: String, path: String, body: String, peer: String): Pair<Int, String> {
        if (LinkSecurity.blocked(peer)) return 429 to inputPage("", "Zu viele Versuche – bitte 10 Minuten warten.")
        val token = path.removePrefix("/portiva/input/")
        inputs.entries.removeIf { it.value.until < System.currentTimeMillis() }
        val key = inputs.keys.firstOrNull { LinkSecurity.sameCode(it, token) }
        val entry = key?.let { inputs[it] }
        if (key == null || entry == null) { LinkSecurity.fail(peer); return 404 to inputPage("", "Dieser QR-Code ist abgelaufen. Bitte am Fernseher neu öffnen.") }
        return when (method) {
            "GET" -> 200 to inputPage(entry.label)
            "POST" -> {
                val raw = body.split('&').firstOrNull { it.startsWith("text=") }?.substringAfter('=') ?: ""
                val text = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault("")
                    .replace("\r", "").trim().take(4000)
                if (text.isEmpty()) return 200 to inputPage(entry.label, "Bitte erst etwas eingeben.")
                inputs.remove(key)
                LinkSecurity.success(peer)
                runCatching { entry.onText(text) }
                200 to inputPage(entry.label, done = true)
            }
            else -> 405 to inputPage("", "Nicht erlaubt")
        }
    }

    fun start() {
        if (server != null) return
        pool.execute {
            for (p in LINK_PORT..LINK_PORT + 5) {
                if (p == LINK_UDP_PORT) continue
                val s = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(p)) } }.getOrNull() ?: continue
                server = s; port = p
                break
            }
            val s = server ?: return@execute
            pool.execute(::udpLoop)
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                pool.execute { handle(c) }
            }
        }
    }

    fun stop() {
        runCatching { server?.close() }; server = null
        runCatching { udp?.close() }; udp = null
    }

    fun hello() = LinkHello(name = deviceName(), platform = platform, port = port)

    /** Zugang zum Abholen bereitstellen (Samsung-TV holt ihn mit dem Code ab), 5 Minuten gueltig. */
    fun offer(code: String, account: LinkAccount) {
        offers[code] = account to System.currentTimeMillis() + 5 * 60_000L
    }

    private fun udpLoop() {
        val sock = runCatching { DatagramSocket(null as java.net.SocketAddress?).apply { reuseAddress = true; broadcast = true; bind(InetSocketAddress(LINK_UDP_PORT)) } }.getOrNull() ?: return
        udp = sock
        val buf = ByteArray(512)
        while (!sock.isClosed) {
            val pkt = DatagramPacket(buf, buf.size)
            runCatching { sock.receive(pkt) }.onFailure { if (sock.isClosed) return }
            if (!LinkSecurity.isLocal(pkt.address)) continue
            if (String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim() != DISCOVER_MSG) continue
            if (port == 0) continue
            val reply = json.encodeToString(hello()).toByteArray(Charsets.UTF_8)
            runCatching { sock.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port)) }
        }
    }

    private fun handle(c: Socket) {
        c.use { sock ->
            // Nur Geraete aus dem eigenen Heimnetz – alles andere wird ohne Antwort geschlossen
            if (!LinkSecurity.isLocal(sock.inetAddress)) return
            sock.soTimeout = 8000
            val input = sock.getInputStream()
            val head = readHead(input) ?: return
            val lines = head.split("\r\n")
            val req = lines.first().split(" ")
            if (req.size < 2) return
            val method = req[0].uppercase()
            val path = req[1].substringBefore('?')
            fun header(name: String) = lines.drop(1).firstOrNull { it.lowercase().startsWith("$name:") }?.substringAfter(':')?.trim()
            val length = header("content-length")?.toIntOrNull() ?: 0
            val peer = sock.inetAddress.hostAddress ?: "?"
            val isInput = path.startsWith("/portiva/input/")
            val (code, text) = when {
                !LinkSecurity.isLocalHostHeader(header("host")) -> 403 to """{"ok":false,"error":"Nicht erlaubt"}"""
                // Handy-Eingabe: eigene Seite des Fernsehers (Formular schickt Origin mit) – geschuetzt durch Einmal-Token
                isInput -> if (length > 64_000) 413 to "" else routeInput(method, path,
                    if (length > 0) String(readExactly(input, length), Charsets.UTF_8) else "", peer)
                LinkSecurity.isWebsiteOrigin(header("origin")) ->
                    403 to """{"ok":false,"error":"Nicht erlaubt"}"""
                length > (if (path == "/portiva/sync") 4_000_000 else 64_000) -> 413 to """{"ok":false}"""
                else -> {
                    val body = if (length > 0) String(readExactly(input, length), Charsets.UTF_8) else ""
                    route(method, path, body, peer)
                }
            }
            val bytes = text.toByteArray(Charsets.UTF_8)
            val out = sock.getOutputStream()
            out.write((
                "HTTP/1.1 $code ${if (code < 300) "OK" else "Error"}\r\n" +
                    (if (isInput) "Content-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n"
                    else "Content-Type: application/json; charset=utf-8\r\n") +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                    "Access-Control-Allow-Headers: Content-Type\r\n" +
                    "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                ).toByteArray(Charsets.UTF_8))
            out.write(bytes)
            out.flush()
        }
    }

    private fun route(method: String, path: String, body: String, peer: String): Pair<Int, String> {
        if (method == "OPTIONS") return 204 to ""
        val guarded = path == "/portiva/pair" || path.startsWith("/portiva/offer/")
        if (guarded && LinkSecurity.blocked(peer)) {
            return 429 to """{"ok":false,"error":"Zu viele falsche Codes – bitte 10 Minuten warten"}"""
        }
        return when {
            method == "GET" && path == "/portiva/hello" -> 200 to json.encodeToString(hello())
            method == "POST" && path == "/portiva/play" -> {
                val p = runCatching { json.decodeFromString<LinkPlay>(body) }.getOrNull()
                if (p == null || !LinkSecurity.validPlay(p)) return 400 to """{"ok":false,"error":"Ungueltige Adresse"}"""
                if (onPlay(p)) 200 to """{"ok":true}""" else 409 to """{"ok":false,"error":"PowerIPTV ist auf dem Geraet nicht geoeffnet"}"""
            }
            method == "POST" && path == "/portiva/pair" -> {
                val p = runCatching { json.decodeFromString<LinkPair>(body) }.getOrNull()
                if (p == null || !LinkSecurity.validAccount(p.account)) { LinkSecurity.fail(peer); return 400 to """{"ok":false}""" }
                if (onPair(p)) { LinkSecurity.success(peer); 200 to """{"ok":true}""" } else {
                    LinkSecurity.fail(peer)
                    403 to """{"ok":false,"error":"Code passt nicht"}"""
                }
            }
            method == "POST" && path == "/portiva/sync" -> {
                val r = runCatching { json.decodeFromString<SyncRequest>(body) }.getOrNull()
                if (r == null || !Regex("[0-9a-f]{64}").matches(r.account)) return 400 to """{"ok":false}"""
                val reply = runCatching { onSync?.invoke(r) }.getOrNull()
                    ?: SyncReply(false, name = deviceName(), error = "Benutzer auf „${deviceName()}“ nicht eingerichtet", unknown = true)
                200 to json.encodeToString(reply)
            }
            method == "GET" && path.startsWith("/portiva/offer/") -> {
                val code = path.removePrefix("/portiva/offer/")
                // Abgelaufene Angebote entfernen. Liegt gar nichts bereit, ist eine Nachfrage kein Fehlversuch
                // (der Samsung-TV fragt alle paar Sekunden nach, bis am Handy gescannt wurde).
                offers.entries.removeIf { it.value.second < System.currentTimeMillis() }
                if (offers.isEmpty()) return 404 to """{"ok":false}"""
                val key = offers.keys.firstOrNull { LinkSecurity.sameCode(it, code) }
                val o = key?.let { offers[it] }
                if (key == null || o == null || o.second < System.currentTimeMillis()) {
                    LinkSecurity.fail(peer)
                    return 404 to """{"ok":false}"""
                }
                offers.remove(key)
                LinkSecurity.success(peer)
                onOfferTaken?.invoke(o.first)
                200 to json.encodeToString(o.first)
            }
            else -> 404 to """{"ok":false}"""
        }
    }

    private fun readHead(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        var last4 = 0
        while (buf.size() < 16_384) {
            val b = runCatching { input.read() }.getOrDefault(-1)
            if (b < 0) return null
            buf.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0d0a0d0a) return String(buf.toByteArray(), Charsets.ISO_8859_1)
        }
        return null
    }

    private fun readExactly(input: InputStream, n: Int): ByteArray {
        val out = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = runCatching { input.read(out, off, n - off) }.getOrDefault(-1)
            if (r < 0) break
            off += r
        }
        return out.copyOf(off)
    }
}

/** Sender-Seite: Geraete finden und Inhalte schicken (blockierend – im Hintergrund aufrufen). */
object LinkClient {
    private val json = LinkCodes.json

    /** Andere Portiva-Geraete im Heimnetz (UDP-Rundruf + Suche im eigenen /24-Netz). */
    fun discover(ownPort: Int = 0, timeoutMs: Int = 1800, extraHosts: List<String> = emptyList()): List<LinkDevice> {
        val found = ConcurrentHashMap<String, LinkDevice>()
        val selfs = LinkCodes.localIpv4s().ifEmpty { listOfNotNull(LinkCodes.localIpv4()) }
        val pool = Executors.newFixedThreadPool(48)
        // 0) Per IP-Adresse eingetragene Geraete (auch in anderem Netzbereich, z.B. Receiver am LAN-Kabel)
        extraHosts.forEach { e -> pool.execute { probe(e)?.let { d -> found.putIfAbsent(d.host, d) } } }
        // 1) UDP-Rundruf
        pool.execute {
            runCatching {
                DatagramSocket().use { s ->
                    s.broadcast = true
                    s.soTimeout = 300
                    val msg = DISCOVER_MSG.toByteArray(Charsets.UTF_8)
                    val targets = listOf(InetAddress.getByName("255.255.255.255")) + selfs.mapNotNull { broadcastOf(it) }
                    repeat(2) { targets.forEach { t -> runCatching { s.send(DatagramPacket(msg, msg.size, t, LINK_UDP_PORT)) } } }
                    val end = System.currentTimeMillis() + timeoutMs
                    val buf = ByteArray(1024)
                    while (System.currentTimeMillis() < end) {
                        val pkt = DatagramPacket(buf, buf.size)
                        try { s.receive(pkt) } catch (e: SocketTimeoutException) { continue }
                        val h = runCatching { json.decodeFromString<LinkHello>(String(pkt.data, 0, pkt.length, Charsets.UTF_8)) }.getOrNull() ?: continue
                        val host = pkt.address.hostAddress ?: continue
                        if (host in selfs && h.port == ownPort) continue
                        found[host] = LinkDevice(h.name, h.platform, host, h.port)
                    }
                }
            }
        }
        // 2) Direkte Suche in jedem eigenen Netz (falls der Router Rundrufe blockiert) – auch im eigenen Hotspot
        for (prefix in selfs.map { it.substringBeforeLast('.') }.distinct()) {
            for (i in 1..254) {
                val host = "$prefix.$i"
                if (host in selfs) continue
                pool.execute { hello(host, LINK_PORT, 500)?.let { h -> found.putIfAbsent(host, LinkDevice(h.name, h.platform, host, h.port)) } }
            }
        }
        pool.shutdown()
        pool.awaitTermination(timeoutMs + 4000L * selfs.size.coerceAtLeast(1), TimeUnit.MILLISECONDS)
        pool.shutdownNow()
        return found.values.filter { it.port > 0 }.sortedBy { it.name.lowercase() }
    }

    /** Geraet unter "IP" oder "IP:Port" pruefen. */
    fun probe(address: String, timeoutMs: Int = 2500): LinkDevice? {
        val a = address.trim().removePrefix("http://").trimEnd('/')
        val host = a.substringBefore(':').trim()
        if (host.isEmpty()) return null
        val port = a.substringAfter(':', "").toIntOrNull() ?: LINK_PORT
        val h = hello(host, port, timeoutMs) ?: return null
        return LinkDevice(h.name, h.platform, host, if (h.port > 0) h.port else port)
    }

    fun hello(host: String, port: Int, timeoutMs: Int = 1500): LinkHello? = runCatching {
        val c = URL("http://$host:$port/portiva/hello").openConnection() as HttpURLConnection
        c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
        c.useCaches = false
        try {
            if (c.responseCode != 200) null
            else json.decodeFromString<LinkHello>(c.inputStream.bufferedReader().readText()).takeIf { it.app == "portiva" }
        } finally { c.disconnect() }
    }.getOrNull()

    /** Liefert null bei Erfolg, sonst eine Fehlermeldung. */
    fun sendPlay(d: LinkDevice, play: LinkPlay): String? = post(d.host, d.port, "/portiva/play", json.encodeToString(play))

    fun sendPair(host: String, port: Int, pair: LinkPair): String? = post(host, port, "/portiva/pair", json.encodeToString(pair))

    /** Synchronisieren mit einem Geraet: eigener Stand hin, zusammengefuehrter Stand zurueck. */
    fun sync(d: LinkDevice, req: SyncRequest): SyncReply = try {
        val c = URL("http://${d.host}:${d.port}/portiva/sync").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 4000; c.readTimeout = 20000
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(json.encodeToString(req).toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val text = runCatching { (if (code < 300) c.inputStream else c.errorStream)?.bufferedReader()?.readText() }.getOrNull().orEmpty()
        c.disconnect()
        if (code == 404) SyncReply(false, name = d.name, error = "PowerIPTV auf „${d.name}“ ist zu alt – bitte dort aktualisieren")
        else runCatching { json.decodeFromString<SyncReply>(text) }.getOrNull() ?: SyncReply(false, name = d.name, error = "Fehler $code")
    } catch (e: Exception) {
        SyncReply(false, name = d.name, error = "„${d.name}“ nicht erreichbar")
    }

    private fun post(host: String, port: Int, path: String, body: String): String? = try {
        val c = URL("http://$host:$port$path").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 4000; c.readTimeout = 8000
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val text = runCatching { (if (code < 300) c.inputStream else c.errorStream)?.bufferedReader()?.readText() }.getOrNull().orEmpty()
        c.disconnect()
        when {
            code in 200..299 -> null
            code == 403 -> "Der Code passt nicht mehr – bitte am anderen Gerät neu anzeigen lassen"
            code == 409 -> "PowerIPTV ist auf dem anderen Gerät nicht geöffnet"
            else -> Regex("\"error\":\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: "Fehler $code"
        }
    } catch (e: Exception) {
        "Gerät nicht erreichbar (gleiches WLAN? PowerIPTV dort geöffnet?)"
    }

    private fun broadcastOf(ip: String): InetAddress? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.interfaceAddresses }
            .firstOrNull { it.address.hostAddress == ip }?.broadcast
    }.getOrNull()
}
