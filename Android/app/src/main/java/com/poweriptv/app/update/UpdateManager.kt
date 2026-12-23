package com.poweriptv.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File

/**
 * Updates direkt von GitHub (ohne Play Store): alle 24 h pruefen, APK laden, Android-Installer oeffnen.
 * Die neue APK ist mit demselben Schluessel signiert – Zugaenge und Einstellungen bleiben erhalten.
 */
class UpdateManager(private val context: Context, http: () -> OkHttpClient, json: Json, private val scope: CoroutineScope) {
    private val checker = UpdateChecker(http, json)
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)

    val currentVersion: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"
    val currentBuild: Int = UpdateChecker.buildOf(currentVersion) ?: 0

    private val _available = MutableStateFlow<ReleaseInfo?>(null)
    /** Neuere Version als die installierte (null = aktuell). */
    val available: StateFlow<ReleaseInfo?> = _available
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking
    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status
    private val _progress = MutableStateFlow<Float?>(null)
    /** Download-Fortschritt 0..1 (null = kein Download). */
    val progress: StateFlow<Float?> = _progress
    private val _autoCheck = MutableStateFlow(prefs.getBoolean("auto", true))
    val autoCheck: StateFlow<Boolean> = _autoCheck

    val lastCheck: Long get() = prefs.getLong("last", 0L)
    /** Hinweis fuer diese Version schon weggeklickt? */
    fun dismissed(build: Int) = prefs.getInt("dismissed", 0) >= build
    fun dismiss(build: Int) = prefs.edit().putInt("dismissed", build).apply()

    fun setAutoCheck(v: Boolean) { prefs.edit().putBoolean("auto", v).apply(); _autoCheck.value = v }

    private var loop: Job? = null

    /** Beim Start und danach stuendlich nachsehen, ob die 24 h um sind. */
    private fun updateDir() = File(context.getExternalFilesDir(null) ?: context.cacheDir, "update")

    /** Alte heruntergeladene Update-Dateien loeschen (je ca. 70 MB – fuellten auf TV-Sticks den Speicher). */
    private fun cleanupDownloads(keep: String? = null) {
        runCatching { updateDir().listFiles()?.filter { it.name != keep }?.forEach { it.delete() } }
    }

    fun startAutoCheck() {
        cleanupDownloads()
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (true) {
                if (_autoCheck.value && System.currentTimeMillis() - lastCheck > UpdateChecker.INTERVAL) check(silent = true)
                delay(3600_000L)
            }
        }
    }

    /** Ein Klick: pruefen und – falls neuer – sofort laden und installieren. */
    fun updateNow() {
        if (_available.value != null) { downloadAndInstall(); return }
        check(silent = false, installIfNew = true)
    }

    fun check(silent: Boolean = false, installIfNew: Boolean = false) {
        if (_checking.value) return
        _checking.value = true
        if (!silent) _status.value = "Suche nach Updates …"
        scope.launch {
            runCatching { checker.latest() }
                .onSuccess { r ->
                    prefs.edit().putLong("last", System.currentTimeMillis()).apply()
                    _available.value = r.takeIf { it.build > currentBuild && apkUrl(it) != null }
                    _status.value = if (_available.value != null) "Neue Version ${r.tag} verfügbar" else "Du hast die neueste Version ($currentVersion)"
                    if (installIfNew && _available.value != null) { _checking.value = false; downloadAndInstall() }
                }
                .onFailure { if (!silent) _status.value = it.message ?: "Update-Prüfung fehlgeschlagen" }
            _checking.value = false
        }
    }

    private fun apkUrl(r: ReleaseInfo) = r.assets["PowerIPTV.apk"] ?: r.assets.entries.firstOrNull { it.key.endsWith(".apk") }?.value

    /** Darf die App Updates installieren? (Android 8+: „Unbekannte Apps installieren“ fuer Portiva) */
    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission() {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** APK von GitHub laden und den Installer oeffnen. */
    fun downloadAndInstall() {
        val r = _available.value ?: return
        val url = apkUrl(r) ?: return
        if (_progress.value != null) return
        if (!canInstall()) { openInstallPermission(); _status.value = "Bitte „Unbekannte Apps installieren“ für PowerIPTV erlauben und erneut tippen"; return }
        _progress.value = 0f
        _status.value = "Lade ${r.tag} …"
        scope.launch {
            val file = File(updateDir(), "PowerIPTV-${r.tag}.apk")
            cleanupDownloads()
            // Android braucht beim Installieren etwa das Dreifache der APK-Groesse an freiem Speicher
            val free = runCatching { updateDir().apply { mkdirs() }.usableSpace }.getOrDefault(Long.MAX_VALUE)
            if (free < 200L * 1024 * 1024) {
                _progress.value = null
                _status.value = "Zu wenig Speicher frei (${free / (1024 * 1024)} MB) – bitte am Gerät Apps oder Downloads löschen (mind. 200 MB frei)"
                return@launch
            }
            val started = System.currentTimeMillis()
            com.poweriptv.app.util.DiagLog.log("Update", "Lade ${r.tag} (frei: ${free / (1024 * 1024)} MB)")
            runCatching {
                checker.download(url, file) { done, total ->
                    if (total > 0) _progress.value = done.toFloat() / total
                    // Fortschritt mit Geschwindigkeit, damit man sieht, ob das Netz bremst
                    val secs = (System.currentTimeMillis() - started) / 1000.0
                    if (secs > 1 && total > 0) {
                        val mbps = done / 1048576.0 / secs
                        _status.value = "Lade ${r.tag} … %d / %d MB · %.1f MB/s".format(java.util.Locale.GERMANY, done / 1048576, total / 1048576, mbps)
                    }
                }
            }.onSuccess {
                _progress.value = null
                _status.value = "Installation wird geöffnet …"
                val secs = ((System.currentTimeMillis() - started) / 1000.0).coerceAtLeast(0.1)
                com.poweriptv.app.util.DiagLog.log("Update", "${r.tag} geladen: ${file.length() / 1048576} MB in %.0f s (%.1f MB/s), Installation geöffnet".format(java.util.Locale.GERMANY, secs, file.length() / 1048576.0 / secs))
                install(file)
            }.onFailure {
                com.poweriptv.app.util.DiagLog.log("Update", "Download fehlgeschlagen: ${it.javaClass.simpleName}: ${it.message}")
                _progress.value = null
                _status.value = it.message ?: "Download fehlgeschlagen"
            }
        }
    }

    private fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
