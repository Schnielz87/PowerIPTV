package com.poweriptv.app.ai

import com.poweriptv.app.data.ContentItem
import com.poweriptv.app.data.ContentSource
import com.poweriptv.app.data.ContentType
import com.poweriptv.app.data.Category
import com.poweriptv.app.data.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class Recommendation(
    val title: String,
    val type: ContentType,
    val reason: String,
    /** Passender Eintrag im Katalog des Anbieters (direkt abspielbar). */
    val item: ContentItem?,
)

/**
 * Personalisierte Empfehlungen ueber die ChatGPT/OpenAI-API (Chat Completions).
 * Der API-Schluessel wird verschluesselt gespeichert. Es werden nur Titel
 * (Verlauf, Favoriten, Katalog-Auszug) uebertragen – keine Zugangsdaten.
 */
class AiRecommender(
    private val http: () -> OkHttpClient,
    private val secure: SecretStore,
    /** Modellname (z.B. gpt-4o-mini) und API-Adresse aus den Einstellungen der Plattform. */
    private val model: () -> String,
    private val baseUrl: () -> String,
    /** Kindergesicherte Kategorien (werden nicht empfohlen). Geteilt mit Windows/. */
    private val lockedIds: (profileId: String, type: ContentType, categories: List<Category>) -> Set<String>,
    private val json: Json,
    /** "Mit ChatGPT anmelden" (Abo statt API-Schluessel). Hat Vorrang, wenn angemeldet. */
    val chatGpt: ChatGptAuth? = null,
) {
    /** KI nutzbar: per ChatGPT-Anmeldung oder eigenem API-Schluessel. */
    fun isReady() = chatGpt?.signedIn == true || hasApiKey()
    private fun usingChatGpt() = chatGpt?.signedIn == true
    private fun modelLabel() = if (usingChatGpt()) "ChatGPT-Abo${chatGpt?.model?.let { " · $it" } ?: ""}" else model()

    fun apiKey(): String? = secure.read(KEY_FILE)
    fun hasApiKey() = !apiKey().isNullOrBlank()
    fun setApiKey(key: String?) = secure.write(KEY_FILE, key?.trim()?.ifBlank { null })

    /** Prueft den Schluessel mit einer Mini-Anfrage. */
    suspend fun testConnection(): String = withContext(Dispatchers.IO) {
        val content = chat(
            system = "Antworte nur mit einem JSON-Objekt.",
            user = "Gib {\"ok\": true} zurueck.",
        )
        if (content.contains("ok")) "Verbindung erfolgreich (${modelLabel()})" else "Unerwartete Antwort"
    }

    suspend fun recommend(
        source: ContentSource,
        history: List<ContentItem>,
        favorites: List<ContentItem>,
        wish: String,
    ): List<Recommendation> = withContext(Dispatchers.IO) {
        if (!isReady()) throw IOException("KI nicht eingerichtet: Einstellungen → KI-Empfehlungen → „Mit ChatGPT anmelden“ oder API-Schlüssel.")

        // Kompletter Katalog (ohne kindergesicherte Kategorien) + Sprache je Titel (aus Titel- oder Kategorie-Praefix)
        val catalog = mutableListOf<ContentItem>()
        val catLang = HashMap<String, String?>()
        for (type in listOf(ContentType.MOVIE, ContentType.SERIES)) {
            val cats = runCatching { source.categories(type) }.getOrDefault(emptyList())
            cats.forEach { catLang["${type.name}|${it.id}"] = com.poweriptv.app.ui.components.categoryLanguage(it.name) }
            val locked = lockedIds(source.profile.id, type, cats)
            catalog += runCatching { source.items(type, null) }.getOrDefault(emptyList()).filterNot { it.categoryId in locked }
        }
        if (catalog.isEmpty()) throw IOException("Keine Filme oder Serien im Katalog gefunden.")
        fun langOf(i: ContentItem): String? =
            titleLang(i.name) ?: catLang["${i.type.name}|${i.categoryId}"]
        // Gewuenschte Sprache: aus dem Wunsch ("auf deutsch", "englisch") – sonst Deutsch bevorzugen, wenn vorhanden
        val w = wish.lowercase()
        val wantLang = when {
            Regex("""\b(englisch|english|original)""").containsMatchIn(w) -> "EN"
            Regex("""\b(t[uü]rkisch|turkish)""").containsMatchIn(w) -> "TR"
            else -> "DE"
        }
        val strictLang = Regex("""\b(deutsch|german|englisch|english|t[uü]rkisch)""").containsMatchIn(w)
        // Index: normalisierter Titel -> alle Varianten (z.B. "Breaking Bad # DE" und "Breaking Bad # EN")
        val index = catalog.groupBy { normalize(cleanTitle(it.name)) }.filterKeys { it.length >= 2 }

        fun label(i: ContentItem) = "${cleanTitle(i.name)} [${if (i.type == ContentType.SERIES) "Serie" else "Film"}]"
        val seen = history.map { cleanTitle(it.name) }.distinct()
        val user = buildString {
            appendLine("Zuletzt gesehen: ${history.take(30).joinToString("; ") { label(it) }.ifBlank { "nichts" }}")
            appendLine("Favoriten: ${favorites.take(30).joinToString("; ") { label(it) }.ifBlank { "keine" }}")
            appendLine(if (wish.isNotBlank()) "Wunsch des Nutzers: $wish" else "Kein besonderer Wunsch – empfiehl passend zum Geschmack.")
        }
        val system = """
            Du bist ein sehr guter Film- und Serien-Experte in einer IPTV-App (deutschsprachiger Nutzer).
            Erfuelle den Wunsch des Nutzers genau (Thema, Genre, Stimmung, Film oder Serie). Ohne Wunsch: passend zu Verlauf und Favoriten.
            Nenne 40 bekannte, gut bewertete, wirklich passende Titel – die wichtigsten Klassiker zuerst, dann weitere.
            Nenne zu jedem den Originaltitel UND den deutschen Titel (falls anders), das Erscheinungsjahr und den Typ.
            Empfiehl nichts, was der Nutzer schon gesehen hat: ${seen.take(40).joinToString("; ").ifBlank { "-" }}.
            Begruende jeden Titel auf Deutsch in max. 18 Woertern, konkret zum Wunsch (keine Floskeln wie "auf Deutsch verfuegbar").
            Antworte NUR als JSON: {"recommendations":[{"title":"Originaltitel","title_de":"Deutscher Titel","year":2008,"type":"movie|series","reason":"..."}]}
        """.trimIndent()

        val content = chat(system, user)
        val root = runCatching { json.parseToJsonElement(jsonPart(content)).jsonObject }.getOrNull()
            ?: throw IOException("Antwort der KI konnte nicht gelesen werden")
        val recs = (root["recommendations"] as? JsonArray).orEmpty()

        // Vorschlaege im kompletten Angebot suchen (Originaltitel, deutscher Titel; exakt, sonst Anfang/Teil)
        fun find(names: List<String>, type: ContentType): ContentItem? {
            val keys = names.map { normalize(cleanTitle(it)) }.filter { it.length >= 3 }.distinct()
            var variants: List<ContentItem> = emptyList()
            for (k in keys) { index[k]?.let { variants = it }; if (variants.isNotEmpty()) break }
            if (variants.isEmpty()) for (k in keys.filter { it.length >= 6 }) {
                variants = index.entries.filter { (n, _) -> n.startsWith(k) && n.length <= k.length + 6 }.flatMap { it.value }
                if (variants.isNotEmpty()) break
            }
            if (variants.isEmpty()) return null
            val ofType = variants.filter { it.type == type }.ifEmpty { variants }
            val inLang = ofType.filter { langOf(it) == wantLang }
            return when {
                inLang.isNotEmpty() -> inLang.first()
                strictLang -> null // ausdruecklich andere Sprache gewuenscht -> nicht passend
                else -> ofType.first()
            }
        }

        val found = mutableListOf<Recommendation>()
        val missing = mutableListOf<Recommendation>()
        val used = HashSet<String>()
        for (e in recs) {
            val o = e as? JsonObject ?: continue
            val title = (o["title"] as? JsonPrimitive)?.content ?: continue
            val titleDe = (o["title_de"] as? JsonPrimitive)?.content
            val type = if ((o["type"] as? JsonPrimitive)?.content == "series") ContentType.SERIES else ContentType.MOVIE
            val reason = (o["reason"] as? JsonPrimitive)?.content.orEmpty()
            val match = find(listOfNotNull(titleDe, title), type)
            val shown = titleDe?.takeIf { it.isNotBlank() && it != title }?.let { "$it ($title)" } ?: title
            if (match != null) {
                if (used.add(match.key)) found += Recommendation(shown, match.type, reason, match)
            } else if (missing.size < 6) missing += Recommendation(shown, type, reason, null)
        }
        if (found.isEmpty() && missing.isEmpty()) throw IOException("Die KI hat keine passenden Titel genannt – bitte den Wunsch anders formulieren.")
        // Erst alles, was du schauen kannst; danach einige passende Titel, die dein Anbieter nicht hat
        found.take(MAX_RESULTS) + missing
    }

    /** Das JSON-Objekt aus der Antwort (die Abo-Modelle setzen es manchmal in ```json … ```). */
    private fun jsonPart(s: String): String {
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        return if (a >= 0 && b > a) s.substring(a, b + 1) else s
    }

    private fun chat(system: String, user: String): String {
        chatGpt?.takeIf { it.signedIn }?.let { gpt ->
            return kotlinx.coroutines.runBlocking { gpt.complete(system, user) }
        }
        val body = buildJsonObject {
            put("model", model())
            put("temperature", 0.7)
            putJsonObject("response_format") { put("type", "json_object") }
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                addJsonObject { put("role", "user"); put("content", user) }
            }
        }.toString()
        val req = Request.Builder()
            .url("${baseUrl()}/chat/completions")
            .header("Authorization", "Bearer ${apiKey()}")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        http().newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching {
                    json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                }.getOrNull()
                throw IOException(
                    when (resp.code) {
                        401 -> "API-Schluessel ungueltig"
                        429 -> "Limit erreicht oder kein Guthaben: ${msg ?: ""}"
                        else -> "KI-Anfrage fehlgeschlagen (HTTP ${resp.code}) ${msg ?: ""}"
                    }.trim()
                )
            }
            return json.parseToJsonElement(text).jsonObject["choices"]!!.jsonArray[0]
                .jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
        }
    }

    companion object {
        private const val KEY_FILE = "openai_api_key"
        private const val MAX_RESULTS = 15
        private val tagRegex = Regex("""(?i)(^\W*[a-z]{2,3}\s*[|:\-–]\s*)|(\s*[#|]\s*[a-z]{2,3}\b.*$)|(\s*[\[(](?:[a-z]{2,3}|\d{4}|4k|uhd|fhd|hd|sd|multi[- ]?sub|ov|omu)[\])])""")
        private val titleLangRegex = Regex("""(?:#|\||\[)\s*([A-Za-z]{2,3})\b|^\W*([A-Za-z]{2,3})\s*[|:\-–]""")

        /** Titel ohne Anbieter-Zusaetze: "DE | Breaking Bad (2008) # DE [4K]" -> "Breaking Bad". */
        fun cleanTitle(name: String): String {
            var t = name
            repeat(3) { t = tagRegex.replace(t, " ") }
            return t.replace(Regex("\\s+"), " ").trim()
        }

        /** Sprach-Kennung im Titel ("Breaking Bad # DE", "DE | ..."). */
        private fun titleLang(name: String): String? =
            titleLangRegex.find(name)?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).uppercase() }
                ?.takeIf { it in setOf("DE", "GER", "EN", "ENG", "TR", "FR", "IT", "ES", "PL", "NL", "AR", "RU") }
                ?.let { when (it) { "GER" -> "DE"; "ENG" -> "EN"; else -> it } }
        private fun normalize(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")
    }
}
