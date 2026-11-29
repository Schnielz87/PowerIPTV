package com.poweriptv.app.data

import java.util.Base64

// Gegenstueck zu app/.../PlatformBase64.kt (Android) fuer die Windows-App.
internal fun decodeBase64Text(s: String): String = String(Base64.getMimeDecoder().decode(s), Charsets.UTF_8)

/** Base64url ohne Auffuellzeichen (OAuth/PKCE, JWT). */
internal fun b64UrlEncode(b: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
internal fun b64UrlDecode(s: String): ByteArray = Base64.getUrlDecoder().decode(s.trimEnd('='))
