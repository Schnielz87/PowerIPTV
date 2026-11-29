package com.poweriptv.app.data

import android.util.Base64

// Plattform-Helfer: Die Windows-App (Ordner Windows/) bringt eine eigene Variante mit, damit XtreamSource geteilt werden kann.
internal fun decodeBase64Text(s: String): String = String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8)

/** Base64url ohne Auffuellzeichen (OAuth/PKCE, JWT). */
internal fun b64UrlEncode(b: ByteArray): String = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
internal fun b64UrlDecode(s: String): ByteArray = Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
