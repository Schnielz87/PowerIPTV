package com.poweriptv.app.ui.components

import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.poweriptv.app.AppContainer
import com.poweriptv.app.diag.Stoerungen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Einstellungen → Störungen: Fehlerzusammenfassung (woran lagen die Haenger?) und ausfuehrlicher Bericht als Text –
 * teilen, als TXT-Datei speichern (Download-Ordner) oder per QR-Code aufs Handy (Fernseher). Fuer den Anbieter gedacht.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.StoerungenSection(container: AppContainer) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val list = remember(version) { Stoerungen.list(context) }
    var showSummary by remember { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    val btn = Modifier.tvFocus(RoundedCornerShape(50), 1.06f)
    val report = { Stoerungen.report(context, container.updates.currentVersion) }

    Text(
        "Hängt oder bricht Live-TV (oder ein Film) ab, prüft PowerIPTV sofort selbst, woran es liegt: Internet bei dir, WLAN, " +
            "der Server deines Anbieters, ein belegter Zugang oder die App. Den ausführlichen Bericht kannst du deinem Anbieter " +
            "schicken. Zugangsdaten stehen nicht darin. Für den Internet-Test fragt die App nur neutrale Adressen ab " +
            "(Google-Verbindungstest, Cloudflare-Geschwindigkeitstest).",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        if (list.isEmpty()) "Noch keine Störungen erkannt." else "${list.size} Störung(en) erkannt – zuletzt am " +
            SimpleDateFormat("dd.MM. 'um' HH:mm", Locale.GERMANY).format(Date(list.last().at)) + ": ${list.last().cause}",
        style = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(modifier = btn, onClick = { version++; showSummary = true }) { Text("Fehlerzusammenfassung") }
        OutlinedButton(modifier = btn, onClick = { version++; showReport = true }) { Text("Ausführlicher Bericht (TXT)") }
        TextButton(modifier = btn, onClick = { Stoerungen.clear(context); version++; info = "Störungen gelöscht" }) { Text("Löschen") }
    }
    info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }

    if (showSummary) AlertDialog(
        onDismissRequest = { showSummary = false },
        title = { Text("Fehlerzusammenfassung") },
        text = {
            val recent = list.takeLast(8).asReversed().joinToString("\n") { s ->
                SimpleDateFormat("dd.MM. HH:mm", Locale.GERMANY).format(Date(s.at)) + "  " + s.title.take(28) + " → " + s.cause
            }
            Text(
                Stoerungen.summary(list) + if (recent.isNotEmpty()) "\n\nLetzte Störungen:\n$recent" else "",
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(modifier = btn, onClick = { showSummary = false; showReport = true }) { Text("Ausführlicher Bericht") }
                TextButton(modifier = btn, onClick = { showSummary = false }) { Text("Schließen") }
            }
        },
    )

    if (showReport) {
        val text = remember { report() }
        val canShare = remember {
            Intent(Intent.ACTION_SEND).setType("text/plain").resolveActivity(context.packageManager) != null && !container.isTvDevice
        }
        AlertDialog(
            onDismissRequest = { showReport = false },
            title = { Text("Ausführlicher Störungsbericht") },
            text = {
                Text(
                    text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp,
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (canShare) TextButton(modifier = btn, onClick = {
                        runCatching {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, "Störungsbericht PowerIPTV")
                                .putExtra(Intent.EXTRA_TEXT, text), "Bericht senden"))
                        }
                    }) { Text("Teilen / Kopieren") }
                    if (Build.VERSION.SDK_INT >= 29) TextButton(modifier = btn, onClick = {
                        info = saveTxt(context, text)
                        showReport = false
                    }) { Text("Als TXT speichern") }
                    TextButton(modifier = btn, onClick = { showReport = false; qr = true }) { Text("Als QR-Code") }
                    TextButton(modifier = btn, onClick = { showReport = false }) { Text("Schließen") }
                }
            },
        )
    }

    if (qr) {
        val pages = remember { qrPages(report()) }
        var page by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { qr = false },
            title = { Text("Störungsbericht · Seite ${page + 1}/${pages.size}") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QrImage(pages[page], Modifier.widthIn(max = 380.dp).fillMaxWidth())
                    Text(
                        "Mit der Handy-Kamera scannen, den Text kopieren und an den Anbieter schicken." +
                            if (pages.size > 1) " Alle Seiten nacheinander scannen." else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                FlowRow {
                    if (page > 0) TextButton(modifier = btn, onClick = { page-- }) { Text("◀ Zurück") }
                    if (page < pages.size - 1) TextButton(modifier = btn, onClick = { page++ }) { Text("Weiter ▶") }
                    TextButton(modifier = btn, onClick = { qr = false }) { Text("Schließen") }
                }
            },
        )
    }
}

/** Bericht in QR-Seiten (je ca. 1400 Zeichen, nur Zeichen, die QR-Codes sicher koennen). */
private fun qrPages(text: String): List<String> {
    val plain = text.replace('„', '"').replace('“', '"').replace('–', '-').replace("…", "...").replace('→', '>').replace('·', '-').replace('•', '-')
    val pages = mutableListOf<String>()
    val cur = StringBuilder()
    for (line in plain.lines()) {
        if (cur.length + line.length + 1 > 1400 && cur.isNotEmpty()) { pages += cur.toString(); cur.clear() }
        cur.append(line.take(1400)).append('\n')
    }
    if (cur.isNotBlank()) pages += cur.toString()
    val n = pages.size.coerceAtMost(12)
    return pages.take(n).mapIndexed { i, p -> "Störungsbericht Seite ${i + 1}/$n\n$p".take(1600) }
}

/** Speichert den Bericht als TXT im Download-Ordner (Android 10+). */
@androidx.annotation.RequiresApi(29)
private fun saveTxt(context: android.content.Context, text: String): String = runCatching {
    val name = "PowerIPTV-Stoerungsbericht-" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.GERMANY).format(Date()) + ".txt"
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
    }
    val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("kein Speicherort")
    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("nicht beschreibbar")
    "Gespeichert im Download-Ordner: $name"
}.getOrElse { "Speichern nicht möglich (${it.message})" }
