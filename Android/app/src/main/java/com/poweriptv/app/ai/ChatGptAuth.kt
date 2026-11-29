package com.poweriptv.app.ai

import com.poweriptv.app.data.SecretStore
import com.poweriptv.app.data.b64UrlDecode
import com.poweriptv.app.data.b64UrlEncode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.UUID

/**
 * "Mit ChatGPT anmelden" (wie in der Mathe- und Englisch-App) nach OpenAIs Ablauf fuer lokal laufende Apps:
 * OAuth 2.0 Authorization Code + PKCE, dynamische Client-Registrierung, Rueckruf ueber 127.0.0.1 auf dem Geraet.
 * Die KI laeuft dann ueber das ChatGPT-Abo (Plus/Pro) – kein API-Schluessel noetig.
 * Geteilt zwischen Android und Windows; Browser oeffnen ist Sache der Plattform.
 */
class ChatGptAuth(
    private val http: () -> OkHttpClient,
    private val store: SecretStore,
    private val json: Json,
    private val scope: CoroutineScope,
    /** Oeffnet die Anmeldeseite im Browser des Geraets. */
    private val openBrowser: (String) -> Unit,
    /** Wohin der Browser nach der Anmeldung springt (Android: zurueck in die App), null = nur Fertig-Seite. */
    private val returnUrl: String? = null,
) {
    sealed interface State {
        data object SignedOut : State
        data object InProgress : State
        data class SignedIn(val email: String) : State
        data class Error(val message: String) : State
    }

    @Serializable
    data class Credentials(
        val email: String,
        val subject: String,
        val clientId: String,
        val idToken: String,
        val accessToken: String,
        val refreshToken: String,
        val expiresAt: Long,
        val scopes: List<String>,
    )

    data class Model(val id: String, val name: String)

    private val refreshMutex = Mutex()
    private val _state = MutableStateFlow<State>(State.SignedOut)
    val state: StateFlow<State> = _state
    private var pending: Job? = null

    init {
        credentials()?.let { _state.value = State.SignedIn(it.email) }
    }

    val signedIn: Boolean get() = credentials() != null

    private fun credentials(): Credentials? =
        store.read(KEY_CREDS)?.let { runCatching { json.decodeFromString(Credentials.serializer(), it) }.getOrNull() }

    private fun save(c: Credentials) = store.write(KEY_CREDS, json.encodeToString(Credentials.serializer(), c))

    /** Stabile, nicht personenbezogene Kennung dieses Geraets (ext_agent_host_id). */
    private fun hostId(): String = store.read(KEY_HOST) ?: "urn:uuid:${UUID.randomUUID()}".also { store.write(KEY_HOST, it) }

    /** Gewaehltes Modell (Slug); leer = erstes, das das Abo anbietet. */
    var model: String?
        get() = store.read(KEY_MODEL)
        set(v) = store.write(KEY_MODEL, v)

    fun signIn() {
        pending?.cancel()
        _state.value = State.InProgress
        pending = scope.launch(Dispatchers.IO) {
            try {
                _state.value = State.SignedIn(runFlow().email)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                _state.value = State.Error(e.message?.takeIf { it.isNotBlank() } ?: "Keine Verbindung zu OpenAI. Bitte Internet prüfen.")
            } catch (e: Exception) {
                _state.value = State.Error(e.message ?: "Anmeldung fehlgeschlagen")
            }
        }
    }

    fun cancel() {
        pending?.cancel()
        _state.value = credentials()?.let { State.SignedIn(it.email) } ?: State.SignedOut
    }

    private suspend fun runFlow(): Credentials {
        val savedClient = store.read(KEY_CLIENT)
        val previous = credentials()
        val state = random(24)
        val nonce = random(24)
        val verifier = random(48)
        val challenge = b64UrlEncode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))

        openServer().use { srv ->
            val redirect = "http://127.0.0.1:${srv.localPort}/auth/callback"
            val params = linkedMapOf(
                "client_id" to (savedClient ?: "dynamic_agent_client"),
                "ext_agent_host_id" to hostId(),
                "response_type" to "code",
                "redirect_uri" to redirect,
                "scope" to SCOPES,
                "resource" to RESOURCE,
                "state" to state,
                "nonce" to nonce,
                "code_challenge_method" to "S256",
                "code_challenge" to challenge,
            )
            if (savedClient == null) params["agent_name_hint"] = APP_NAME
            previous?.let { params["id_token_hint"] = it.idToken; params["login_hint"] = it.email }
            val url = AUTHORIZE.toHttpUrl().newBuilder().apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }.build().toString()
            withContext(Dispatchers.Main) { openBrowser(url) }

            val query = awaitCallback(srv)
            if (query["state"] != state) error("Sicherheitsprüfung fehlgeschlagen (state).")
            query["error"]?.let {
                error(if (it == "access_denied") "Anmeldung abgelehnt oder ChatGPT-Abo-Nutzung nicht erlaubt." else "OpenAI meldet: $it")
            }
            val code = query["code"] ?: error("Kein Autorisierungscode erhalten.")
            val issued = query["client_id"]
            val clientId = when {
                savedClient == null -> issued ?: error("Registrierung unvollständig (keine client_id).")
                issued != null && issued != savedClient -> error("Unerwartete client_id – Anmeldung verworfen.")
                else -> savedClient
            }
            val tokens = withNetworkRetry {
                tokenRequest(
                    FormBody.Builder()
                        .add("grant_type", "authorization_code").add("client_id", clientId).add("code", code)
                        .add("code_verifier", verifier).add("redirect_uri", redirect).add("resource", RESOURCE).build()
                )
            }
            val idToken = tokens.str("id_token") ?: error("Kein ID-Token erhalten.")
            val jwks = withNetworkRetry {
                http().newCall(Request.Builder().url(JWKS).build()).execute().use { json.parseToJsonElement(it.body?.string().orEmpty()).jsonObject }
            }
            val claims = verifyIdToken(idToken, clientId, nonce, jwks)
            val scopes = tokens.str("scope")?.split(' ')?.filter { it.isNotBlank() } ?: emptyList()
            if ("chatgpt.tokens.use.direct" !in scopes) error("Die Nutzung deines ChatGPT-Abos wurde nicht freigegeben.")
            val creds = Credentials(
                email = claims.str("email") ?: "ChatGPT-Konto",
                subject = claims.str("sub") ?: error("ID-Token ohne sub"),
                clientId = clientId,
                idToken = idToken,
                accessToken = tokens.str("access_token") ?: error("Kein Access-Token"),
                refreshToken = tokens.str("refresh_token") ?: error("Kein Refresh-Token"),
                expiresAt = System.currentTimeMillis() + (tokens["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600) * 1000,
                scopes = scopes,
            )
            if (previous != null && previous.subject != creds.subject && savedClient != null) error("Anderes Konto als erwartet.")
            store.write(KEY_CLIENT, clientId)
            save(creds)
            return creds
        }
    }

    private fun openServer(): ServerSocket {
        val lo = InetAddress.getByName("127.0.0.1")
        return runCatching { ServerSocket(1455, 4, lo) }.getOrElse { ServerSocket(0, 4, lo) }.apply { soTimeout = 5 * 60 * 1000 }
    }

    /** Wartet auf den Browser-Rueckruf und zeigt eine Fertig-Seite (Android: Weiterleitung zurueck in die App). */
    private fun awaitCallback(server: ServerSocket): Map<String, String> {
        while (true) {
            val socket = try { server.accept() } catch (e: java.net.SocketTimeoutException) { error("Zeitüberschreitung bei der Anmeldung.") }
            socket.use { s ->
                val reader = s.getInputStream().bufferedReader()
                val requestLine = reader.readLine() ?: return@use
                val path = requestLine.split(' ').getOrNull(1) ?: return@use
                val out = s.getOutputStream()
                if (!path.startsWith("/auth/callback")) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    return@use
                }
                val back = returnUrl?.let { "<p><a href='$it'>Zurück zu Portiva</a></p>" } ?: "<p>Du kannst dieses Fenster schließen.</p>"
                val html = "<html><head><meta charset=utf-8><meta name=viewport content='width=device-width'></head>" +
                    "<body style='font-family:sans-serif;text-align:center;padding:40px;background:#0b1220;color:#fff'>" +
                    "<h2>Fertig!</h2><p>Portiva ist jetzt mit ChatGPT verbunden.</p>$back</body></html>"
                val body = html.toByteArray()
                val head = if (returnUrl != null) "HTTP/1.1 302 Found\r\nLocation: $returnUrl\r\n" else "HTTP/1.1 200 OK\r\n"
                out.write((head + "Content-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray())
                out.write(body)
                out.flush()
                val q = path.substringAfter('?', "")
                return q.split('&').filter { '=' in it }.associate {
                    URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
                }
            }
        }
    }

    /** Liefert ein gueltiges Access-Token und erneuert es bei Bedarf. */
    suspend fun accessToken(): String = refreshMutex.withLock {
        val c = credentials() ?: throw IOException("Bitte zuerst mit ChatGPT anmelden.")
        if (c.expiresAt - 60_000 > System.currentTimeMillis()) return c.accessToken
        val tokens = withContext(Dispatchers.IO) {
            runCatching {
                tokenRequest(
                    FormBody.Builder().add("grant_type", "refresh_token").add("client_id", c.clientId)
                        .add("refresh_token", c.refreshToken).add("resource", RESOURCE).build()
                )
            }.getOrElse {
                _state.value = State.Error("Sitzung abgelaufen – bitte erneut anmelden.")
                throw IOException("Sitzung abgelaufen – bitte erneut mit ChatGPT anmelden.")
            }
        }
        val updated = c.copy(
            accessToken = tokens.str("access_token") ?: c.accessToken,
            refreshToken = tokens.str("refresh_token") ?: c.refreshToken,
            expiresAt = System.currentTimeMillis() + (tokens["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600) * 1000,
            scopes = tokens.str("scope")?.split(' ') ?: c.scopes,
        )
        save(updated)
        updated.accessToken
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        credentials()?.let { c ->
            runCatching {
                http().newCall(
                    Request.Builder().url(REVOKE).post(
                        FormBody.Builder().add("token", c.refreshToken).add("token_type_hint", "refresh_token").add("client_id", c.clientId).build()
                    ).build()
                ).execute().close()
            }
        }
        // Client-Registrierung und Geraete-Kennung bleiben fuer eine spaetere Anmeldung erhalten.
        store.write(KEY_CREDS, null)
        _state.value = State.SignedOut
    }

    /** Modelle, die das ChatGPT-Abo anbietet. */
    suspend fun models(): List<Model> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$RESOURCE/models").header("Authorization", "Bearer ${accessToken()}").build()
        http().newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("Modelle konnten nicht geladen werden (HTTP ${r.code}).")
            val o = json.parseToJsonElement(text).jsonObject
            (o["models"] ?: o["data"])!!.jsonArray.map { it.jsonObject }
                .filter { it.str("visibility") == null || it.str("visibility") == "list" }
                .mapNotNull { m -> (m.str("slug") ?: m.str("id"))?.let { Model(it, m.str("display_name") ?: it) } }
        }
    }

    /** Eine Anfrage ueber das ChatGPT-Abo (Responses API, Pflicht: store=false, stream=true). Liefert den Antworttext. */
    suspend fun complete(instructions: String, user: String): String = withContext(Dispatchers.IO) {
        val token = accessToken()
        val slug = model?.takeIf { it.isNotBlank() } ?: models().firstOrNull()?.id?.also { model = it }
            ?: throw IOException("Dein ChatGPT-Abo bietet gerade kein Modell an.")
        val body = buildJsonObject {
            put("model", slug)
            put("instructions", instructions)
            put("input", buildJsonArray { add(buildJsonObject { put("role", "user"); put("content", user) }) })
            put("store", false)
            put("stream", true)
        }
        val req = Request.Builder().url("$RESOURCE/responses")
            .header("Authorization", "Bearer $token").header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        http().newCall(req).execute().use { r ->
            if (!r.isSuccessful) {
                throw IOException(
                    when (r.code) {
                        401 -> "ChatGPT-Anmeldung abgelaufen – bitte neu anmelden."
                        404 -> "Modell nicht verfügbar – bitte in den Einstellungen ein anderes wählen."
                        429 -> "Dein ChatGPT-Nutzungslimit ist erreicht. Bitte später erneut versuchen."
                        else -> "KI-Anfrage fehlgeschlagen (HTTP ${r.code})."
                    }
                )
            }
            val out = StringBuilder()
            var completed = false
            val source = r.body?.source() ?: throw IOException("Leere Antwort")
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                val ev = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: continue
                when (ev.str("type")) {
                    "response.output_text.delta" -> ev.str("delta")?.let { out.append(it) }
                    "response.completed", "response.incomplete" -> completed = true
                    "response.failed", "error" -> {
                        val code = ev["response"]?.jsonObject?.get("error")?.jsonObject?.str("code") ?: ev.str("code") ?: "unbekannt"
                        throw IOException(
                            when (code) {
                                "subscription_sharing_usage_limit_exceeded" -> "Dein ChatGPT-Nutzungslimit ist erreicht. Bitte später erneut versuchen."
                                "subscription_sharing_usage_unavailable" -> "Die Abo-Nutzung ist für dein Konto gerade nicht verfügbar."
                                else -> "Die KI konnte nicht antworten ($code)."
                            }
                        )
                    }
                }
            }
            if (!completed && out.isEmpty()) throw IOException("Die Verbindung wurde unterbrochen.")
            out.toString()
        }
    }

    /**
     * Waehrend der Browser im Vordergrund ist, sperren manche Handys das Internet fuer Apps im Hintergrund.
     * Deshalb Netzwerkfehler bis zu 2 Minuten wiederholen – sobald man zur App zurueckkehrt, klappt es.
     */
    private suspend fun <T> withNetworkRetry(block: () -> T): T {
        val deadline = System.currentTimeMillis() + 120_000
        while (true) {
            try {
                return block()
            } catch (e: IOException) {
                if (System.currentTimeMillis() > deadline) throw IOException("Keine Verbindung zu OpenAI. Bitte Internet prüfen und erneut anmelden.")
                delay(2_000)
            }
        }
    }

    private fun tokenRequest(body: FormBody): JsonObject =
        http().newCall(Request.Builder().url(TOKEN).post(body).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IllegalStateException("Token-Anfrage fehlgeschlagen (${r.code}).")
            json.parseToJsonElement(text).jsonObject
        }

    /** Prueft Signatur (RS256 gegen OpenAIs JWKS), Aussteller, Empfaenger, Ablauf und nonce. */
    private fun verifyIdToken(token: String, clientId: String, nonce: String, jwks: JsonObject): JsonObject {
        val parts = token.split('.')
        require(parts.size == 3) { "Ungültiges ID-Token" }
        val header = json.parseToJsonElement(String(b64UrlDecode(parts[0]))).jsonObject
        val claims = json.parseToJsonElement(String(b64UrlDecode(parts[1]))).jsonObject
        if (header.str("alg") != "RS256") error("Nicht unterstützter Token-Algorithmus")
        val kid = header.str("kid")
        val jwk = jwks["keys"]!!.jsonArray.map { it.jsonObject }.firstOrNull { it.str("kid") == kid } ?: error("Signaturschlüssel nicht gefunden")
        val pub = KeyFactory.getInstance("RSA").generatePublic(
            RSAPublicKeySpec(BigInteger(1, b64UrlDecode(jwk.str("n")!!)), BigInteger(1, b64UrlDecode(jwk.str("e")!!)))
        )
        val ok = Signature.getInstance("SHA256withRSA").run {
            initVerify(pub); update("${parts[0]}.${parts[1]}".toByteArray()); verify(b64UrlDecode(parts[2]))
        }
        if (!ok) error("ID-Token-Signatur ungültig")
        if (claims.str("iss") != ISSUER) error("Falscher Aussteller")
        val aud = claims["aud"]
        val audOk = aud?.let { a -> runCatching { a.jsonArray.any { it.jsonPrimitive.content == clientId } }.getOrElse { a.jsonPrimitive.content == clientId } } ?: false
        if (!audOk) error("ID-Token für falschen Empfänger")
        val exp = claims["exp"]?.jsonPrimitive?.longOrNull ?: 0
        if (exp * 1000 < System.currentTimeMillis() - 60_000) error("ID-Token abgelaufen")
        if (claims.str("nonce") != nonce) error("Sicherheitsprüfung fehlgeschlagen (nonce).")
        return claims
    }

    private fun JsonObject.str(k: String) = this[k]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
    private fun random(bytes: Int) = b64UrlEncode(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

    companion object {
        const val APP_NAME = "Portiva – PowerIPTV"
        const val ISSUER = "https://auth.openai.com"
        const val AUTHORIZE = "https://auth.openai.com/api/accounts/authorize"
        const val TOKEN = "https://auth.openai.com/api/accounts/oauth/token"
        const val REVOKE = "https://auth.openai.com/api/accounts/oauth/revoke"
        const val JWKS = "https://auth.openai.com/.well-known/jwks.json"
        const val RESOURCE = "https://api.openai.com/v1"
        const val SCOPES = "openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"
        private const val KEY_CREDS = "chatgpt_credentials"
        private const val KEY_CLIENT = "chatgpt_client_id"
        private const val KEY_HOST = "chatgpt_host_id"
        private const val KEY_MODEL = "chatgpt_model"
    }
}
