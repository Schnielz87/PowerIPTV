package com.poweriptv.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.poweriptv.app.data.Category
import com.poweriptv.app.ui.theme.BrandCyan

/** Linke Kategorie-Spalte: kompakte Kopfzeile (Zurueck, Titel, Sprache, Suche) + Liste. */
@Composable
fun CategorySidebar(
    categories: List<Category>,
    selected: String?,
    lockedIds: Set<String>,
    language: String,
    onLanguage: (String) -> Unit,
    onSelect: (Category) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    /** Ausblenden/Anheften (null = nicht verfuegbar). */
    prefs: com.poweriptv.app.data.CategoryPrefs? = null,
    prefsScope: String = "",
    /** Anzahl der Titel je Kategorie-ID (inkl. CAT_ALL/CAT_FAV/CAT_RECENT); fehlt eine, steht keine Zahl. */
    counts: Map<String, Int> = emptyMap(),
) {
    val prefsVersion by (prefs?.version ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    var showHidden by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val hiddenIds = remember(prefsVersion, prefsScope) { prefs?.hidden(prefsScope).orEmpty() }
    val pinnedIds = remember(prefsVersion, prefsScope) { prefs?.pinned(prefsScope).orEmpty() }
    var catQuery by remember { mutableStateOf("") }
    var showCatSearch by remember { mutableStateOf(false) }
    var langMenu by remember { mutableStateOf(false) }
    val languages = remember(categories) { detectLanguages(categories) }
    val activeLang = language.takeIf { it in languages } ?: ""
    val visible = remember(categories, activeLang, catQuery, prefsVersion, showHidden) {
        val filtered = categories.filter { c ->
            (activeLang.isEmpty() || categoryLanguage(c.name) == activeLang) &&
                (catQuery.isBlank() || c.name.contains(catQuery.trim(), ignoreCase = true)) &&
                (showHidden || c.id !in hiddenIds)
        }
        prefs?.arrange(prefsScope, filtered) { it.id } ?: filtered
    }

    Column(modifier.background(MaterialTheme.colorScheme.surface)) {
        // Kopfzeile
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp).tvFocus(RoundedCornerShape(20.dp), 1f)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurueck")
                }
            }
            // Portiva-"P": direkt zur Startseite
            HomeLogoButton(28.dp)
            Text(
                title ?: "Kategorien",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (languages.size >= 2) {
                Box {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .tvFocus(RoundedCornerShape(8.dp), 1f)
                            .clickable { langMenu = true }
                            .background(if (activeLang.isNotEmpty()) BrandCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Language, null, Modifier.size(16.dp), tint = if (activeLang.isNotEmpty()) BrandCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text(activeLang.ifEmpty { "Alle" }, style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                        DropdownMenuItem(text = { Text("Alle Sprachen") }, onClick = { onLanguage(""); langMenu = false })
                        languages.forEach { l ->
                            DropdownMenuItem(
                                text = { Text(l, fontWeight = if (l == activeLang) FontWeight.Bold else FontWeight.Normal) },
                                onClick = { onLanguage(l); langMenu = false },
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = { showCatSearch = !showCatSearch; if (!showCatSearch) catQuery = "" },
                modifier = Modifier.size(40.dp).tvFocus(RoundedCornerShape(20.dp), 1f),
            ) {
                Icon(Icons.Filled.FilterAlt, "Kategorien filtern", tint = if (showCatSearch) BrandCyan else MaterialTheme.colorScheme.onSurface)
            }
        }
        if (showCatSearch) {
            CompactSearchField(
                value = catQuery,
                onValueChange = { catQuery = it },
                placeholder = "Kategorie-Namen filtern",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                height = 36.dp,
            )
        }
        // Fernbedienung: beim Oeffnen gleich die gewaehlte (sonst erste) Kategorie anwaehlen – nicht den Zurueck-Pfeil.
        // Kommt man von einer Unterseite zurueck, stellt die Fokus-Erinnerung die letzte Auswahl wieder her.
        val firstCat = remember { androidx.compose.ui.focus.FocusRequester() }
        val focusTargetId = (selected?.takeIf { sel -> visible.any { it.id == sel } }) ?: visible.firstOrNull()?.id
        val memory = LocalFocusMemory.current
        var initialFocusDone by remember { mutableStateOf(false) }
        LaunchedEffect(focusTargetId) {
            if (initialFocusDone || focusTargetId == null || memory?.pending != null) return@LaunchedEffect
            initialFocusDone = true
            kotlinx.coroutines.delay(150)
            runCatching { firstCat.requestFocus() }
        }
        LazyColumn(Modifier.fillMaxHeight(), contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp)) {
            item { SidebarRow(Icons.Filled.Star, "Favoriten", selected == CAT_FAV, false, count = counts[CAT_FAV]) { onSelect(Category(CAT_FAV, "Favoriten")) } }
            item { SidebarRow(Icons.Filled.History, "Zuletzt gesehen", selected == CAT_RECENT, false, count = counts[CAT_RECENT]) { onSelect(Category(CAT_RECENT, "Zuletzt gesehen")) } }
            item { SidebarRow(Icons.Filled.Apps, "Alle", selected == CAT_ALL, false, count = counts[CAT_ALL]) { onSelect(Category(CAT_ALL, "Alle")) } }
            item {
                Text(
                    "Kategorien (${visible.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp),
                )
            }
            items(visible, key = { it.id }) { c ->
                val label = if (activeLang.isNotEmpty()) stripLanguage(c.name) else c.name
                val pinned = c.id in pinnedIds
                val hidden = c.id in hiddenIds
                Box(if (c.id == focusTargetId) Modifier.focusRequester(firstCat) else Modifier) {
                    SidebarRow(
                        if (pinned) Icons.Filled.PushPin else if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Folder,
                        label, selected == c.id, c.id in lockedIds,
                        dimmed = hidden,
                        onLongClick = if (prefs != null) ({ menuFor = c.id }) else null,
                        count = counts[c.id],
                    ) { onSelect(c) }
                    // Lange druecken / Menue-Taste: anheften oder ausblenden
                    DropdownMenu(expanded = menuFor == c.id, onDismissRequest = { menuFor = null }) {
                        DropdownMenuItem(
                            text = { Text(if (pinned) "Nicht mehr oben anheften" else "📌 Oben anheften") },
                            onClick = { prefs?.setPinned(prefsScope, c.id, !pinned); menuFor = null },
                        )
                        DropdownMenuItem(
                            text = { Text(if (hidden) "Wieder einblenden" else "Ausblenden") },
                            onClick = { prefs?.setHidden(prefsScope, c.id, !hidden); menuFor = null },
                        )
                    }
                }
            }
            if (prefs != null && hiddenIds.isNotEmpty()) item {
                SidebarRow(
                    if (showHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    if (showHidden) "Ausgeblendete verbergen" else "Ausgeblendete anzeigen (${hiddenIds.size})",
                    false, false, dimmed = true,
                ) { showHidden = !showHidden }
            }
            if (prefs != null) item {
                Text(
                    "Tipp: Kategorie lange druecken (TV: OK halten oder Menue-Taste) zum Anheften oder Ausblenden.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SidebarRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    locked: Boolean,
    dimmed: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    count: Int? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .focusMemory("cat_$label")
            .tvFocus(RoundedCornerShape(8.dp), 1f)
            .then(
                if (onLongClick != null) Modifier.onPreviewKeyEvent { e ->
                    // Menue-Taste der Fernbedienung oeffnet das Kontextmenue
                    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Menu) { onLongClick(); true } else false
                } else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .alpha(if (dimmed) 0.55f else 1f)
            .background(if (selected) BrandCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(18.dp).background(if (selected) BrandCyan else MaterialTheme.colorScheme.surface))
        Spacer(Modifier.width(8.dp))
        Icon(
            if (locked) Icons.Filled.Lock else icon, null,
            tint = if (selected) BrandCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) BrandCyan else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        // Anzahl der Titel rechts (wie bei IPTV Smarters)
        if (count != null) Text(
            "%,d".format(java.util.Locale.GERMANY, count),
            maxLines = 1,
            color = if (selected) BrandCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 6.dp, end = 4.dp),
        )
    }
}
