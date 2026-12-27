package com.poweriptv.app.free

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Kostenlose Sender von Pluto TV (ohne Anmeldung). Pluto vergibt beim Start eine Sitzung; damit wird die
 * Sender-Adresse gebaut, die jeder HLS-Player abspielen kann. Geteilt zwischen Android und Windows.
 * Hinweis: Das ist keine offizielle Schnittstelle fuer fremde Apps – Pluto kann sie jederzeit aendern.
 */
object PlutoTv {
    /** Fest eingebaute Sender (Pluto-Kennung fuer Deutschland). */
    data class Channel(val id: String, val title: String)

    val DAZN_DARTS = Channel("64b67f0424ade50008a3be17", "DAZN Darts (Pluto TV)")

    private val json = Json { ignoreUnknownKeys = true }
    private val clientId: String by lazy { UUID.randomUUID().toString() }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Abspiel-Adresse (HLS) fuer einen Sender. Blockiert (Netz) – im Hintergrund aufrufen. */
    fun streamUrl(channel: Channel): String {
        val q = listOf(
            "appName" to "web", "appVersion" to "9.10.0", "deviceVersion" to "120.0.0", "deviceModel" to "web",
            "deviceMake" to "chrome", "deviceType" to "web", "clientID" to clientId, "clientModelNumber" to "1.0.0",
            "serverSideAds" to "false", "channelID" to channel.id,
        ).joinToString("&") { (k, v) -> "$k=${enc(v)}" }
        val c = URL("https://boot.pluto.tv/v4/start?$q").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        val body = try {
            if (c.responseCode !in 200..299) error("Pluto TV antwortet nicht (HTTP ${c.responseCode})")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
        val root = json.parseToJsonElement(body).jsonObject
        val stitcher = (root["servers"] as? JsonObject)?.get("stitcher")?.jsonPrimitive?.content
            ?: "https://cfd-v4-service-channel-stitcher-use1-1.prd.pluto.tv"
        val params = root["stitcherParams"]?.jsonPrimitive?.content ?: error("Pluto TV: keine Sitzung")
        val token = root["sessionToken"]?.jsonPrimitive?.content ?: error("Pluto TV: keine Sitzung")
        return "$stitcher/v2/stitch/hls/channel/${channel.id}/master.m3u8?$params&jwt=$token&masterJWTPassthrough=true"
    }
}
