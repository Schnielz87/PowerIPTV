package com.poweriptv.app.ui.screens

import com.poweriptv.app.ui.components.focusMemory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.poweriptv.app.AppContainer
import com.poweriptv.app.PlayEntry
import com.poweriptv.app.data.Category
import com.poweriptv.app.data.ContentItem
import com.poweriptv.app.data.ContentType
import com.poweriptv.app.parental.PinDialog
import com.poweriptv.app.ui.components.CAT_ALL
import com.poweriptv.app.ui.components.CAT_FAV
import com.poweriptv.app.ui.components.CAT_RECENT
import com.poweriptv.app.ui.components.CategorySidebar
import com.poweriptv.app.ui.components.categoryLanguage
import com.poweriptv.app.ui.components.detectLanguages
import com.poweriptv.app.ui.components.CompactSearchField
import com.poweriptv.app.ui.components.ContentFilter
import com.poweriptv.app.ui.components.ErrorBox
import com.poweriptv.app.ui.components.FilterDialog
import com.poweriptv.app.ui.components.LoadingBox
import com.poweriptv.app.ui.components.PosterCard
import com.poweriptv.app.ui.components.PowerTopBar
import com.poweriptv.app.ui.components.startPlayback
import com.poweriptv.app.ui.components.stripLanguage
import com.poweriptv.app.ui.components.tvFocus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.focus.focusRequester

/** Einfache Volltextsuche: alle Woerter muessen im Titel vorkommen. */
fun matchesQuery(name: String, query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val n = name.lowercase()
    return words.all { it in n }
}

@Composable
fun BrowseScreen(
    container: AppContainer,
    type: ContentType,
    onBack: () -> Unit,
    onOpenDetail: (ContentItem) -> Unit,
) {
    val source = container.source ?: run { ErrorBox("Kein Zugang ausgewaehlt"); return }
    val context = LocalContext.current
    val favorites by container.favorites.favorites.collectAsState()
    // Herz auf Postern: in den Favoriten ODER einer eigenen Liste (z.B. "Bud Spencer & Terence Hill")
    val allLists by container.favorites.lists.collectAsState()
    val listedKeys = androidx.compose.runtime.remember(allLists) { allLists.flatMap { l -> l.items.map { it.key } }.toSet() }
    // Langes Druecken: Menue (Favorit, Teilen)
    var actionsFor by remember { mutableStateOf<ContentItem?>(null) }
    actionsFor?.let { com.poweriptv.app.ui.components.ItemActionsDialog(container, it, onDismiss = { actionsFor = null }) }
    val history by container.history.items.collectAsState()
    val language by container.settings.categoryLanguage.collectAsState()
    val parentalOn by container.parental.enabled.collectAsState()
    val parentalUnlocked by container.parental.sessionUnlocked.collectAsState()

    var categories by remember { mutableStateOf<List<Category>?>(null) }
    var selected by rememberSaveable(type) { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<ContentItem>?>(null) }
    var allItems by remember { mutableStateOf<List<ContentItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var appliedQuery by remember { mutableStateOf("") }
    // Filter bleiben beim Kategoriewechsel erhalten (und beim Zurueckkehren in den Bereich)
    var filter by remember { mutableStateOf(container.browseFilters[type] ?: ContentFilter()) }
    LaunchedEffect(filter) { container.browseFilters[type] = filter }
    var showFilter by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var pinFor by remember { mutableStateOf<Category?>(null) }
    var wantAll by remember { mutableStateOf(false) }
    /** false = nur in der gewaehlten Kategorie suchen (Standard), true = in allen Kategorien. */
    var searchEverywhere by rememberSaveable { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    // Live-Vorschau (nur TV, Querformat): angewaehlter Sender laeuft klein neben der Liste
    val preview = remember { com.poweriptv.app.ui.components.LivePreviewHandle() }
    var previewItem by remember(type) { mutableStateOf<ContentItem?>(null) }
    val scope = rememberCoroutineScope()

    val lockedIds = remember(categories, parentalOn, parentalUnlocked) {
        container.parental.lockedIds(source.profile.id, type, categories.orEmpty())
    }

    fun selectCategory(c: Category) {
        showCategoryPicker = false
        // Suche und Filter bleiben bestehen -> gelten dann fuer die neue Kategorie
        if (c.id !in listOf(CAT_ALL, CAT_FAV, CAT_RECENT) && container.parental.requiresPin(source.profile.id, type, c)) pinFor = c
        else selected = c.id
    }

    // Kategorien laden; Startkategorie = erste freigegebene in der bevorzugten Sprache
    LaunchedEffect(reload) {
        error = null
        runCatching { source.categories(type) }
            .onSuccess { cats ->
                categories = cats
                if (selected == null) {
                    val allowed = cats.filterNot { container.parental.requiresPin(source.profile.id, type, it) }
                    selected = (allowed.firstOrNull { language.isNotEmpty() && com.poweriptv.app.ui.components.categoryLanguage(it.name) == language }
                        ?: allowed.firstOrNull())?.id ?: CAT_ALL
                }
            }
            .onFailure { error = it.message ?: "Fehler beim Laden" }
    }
    // Inhalte der gewaehlten Kategorie
    LaunchedEffect(selected, reload, if (selected == CAT_FAV) favorites else Unit, if (selected == CAT_RECENT) history else Unit) {
        val cat = selected ?: return@LaunchedEffect
        when (cat) {
            CAT_FAV -> { items = container.parental.visible(source.profile.id, favorites.filter { it.type == type }); return@LaunchedEffect }
            CAT_RECENT -> { items = container.parental.visible(source.profile.id, history.filter { it.type == type }); return@LaunchedEffect }
        }
        items = null
        error = null
        runCatching { source.items(type, if (cat == CAT_ALL) null else cat) }
            .onSuccess { items = it }
            .onFailure { error = it.message ?: "Fehler beim Laden" }
    }
    // Suche: kurz warten (Tippen), dann in ALLEN Kategorien suchen
    LaunchedEffect(query) {
        delay(300)
        appliedQuery = query.trim()
    }
    // Anzahl der Titel je Kategorie (wie bei IPTV Smarters) – einmal im Hintergrund aus der Gesamtliste zaehlen
    var catCounts by remember(type) { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(type, reload) {
        // Sparsam: Anbieter-Liste als Datenstrom zaehlen und klein speichern (beim naechsten Oeffnen sofort da)
        val counts = runCatching { source.categoryCounts(type) }.getOrNull() ?: return@LaunchedEffect
        catCounts = counts + (CAT_ALL to counts.values.sum())
    }
    val sidebarCounts = catCounts +
        (CAT_FAV to favorites.count { it.type == type }) + (CAT_RECENT to history.count { it.type == type })
    // Alle Titel EINMAL laden – unabhaengig vom Tippen, damit der Ladevorgang nicht abbricht
    LaunchedEffect(wantAll, reload) {
        if (!wantAll || allItems != null) return@LaunchedEffect
        searchError = null
        try {
            allItems = source.items(type, null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            searchError = "Suche nicht moeglich: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    val searching = appliedQuery.isNotEmpty()
    // Gewaehlte Kategorie -> nur darin suchen. "Alle" oder Umschalter "Ueberall" -> alle Kategorien.
    val scoped = !searchEverywhere && selected != CAT_ALL
    val searchAll = searching && !scoped
    LaunchedEffect(searchAll) { if (searchAll) wantAll = true }
    // Aktiver Sprachfilter (z.B. DE) gilt auch fuer "Alle" und die Suche ueber alle Kategorien
    val langCategoryIds = remember(categories, language) {
        val cats = categories.orEmpty()
        if (language.isEmpty() || language !in detectLanguages(cats)) null
        else cats.filter { categoryLanguage(it.name) == language }.map { it.id }.toSet()
    }
    val baseList = when {
        searchAll -> allItems?.let { list -> langCategoryIds?.let { ids -> list.filter { it.categoryId in ids } } ?: list }
        selected == CAT_ALL -> items?.let { list -> langCategoryIds?.let { ids -> list.filter { it.categoryId in ids } } ?: list }
        else -> items
    }
    val shown = remember(baseList, appliedQuery, lockedIds, filter) {
        baseList?.let { list ->
            filter.apply(list.filter { it.categoryId !in lockedIds && matchesQuery(it.name, appliedQuery) })
        }
    }
    val genres = remember(baseList) { ContentFilter.genres(baseList.orEmpty()) }

    val title = when (type) {
        ContentType.LIVE -> "Live TV"
        ContentType.MOVIE -> "Filme"
        ContentType.SERIES -> "Serien"
    }
    val selectedName = when (selected) {
        CAT_FAV -> "Favoriten"
        CAT_RECENT -> "Zuletzt gesehen"
        CAT_ALL -> "Alle"
        else -> categories?.firstOrNull { it.id == selected }?.name?.let { if (language.isNotEmpty()) stripLanguage(it) else it } ?: ""
    }

    // Querformat/Tablet/TV: keine eigene Titelleiste -> mehr Platz fuer Inhalte
    val wideLayout = LocalConfiguration.current.screenWidthDp > 600
    Scaffold(
        topBar = {
            if (!wideLayout) PowerTopBar(title, onBack = onBack, actions = {
                IconButton(onClick = { source.clearCache(); allItems = null; reload++ }) { Icon(Icons.Filled.Refresh, "Neu laden") }
            })
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth > 600.dp
            val previewWidth = (maxWidth * 0.36f).coerceIn(260.dp, 460.dp)
            val sidebarWidth = if (maxWidth > 900.dp) 300.dp else 250.dp
            Row(Modifier.fillMaxSize()) {
                if (wide) {
                    CategorySidebar(
                        categories = categories.orEmpty(),
                        selected = if (searchAll) null else selected,
                        lockedIds = lockedIds,
                        language = language,
                        onLanguage = { container.settings.setCategoryLanguage(it) },
                        onSelect = ::selectCategory,
                        modifier = Modifier.width(sidebarWidth).fillMaxHeight(),
                        title = title,
                        onBack = onBack,
                        prefs = container.categoryPrefs,
                        prefsScope = "${container.source?.profile?.id}|${type.name}",
                        counts = sidebarCounts,
                    )
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    // Werkzeugleiste
                    val searchField = @Composable { mod: Modifier ->
                        CompactSearchField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = when {
                                scoped -> "In „$selectedName“ suchen"
                                langCategoryIds != null -> "$title suchen (alle $language-Kategorien)"
                                else -> "$title suchen (alle Kategorien)"
                            },
                            modifier = mod,
                        )
                    }
                    val scopeToggle = @Composable {
                        if (selected != CAT_ALL) {
                            Text(
                                if (searchEverywhere) "Ueberall" else "Nur hier",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (searchEverywhere) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .tvFocus(RoundedCornerShape(8.dp), 1f)
                                    .clickable { searchEverywhere = !searchEverywhere }
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                    val filterButton = @Composable {
                        IconButton(onClick = { showFilter = true }, modifier = Modifier.tvFocus(RoundedCornerShape(20.dp), 1f)) {
                            BadgedBox(badge = { if (filter.activeCount > 0) Badge { Text("${filter.activeCount}") } }) {
                                Icon(Icons.Filled.FilterList, "Filter")
                            }
                        }
                    }
                    if (wide) {
                        // Querformat: Suche · Filter · Aktualisieren in einer flachen Zeile
                        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            searchField(Modifier.weight(1f))
                            scopeToggle()
                            filterButton()
                            IconButton(
                                onClick = { source.clearCache(); allItems = null; reload++ },
                                modifier = Modifier.tvFocus(RoundedCornerShape(20.dp), 1f),
                            ) { Icon(Icons.Filled.Refresh, "Neu laden") }
                        }
                    } else {
                        // Hochformat: Zeile 1 Kategorie + Filter, Zeile 2 Suche ueber die volle Breite
                        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { showCategoryPicker = true },
                                modifier = Modifier.weight(1f).tvFocus(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    selectedName.ifBlank { "Kategorie waehlen" },
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.Filled.ArrowDropDown, null)
                            }
                            filterButton()
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            searchField(Modifier.weight(1f))
                            scopeToggle()
                        }
                    }
                    // Info-Zeile
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                !searching -> selectedName
                                scoped -> "Suche „$appliedQuery“ in $selectedName"
                                langCategoryIds != null -> "Suche „$appliedQuery“ in allen $language-Kategorien"
                                else -> "Suche „$appliedQuery“ in allen Kategorien"
                            },
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        shown?.let {
                            Text("  ·  ${it.size} ${if (type == ContentType.LIVE) "Kanaele" else "Titel"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        if (searchAll && allItems == null && searchError == null) {
                            Spacer(Modifier.width(8.dp))
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text("  Lade alle $title...", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    when {
                        searchAll && searchError != null -> ErrorBox(searchError!!, onRetry = { searchError = null; reload++ })
                        error != null && shown.isNullOrEmpty() -> ErrorBox(error!!, onRetry = { reload++ })
                        shown == null -> LoadingBox()
                        shown.isEmpty() -> ErrorBox(
                            when {
                                searching -> "Keine Treffer fuer „$appliedQuery“"
                                filter.activeCount > 0 -> "Keine Eintraege fuer diese Filter"
                                selected == CAT_FAV -> "Noch keine Favoriten"
                                selected == CAT_RECENT -> "Noch nichts angesehen"
                                else -> "Keine Eintraege"
                            }
                        )
                        type == ContentType.LIVE -> Row(Modifier.fillMaxSize()) {
                          val withPreview = wide && container.isTvDevice
                          LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(8.dp)) {
                            itemsIndexed(shown) { index, item ->
                                ChannelRow(
                                    item = item,
                                    isFavorite = favorites.any { it.key == item.key },
                                    onToggleFavorite = { container.favorites.toggle(item) },
                                    onLongClick = { actionsFor = item },
                                    onFocused = if (withPreview) ({ previewItem = item }) else null,
                                    onClick = {
                                        val entries = shown.map { PlayEntry(it.name, source.streamUrl(it), it, live = true) }
                                        if (withPreview) {
                                            // Verbindung der Vorschau erst freigeben (Zugaenge mit nur 1 Verbindung)
                                            preview.stop()
                                            scope.launch { kotlinx.coroutines.delay(350); startPlayback(context, container, entries, index) }
                                        } else startPlayback(context, container, entries, index)
                                    },
                                )
                            }
                          }
                          if (withPreview) {
                              val pi = previewItem?.takeIf { p -> shown.any { it.key == p.key } }
                              val pid = source.profile.id
                              com.poweriptv.app.ui.components.LivePreviewPane(
                                  container = container, handle = preview, item = pi,
                                  url = pi?.let { source.streamUrl(it) },
                                  blocked = pi != null && container.parental.isItemBlocked(pid, pi),
                                  modifier = Modifier.width(previewWidth).fillMaxHeight(),
                              )
                          }
                        }
                        else -> {
                          val resumeVersion by container.resume.version.collectAsState()
                          LazyVerticalGrid(
                            columns = GridCells.Adaptive(if (wide) 130.dp else 110.dp),
                            contentPadding = PaddingValues(8.dp),
                        ) {
                            items(shown) { item ->
                                PosterCard(item.name, item.logo, onClick = {
                                    if (source.supportsDetails) onOpenDetail(item)
                                    else startPlayback(
                                        context, container,
                                        listOf(PlayEntry(item.name, source.streamUrl(item), item, live = false)), 0,
                                    )
                                }, subtitle = listOfNotNull(item.year?.toString(), item.ratingValue?.let { "★ %.1f".format(it) }).joinToString("  "),
                                    watched = item.type == ContentType.MOVIE && resumeVersion >= 0 && container.resume.isWatched(source.streamUrl(item)),
                                    progress = if (item.type == ContentType.MOVIE) container.resume.progress(source.streamUrl(item)) else null,
                                    favorite = item.key in listedKeys,
                                    onLongClick = { actionsFor = item },
                                    focusKey = "p_" + item.key,
                                )
                            }
                          }
                        }
                    }
                }
            }
        }
    }

    if (showCategoryPicker) {
        Dialog(onDismissRequest = { showCategoryPicker = false }) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                CategorySidebar(
                    categories = categories.orEmpty(),
                    selected = selected,
                    lockedIds = lockedIds,
                    language = language,
                    onLanguage = { container.settings.setCategoryLanguage(it) },
                    onSelect = ::selectCategory,
                    modifier = Modifier.fillMaxWidth().height(520.dp),
                    prefs = container.categoryPrefs,
                    prefsScope = "${container.source?.profile?.id}|${type.name}",
                    counts = sidebarCounts,
                )
            }
        }
    }

    if (showFilter) {
        FilterDialog(
            filter = filter,
            genres = genres,
            showRatingAndYear = type != ContentType.LIVE,
            onChange = { filter = it },
            onDismiss = { showFilter = false },
        )
    }

    pinFor?.let { c ->
        PinDialog(container.parental, onDismiss = { pinFor = null }, onSuccess = { selected = c.id; pinFor = null })
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ChannelRow(
    item: ContentItem, isFavorite: Boolean, onToggleFavorite: () -> Unit,
    onLongClick: (() -> Unit)? = null, onFocused: (() -> Unit)? = null, onClick: () -> Unit,
) {
    // Fernbedienung: Rechts von der Zeile -> Herz, Links vom Herz zurueck auf die Zeile
    val rowFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val heartFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var rowFocused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .focusMemory("ch_" + item.key)
            .focusRequester(rowFocus)
            .onFocusChanged { rowFocused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (rowFocused && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown &&
                    e.key == androidx.compose.ui.input.key.Key.DirectionRight
                ) { runCatching { heartFocus.requestFocus() }; true } else false
            }
            .tvFocus(RoundedCornerShape(10.dp), 1.02f)
            .then(if (onFocused != null) Modifier.onFocusChanged { if (it.isFocused) onFocused() } else Modifier)
            // Fernbedienung: Menue-Taste wirkt wie langes Druecken
            .then(if (onLongClick != null) Modifier.onPreviewKeyEvent { e ->
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Menu) { onLongClick(); true } else false
            } else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.LiveTv, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!item.logo.isNullOrBlank()) {
                AsyncImage(item.logo, item.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        item.number?.let {
            Text("$it", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 10.dp))
        }
        Text(item.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.focusRequester(heartFocus).onPreviewKeyEvent { e ->
                if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.DirectionLeft) {
                    runCatching { rowFocus.requestFocus() }; true
                } else false
            }.tvFocus(CircleShape, 1.15f),
        ) {
            Icon(
                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                "Favorit",
                tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
