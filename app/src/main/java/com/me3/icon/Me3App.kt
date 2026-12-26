package com.me3.icon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun Me3App() {
    var showIconPack by rememberSaveable { mutableStateOf(false) }
    if (showIconPack) {
        BackHandler { showIconPack = false }
        IconPackScreen(onBack = { showIconPack = false })
    } else {
        AppCheckScreen(onOpenIconPack = { showIconPack = true })
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppCheckScreen(onOpenIconPack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var apps by remember { mutableStateOf<List<AppItem>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var builtinComponents by remember { mutableStateOf<Set<String>>(emptySet()) }
    var importedComponents by remember { mutableStateOf(loadImportedComponents(context)) }
    var reloadToken by remember { mutableIntStateOf(0) }

    var savedFilterOrdinal by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(
        initialPage = savedFilterOrdinal.coerceIn(0, AppFilter.entries.size - 1),
        pageCount = { AppFilter.entries.size },
    )
    LaunchedEffect(pagerState.currentPage) {
        savedFilterOrdinal = pagerState.currentPage
    }
    val filter = AppFilter.entries[pagerState.currentPage]
    var sort by rememberSaveable { mutableStateOf(AppSort.NAME) }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }
    var showInfo by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<List<AppItem>>(emptyList()) }

    val searchBarState = rememberSearchBarState()
    val textFieldState = rememberTextFieldState()
    val query = textFieldState.text.toString().trim()

    // 后台预热图标包位图缓存，打开图标包页面时可直接复用
    LaunchedEffect(Unit) {
        val slugs = resources.getStringArray(R.array.app_slugs).toList()
        IconPackBitmapCache.preload(context.applicationContext, context.packageName, slugs)
    }

    LaunchedEffect(reloadToken) {
        apps = null
        loadError = null
        try {
            val result = withContext(Dispatchers.IO) {
                val builtin = loadBuiltinComponents(context)
                val list = loadInstalledApps(context)
                builtin to list
            }
            builtinComponents = result.first
            apps = result.second
        } catch (e: Exception) {
            loadError = e.message ?: ""
        }
    }

    val adaptedSet = remember(builtinComponents, importedComponents) { builtinComponents + importedComponents }

    val sortedApps = remember(apps, sort, query, adaptedSet) {
        val all = apps ?: emptyList()
        val q = query.lowercase(Locale.getDefault())
        val matched = all.filter { app ->
            q.isEmpty() ||
                app.label.lowercase(Locale.getDefault()).contains(q) ||
                app.packageName.lowercase(Locale.getDefault()).contains(q)
        }
        when (sort) {
            AppSort.NAME -> matched.sortedBy { it.label.lowercase(Locale.getDefault()) }
            AppSort.STATUS -> matched.sortedWith(
                compareBy<AppItem> { if (it.isAdapted(adaptedSet)) 1 else 0 }
                    .thenBy { it.label.lowercase(Locale.getDefault()) }
            )
            AppSort.INSTALL_TIME -> matched.sortedByDescending { it.firstInstallTime }
        }
    }

    val visibleApps = remember(sortedApps, filter, adaptedSet) {
        when (filter) {
            AppFilter.ALL -> sortedApps
            AppFilter.UNADAPTED -> sortedApps.filter { !it.isAdapted(adaptedSet) }
            AppFilter.ADAPTED -> sortedApps.filter { it.isAdapted(adaptedSet) }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            val list = pendingExport
            scope.launch {
                val message = withContext(Dispatchers.IO) {
                    try {
                        val adapted = builtinComponents + importedComponents
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            exportAppsZip(context, list, adapted, os)
                        } ?: throw IllegalStateException("无法写入文件")
                        resources.getString(R.string.export_done, list.size)
                    } catch (e: Exception) {
                        resources.getString(R.string.export_failed, e.message ?: "")
                    }
                }
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val set = readAppfilterStream(input)
                            if (set.isNotEmpty()) {
                                saveImportedComponents(context, set)
                                set
                            } else {
                                null
                            }
                        }
                    } catch (e: Exception) {
                        null
                    }
                }
                if (imported != null) {
                    importedComponents = imported
                    snackbarHostState.showSnackbar(resources.getString(R.string.import_done, imported.size))
                } else {
                    snackbarHostState.showSnackbar(resources.getString(R.string.import_empty))
                }
            }
        }
    }

    fun toggle(pkg: String) {
        selectedPackages = if (pkg in selectedPackages) selectedPackages - pkg else selectedPackages + pkg
    }

    fun startExport(list: List<AppItem>, filename: String) {
        if (list.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.nothing_to_export)) }
            return
        }
        pendingExport = list
        exportLauncher.launch(filename)
    }

    fun copySelectedPackages() {
        val names = apps?.filter { it.packageName in selectedPackages }?.map { it.packageName } ?: emptyList()
        if (names.isEmpty()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("packages", names.joinToString("\n")))
        scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.copied_packages, names.size)) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Crossfade(targetState = selectedPackages.isNotEmpty(), label = "topBar") { selecting ->
                    if (selecting) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.selected_count, selectedPackages.size),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                )
                            },
                            actions = {
                                IconButton(onClick = { selectedPackages = visibleApps.map { it.packageName }.toSet() }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_select_all),
                                        contentDescription = stringResource(R.string.action_select_all),
                                    )
                                }
                                IconButton(onClick = { selectedPackages = emptySet() }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_deselect),
                                        contentDescription = stringResource(R.string.action_clear_selection),
                                    )
                                }
                                IconButton(onClick = { selectedPackages = emptySet() }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = stringResource(R.string.action_exit_selection),
                                    )
                                }
                            },
                        )
                    } else {
                        TopAppBar(
                            title = { Text(stringResource(R.string.app_name)) },
                            navigationIcon = {
                                IconButton(onClick = onOpenIconPack) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_palette),
                                        contentDescription = stringResource(R.string.action_icon_pack),
                                    )
                                }
                            },
                            actions = {
                                IconButton(onClick = {
                                    importLauncher.launch(arrayOf("text/xml", "application/xml", "text/plain", "*/*"))
                                }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_download),
                                        contentDescription = stringResource(R.string.action_import),
                                    )
                                }
                                IconButton(onClick = {
                                    val unadapted = (apps ?: emptyList()).filter { !it.isAdapted(adaptedSet) }
                                    startExport(unadapted, resources.getString(R.string.export_unadapted_filename))
                                }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_upload),
                                        contentDescription = stringResource(R.string.action_export),
                                    )
                                }
                                IconButton(onClick = { showInfo = true }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_info),
                                        contentDescription = stringResource(R.string.action_info),
                                    )
                                }
                            },
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize(),
            ) {
                SearchBar(
                    state = searchBarState,
                    inputField = { SearchInputField(searchBarState, textFieldState, scope) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )

                FilterAndSortRow(
                    filter = filter,
                    onFilterChange = { target ->
                        scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                    },
                    sort = sort,
                    onSortChange = { sort = it },
                    sortMenuExpanded = sortMenuExpanded,
                    onSortMenuExpandedChange = { sortMenuExpanded = it },
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    when {
                        loadError != null -> ErrorState(message = loadError ?: "", onRetry = { reloadToken++ })
                        apps == null -> LoadingState()
                        else -> HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                            key = { it },
                        ) { page ->
                            val pageFilter = AppFilter.entries[page]
                            val pageApps = remember(sortedApps, pageFilter, adaptedSet) {
                                when (pageFilter) {
                                    AppFilter.ALL -> sortedApps
                                    AppFilter.UNADAPTED -> sortedApps.filter { !it.isAdapted(adaptedSet) }
                                    AppFilter.ADAPTED -> sortedApps.filter { it.isAdapted(adaptedSet) }
                                }
                            }
                            if (pageApps.isEmpty()) {
                                EmptyState()
                            } else {
                                AppList(
                                    apps = pageApps,
                                    adaptedSet = adaptedSet,
                                    selectedPackages = selectedPackages,
                                    onToggle = { toggle(it) },
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp),
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = selectedPackages.isNotEmpty(),
                            enter = slideInVertically(
                                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                                initialOffsetY = { it / 2 },
                            ) + fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                            exit = slideOutVertically(
                                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                                targetOffsetY = { it / 2 },
                            ) + fadeOut(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()),
                        ) {
                        HorizontalFloatingToolbar(expanded = true) {
                            FilledTonalButton(onClick = { copySelectedPackages() }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_content_copy),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_copy_packages))
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(onClick = {
                                val list = (apps ?: emptyList()).filter { it.packageName in selectedPackages }
                                startExport(list, resources.getString(R.string.export_selected_filename))
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_file_download),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_export_selected))
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    ExpandedFullScreenSearchBar(
        state = searchBarState,
        inputField = { SearchInputField(searchBarState, textFieldState, scope) },
    ) {
        when {
            apps == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.loading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            visibleApps.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.empty_search),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(visibleApps, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        adapted = app.isAdapted(adaptedSet),
                        checked = app.packageName in selectedPackages,
                        onToggle = { toggle(app.packageName) },
                    )
                }
            }
        }
    }

    if (showInfo) {
        ModalBottomSheet(onDismissRequest = { showInfo = false }) {
            Column(
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            ) {
                Text(
                    text = stringResource(R.string.info_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.info_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.info_body_2),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SearchInputField(
    searchBarState: SearchBarState,
    textFieldState: TextFieldState,
    scope: CoroutineScope,
) {
    SearchBarDefaults.InputField(
        textFieldState = textFieldState,
        searchBarState = searchBarState,
        onSearch = { scope.launch { searchBarState.animateToCollapsed() } },
        placeholder = {
            Text(
                text = stringResource(R.string.search_placeholder),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        leadingIcon = {
            Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null)
        },
        trailingIcon = {
            if (textFieldState.text.isNotEmpty()) {
                IconButton(onClick = {
                    textFieldState.clearText()
                    scope.launch { searchBarState.animateToCollapsed() }
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            }
        },
    )
}

@Composable
private fun FilterAndSortRow(
    filter: AppFilter,
    onFilterChange: (AppFilter) -> Unit,
    sort: AppSort,
    onSortChange: (AppSort) -> Unit,
    sortMenuExpanded: Boolean,
    onSortMenuExpandedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            ButtonGroup(
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState = menuState) },
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                customItem(
                    buttonGroupContent = {
                        FilterToggleButton(
                            checked = filter == AppFilter.ALL,
                            label = stringResource(R.string.filter_all),
                            iconRes = R.drawable.ic_apps,
                            iconFillRes = R.drawable.ic_apps_fill,
                            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                            onCheckedChange = { onFilterChange(AppFilter.ALL) },
                        )
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.filter_all)) },
                            onClick = {
                                onFilterChange(AppFilter.ALL)
                                state.dismiss()
                            },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        FilterToggleButton(
                            checked = filter == AppFilter.UNADAPTED,
                            label = stringResource(R.string.filter_unadapted),
                            iconRes = R.drawable.ic_pending,
                            iconFillRes = R.drawable.ic_pending_fill,
                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                            onCheckedChange = { onFilterChange(AppFilter.UNADAPTED) },
                        )
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.filter_unadapted)) },
                            onClick = {
                                onFilterChange(AppFilter.UNADAPTED)
                                state.dismiss()
                            },
                        )
                    },
                )
                customItem(
                    buttonGroupContent = {
                        FilterToggleButton(
                            checked = filter == AppFilter.ADAPTED,
                            label = stringResource(R.string.filter_adapted),
                            iconRes = R.drawable.ic_check_circle,
                            iconFillRes = R.drawable.ic_check_circle_fill,
                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            onCheckedChange = { onFilterChange(AppFilter.ADAPTED) },
                        )
                    },
                    menuContent = { state ->
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.filter_adapted)) },
                            onClick = {
                                onFilterChange(AppFilter.ADAPTED)
                                state.dismiss()
                            },
                        )
                    },
                )
            }
        }

        Spacer(Modifier.width(8.dp))

        Box {
            IconButton(onClick = { onSortMenuExpandedChange(true) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_sort),
                    contentDescription = stringResource(R.string.action_sort),
                )
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { onSortMenuExpandedChange(false) },
            ) {
                SortMenuItem(
                    label = stringResource(R.string.sort_name),
                    selected = sort == AppSort.NAME,
                    onClick = {
                        onSortChange(AppSort.NAME)
                        onSortMenuExpandedChange(false)
                    },
                )
                SortMenuItem(
                    label = stringResource(R.string.sort_status),
                    selected = sort == AppSort.STATUS,
                    onClick = {
                        onSortChange(AppSort.STATUS)
                        onSortMenuExpandedChange(false)
                    },
                )
                SortMenuItem(
                    label = stringResource(R.string.sort_install_time),
                    selected = sort == AppSort.INSTALL_TIME,
                    onClick = {
                        onSortChange(AppSort.INSTALL_TIME)
                        onSortMenuExpandedChange(false)
                    },
                )
            }
        }
    }
}

@Composable
private fun SortMenuItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.labelLarge) },
        onClick = onClick,
        trailingIcon = if (selected) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle_fill),
                    contentDescription = null,
                )
            }
        } else {
            null
        },
    )
}

@Composable
private fun FilterToggleButton(
    checked: Boolean,
    label: String,
    iconRes: Int,
    iconFillRes: Int,
    shapes: ToggleButtonShapes,
    onCheckedChange: (Boolean) -> Unit,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { if (it) onCheckedChange(it) },
        shapes = shapes,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        icon = {
            Icon(
                painter = painterResource(if (checked) iconFillRes else iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

@Composable
private fun AppList(
    apps: List<AppItem>,
    adaptedSet: Set<String>,
    selectedPackages: Set<String>,
    onToggle: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        items(apps, key = { it.packageName }) { app ->
            AppRow(
                app = app,
                adapted = app.isAdapted(adaptedSet),
                checked = app.packageName in selectedPackages,
                onToggle = { onToggle(app.packageName) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppItem,
    adapted: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onToggle, onLongClick = onToggle),
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { onToggle() })
                Spacer(Modifier.width(8.dp))
                val icon = app.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_apps),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        headlineContent = {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.entry_count, app.components.size),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }
        },
        trailingContent = { StatusChip(adapted = adapted) },
    )
}

@Composable
private fun StatusChip(adapted: Boolean) {
    val containerColor = if (adapted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val contentColor = if (adapted) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = stringResource(if (adapted) R.string.status_adapted else R.string.status_unadapted),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LoadingIndicator(modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_search_off),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.empty_search),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.error_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (message.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onRetry) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IconPackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val entries = remember(resources) {
        val labels = resources.getStringArray(R.array.app_labels)
        val slugs = resources.getStringArray(R.array.app_slugs)
        (0 until minOf(labels.size, slugs.size)).map { labels[it] to slugs[it] }
    }
    val slugs = remember(entries) { entries.map { it.second } }
    val bitmaps by produceState<Map<String, ImageBitmap>>(
        initialValue = IconPackBitmapCache.snapshot(),
        key1 = slugs,
    ) {
        value = IconPackBitmapCache.preload(context.applicationContext, context.packageName, slugs)
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.icon_pack_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 84.dp),
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.covered, entries.size),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            gridItems(entries, key = { it.second }, contentType = { "icon" }) { (label, slug) ->
                IconPackCell(label = label, bitmap = bitmaps[slug])
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun IconPackCell(label: String, bitmap: ImageBitmap?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
            )
        } else {
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_apps),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
