package io.cleannotes.app

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.key

import androidx.compose.animation.core.Animatable

import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingActionButtonMenuScope
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.ripple
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import org.json.JSONObject
import android.content.Context
import androidx.core.content.edit
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
fun NoteList(
    app: App,
    syncing: Boolean,
    snackbar: SnackbarHostState,
    view: String,
    all: List<NoteRow>,
    listState: LazyListState,
    gridState: LazyStaggeredGridState,
    dailyDay: MutableState<String>,
    onView: (String) -> Unit,
    onSync: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenPdf: (note: String, target: String) -> Unit,
    onNew: (notebook: String?, tag: String?) -> Unit,
    onNewReminder: (at: String?, title: String?) -> Unit,
    onEditReminder: (String) -> Unit,
    onEditTask: (noteId: String, taskId: String) -> Unit,
    onRemindNote: (String) -> Unit,
    agendaToggle: Boolean,
    /** False until the notes are first read, so an empty view does not say so too early. */
    loaded: Boolean,
    /** False while two notes take the room, so the sidebar slides in as on phones. */
    sidebar: Boolean = true,
) {
    val notebooks by remember { app.db.dao().liveNotebooks() }.collectAsStateWithLifecycle(emptyList())
    val trashed by remember { app.db.dao().liveTrash() }.collectAsStateWithLifecycle(emptyList())
    val syncedAt by app.sync.syncedAt.collectAsState()
    val paired by app.sync.paired.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val from = LocalOpenFrom.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf<NotebookRow?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<NotebookRow?>(null) }
    var renamingTag by remember { mutableStateOf(false) }
    var deletingTag by remember { mutableStateOf(false) }
    // Collapsed tag paths, newline-joined so the state survives rotation.
    var collapsed by rememberSaveable { mutableStateOf("") }
    val ui = remember { app.getSharedPreferences("ui", Context.MODE_PRIVATE) }
    var tagsOpen by remember { mutableStateOf(ui.getBoolean("tagsOpen", true)) }
    var sort by remember { mutableStateOf(ui.getString("sort", "updated")!!) }
    var sorting by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf(ui.getBoolean("grid", false)) }
    // Phones switch Today between month, week and day with a pill at the bottom; wide screens show week or day beside the list.
    val todayPill = agendaToggle && view == "daily"
    val pillShown = remember { mutableStateOf(true) }
    LaunchedEffect(view, app.todayView) { pillShown.value = true }
    val hidePill = rememberHideOnScroll(pillShown)
    var adding by remember { mutableStateOf(false) }
    val colors = remember(all) { all.associate { it.id to it.facts.color } }
    val byId = remember(all) { all.associateBy { it.id } }
    val dark = LocalDark.current
    var shutNotes by remember { mutableStateOf(ui.getStringSet("collapsedNotes", emptySet())!!.toSet()) }
    val tag = view.removePrefix("tag:").takeIf { view.startsWith("tag:") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val closeSearch = { searching = false; query = "" }
    // The drawer shows the open count, the Tasks view the groups.
    val tasks = remember(all) {
        groupTasks(all.filter { it.archivedAt == null }.flatMap { it.facts.tasks }, dateKey())
    }
    val reminderGroups = remember(all) { groupReminders(todayItems(all), java.time.LocalDate.now()) }
    var fabOpen by remember { mutableStateOf(false) }
    var remindersSelecting by remember { mutableStateOf(false) }
    LaunchedEffect(view) { fabOpen = false }
    val tree = remember(all) { buildTagTree(all.filter { it.archivedAt == null }.map { it.tagList }) }
    val current = notebooks.find { "nb:${it.id}" == view }
    // A notebook deleted on another device shows all notes, and new notes go outside any notebook.
    val listed = listFor(if (view.startsWith("nb:") && current == null) "all" else view, all)
    // Pinned first, then the chosen order, as on the web. Daily notes keep their date order.
    val notes = if (view == "daily") listed else listed.sortedWith(
        compareByDescending<NoteRow> { it.pinned }.then(
            when (sort) {
                "created" -> compareByDescending { it.facts.createdAt }
                "title" -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title.ifBlank { "Untitled" } }
                else -> compareByDescending { it.updatedAt }
            },
        ),
    )

    // Sub-notes nest where the web nests them: All, notebooks and tags.
    val rows = if (view == "all" || view.startsWith("nb:") || tag != null) nestNotes(notes, shutNotes, { it.id }, { it.parentId })
    else notes.map { Nested(it, 0, false) }
    var selected by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val selecting = selected != null
    val toggleSelected = { id: String -> selected = selected.orEmpty().let { if (id in it) it - id else it + id } }
    LaunchedEffect(view) { selected = null }
    val context = LocalContext.current
    val exportNotes = rememberNoteExporter(app)
    var bulkFormat by remember { mutableStateOf<String?>(null) }
    var bulkMoving by remember { mutableStateOf(false) }
    var bulkNaming by remember { mutableStateOf(false) }
    var bulkTags by remember { mutableStateOf(false) }
    var bulkColor by remember { mutableStateOf(false) }
    val picked = rows.map { it.note }.filter { it.id in selected.orEmpty() }
    val pickedIds = picked.map { it.id }

    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(searching && !drawer.isOpen) { closeSearch() }
    BackHandler(selecting && !drawer.isOpen) { selected = null }
    BackHandler(fabOpen && !drawer.isOpen) { fabOpen = false }
    // Wide screens keep the sidebar open beside the list, as the web does; phones slide it in.
    val wide = sidebar && with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= SIDEBAR_WIDTH
    val tabs = !wide && !searching && !selecting && !remindersSelecting
    var barHeight by remember { mutableIntStateOf(0) }
    // What floats outside the Scaffold sits on the bar, or on the system's own when there is none.
    val floor = if (tabs) Modifier.padding(bottom = with(LocalDensity.current) { barHeight.toDp() }) else Modifier.navigationBarsPadding()
    val openNote = LocalOpenNote.current
    val motion = MaterialTheme.motionScheme
    // These float over the message bar, so they move off its Undo themselves.
    val lift by animateDpAsState(if (snackbar.currentSnackbarData != null) 64.dp else 0.dp, motion.fastSpatialSpec(), label = "snackbarLift")
    // New notes only where they would show up, as on the web; reminders from there and from Today.
    val notesHere = view == "all" || current != null || tag != null
    val sheet: @Composable () -> Unit = {
            run {
                // Same order, icons (Lucide) and counts as the web's sidebar.
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    val pick = { key: String -> onView(key); scope.launch { drawer.close() } }
                    @Composable
                    fun Item(label: String, icon: Int, key: String, count: Int? = null) = NavigationDrawerItem(
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(painterResource(icon), null, Modifier.size(20.dp)) },
                        badge = { count?.takeIf { it > 0 }?.let { Text("$it") } },
                        selected = view == key,
                        onClick = { pick(key) },
                    )
                    Item("All notes", R.drawable.ic_library, "all", listFor("all", all).size)
                    Item("Today", R.drawable.ic_calendar_days, "daily", reminderGroups.today.size)
                    Item("To-dos", R.drawable.ic_circle_check, "tasks", tasks.overdue.size + tasks.today.size + tasks.upcoming.size + tasks.someday.size)
                    Item("PDFs", R.drawable.ic_file_text, "pdfs")
                    Item("Pinned", R.drawable.ic_pin, "pinned", listFor("pinned", all).size)
                    Item("Archive", R.drawable.ic_archive, "archive", listFor("archive", all).size)
                    Item("Trash", R.drawable.ic_trash, "trash", trashed.size)
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Notebooks", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = { creating = true; scope.launch { drawer.close() } }) {
                            Icon(painterResource(R.drawable.ic_plus), "New notebook", Modifier.size(18.dp))
                        }
                    }
                    notebooks.forEach { nb -> Item(nb.name.ifBlank { "Untitled" }, R.drawable.ic_book_open, "nb:${nb.id}", listFor("nb:${nb.id}", all).size) }
                    if (tree.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                tagsOpen = !tagsOpen
                                ui.edit { putBoolean("tagsOpen", tagsOpen) }
                            }.padding(16.dp, 12.dp, 16.dp, 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Tags", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            Icon(painterResource(R.drawable.ic_chevron_down), if (tagsOpen) "Collapse tags" else "Expand tags", Modifier.size(18.dp).turned(tagsOpen))
                        }
                        val shut = collapsed.split('\n').toSet()
                        // Every tag, with whether it shows, so a branch folds away instead of vanishing.
                        fun rows(nodes: List<TagNode>, depth: Int, shown: Boolean): List<Triple<TagNode, Int, Boolean>> =
                            nodes.flatMap { n -> listOf(Triple(n, depth, shown)) + rows(n.children, depth + 1, shown && n.path !in shut) }
                        rows(tree, 0, tagsOpen).forEach { (n, depth, shown) -> key(n.path) { AnimatedVisibility(shown, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
                            NavigationDrawerItem(
                                label = { Text(n.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                icon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(Modifier.width((depth * 16).dp))
                                        if (n.children.isEmpty()) Icon(painterResource(R.drawable.ic_hash), null, Modifier.size(18.dp))
                                        else Icon(
                                            painterResource(R.drawable.ic_chevron_down),
                                            if (n.path in shut) "Expand ${n.path}" else "Collapse ${n.path}",
                                            Modifier.size(18.dp).turned(n.path !in shut).clickable {
                                                collapsed = (if (n.path in shut) shut - n.path else shut + n.path).filter { it.isNotEmpty() }.joinToString("\n")
                                            },
                                        )
                                    }
                                },
                                badge = { Text(n.count.toString()) },
                                selected = view == "tag:${n.path}",
                                onClick = { pick("tag:${n.path}") },
                            )
                        } } }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Item("Settings", R.drawable.ic_settings_2, "settings")
                }
            }
    }
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            if (selecting) Text("${picked.size} selected")
                            else if (searching) {
                                val focus = remember { FocusRequester() }
                                LaunchedEffect(Unit) { focus.requestFocus() }
                                TextField(
                                    query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus),
                                    placeholder = { Text("Search notes and PDFs") },
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                    ),
                                )
                            } else Column {
                                Text(
                                    current?.name?.ifBlank { "Untitled" } ?: when (view) {
                                        "pinned" -> "Pinned"
                                        "archive" -> "Archive"
                                        "daily" -> "Today"
                                        "tasks" -> "To-dos"
                                        "pdfs" -> "PDFs"
                                        else -> tag?.let { "#$it" } ?: "Notes"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    when {
                                        !paired -> "On this device only"
                                        syncedAt == 0L -> "Not synced yet"
                                        else -> "Synced ${ago(syncedAt)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        navigationIcon = {
                            if (selecting) IconButton(onClick = { selected = null }) { Icon(painterResource(R.drawable.ic_x), "Leave select mode") }
                            else if (searching) IconButton(onClick = closeSearch) { Icon(painterResource(R.drawable.ic_arrow_left), "Close search") }
                            else if (!wide) IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(painterResource(R.drawable.ic_menu), "Notebooks") }
                        },
                        actions = {
                            if (selecting) {
                                val allOn = rows.isNotEmpty() && picked.size == rows.size
                                TextButton(onClick = { selected = if (allOn) emptyList() else rows.map { it.note.id } }) { Text(if (allOn) "Deselect all" else "Select all") }
                                return@TopAppBar
                            }
                            if (searching) {
                                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(painterResource(R.drawable.ic_x), "Clear search") }
                                return@TopAppBar
                            }
                            val layout = view !in listOf("daily", "tasks", "reminders", "pdfs")
                            val n = if (layout) 4 else 2
                            // 48dp wide, so with the 48dp touch height each button keeps a full touch target without gaps between them.
                            val wide = Modifier.size(48.dp, 40.dp)
                            Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                            FilledTonalIconButton(onClick = { searching = true }, connectedShapes(0, n), wide) { Icon(painterResource(R.drawable.ic_search), "Search") }
                            // Today has no menu; its + takes the place of the floating button.
                            if (view == "daily") Box {
                                FilledTonalIconButton(onClick = { adding = true }, connectedShapes(1, n), wide) { Icon(painterResource(R.drawable.ic_plus), "Add", Modifier.size(22.dp)) }
                                Menu(adding, { adding = false }) {
                                    MenuItem("Add reminder", {
                                        adding = false
                                        onNewReminder(dailyDay.value.takeIf { it != dateKey() }?.let { "${it}T09:00" }, null)
                                    }, R.drawable.ic_bell)
                                    MenuItem("Daily note", { adding = false; scope.launch { onOpen(app.dailyNote(dailyDay.value)) } }, R.drawable.ic_file_text)
                                }
                            }
                            if (layout) FilledTonalIconToggleButton(grid, {
                                grid = it
                                ui.edit { putBoolean("grid", grid) }
                            }, connectedToggleShapes(1, n), wide) {
                                Icon(painterResource(R.drawable.ic_layout_grid), "Grid view", Modifier.size(22.dp))
                            }
                            if (layout) Box {
                                FilledTonalIconButton(onClick = { sorting = true }, connectedShapes(2, n), wide) { Icon(painterResource(R.drawable.ic_arrow_down_up), "Sort by", Modifier.size(22.dp)) }
                                Menu(sorting, { sorting = false }) {
                                    listOf(Triple("updated", "Last edited", R.drawable.ic_clock), Triple("created", "Date created", R.drawable.ic_calendar_plus), Triple("title", "Title", R.drawable.ic_arrow_down_a_z)).forEach { (key, label, icon) ->
                                        MenuItem(label, {
                                            sorting = false
                                            sort = key
                                            ui.edit { putString("sort", key) }
                                        }, icon, checked = sort == key)
                                    }
                                }
                            }
                            if (view != "daily") Box {
                            FilledTonalIconButton(onClick = { menu = true }, connectedShapes(n - 1, n), wide) { Icon(painterResource(R.drawable.ic_ellipsis_vertical), "More") }
                            Menu(menu, { menu = false }) {
                                if (tag != null) {
                                    MenuItem("Rename tag", { menu = false; renamingTag = true }, R.drawable.ic_pencil)
                                    MenuItem("Delete tag", { menu = false; deletingTag = true }, R.drawable.ic_trash)
                                }
                                if (current != null) {
                                    MenuItem("Rename notebook", { menu = false; naming = current }, R.drawable.ic_pencil)
                                    MenuItem("Delete notebook", { menu = false; deleting = current }, R.drawable.ic_trash)
                                }
                                if (layout) MenuItem("Select", { menu = false; selected = emptyList() }, R.drawable.ic_square_check)
                                MenuItem("Settings", { menu = false; onView("settings") }, R.drawable.ic_settings_2)
                            }
                            }
                            }
                        },
                    )
                },
                bottomBar = {
                    // Search and select mode take the whole pane, so the bar steps aside.
                    if (tabs) ShortNavigationBar(Modifier.onSizeChanged { barHeight = it.height }) {
                        listOf(
                            Triple("all", "Notes", R.drawable.ic_library), Triple("daily", "Today", R.drawable.ic_calendar_days),
                            Triple("tasks", "To-dos", R.drawable.ic_circle_check), Triple("pdfs", "PDFs", R.drawable.ic_file_text),
                        ).forEach { (key, label, icon) ->
                            // Notebooks, tags, Pinned and Archive are lists of notes too.
                            val on = if (key == "all") view !in listOf("daily", "tasks", "pdfs") else view == key
                            ShortNavigationBarItem(on, { onView(key) }, { Icon(painterResource(icon), null) }, { Text(label, maxLines = 1) })
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { pad ->
                val pull = rememberPullToRefreshState()
                PullToRefreshBox(syncing, onSync, Modifier.padding(pad).fillMaxSize(), state = pull, indicator = {
                    PullToRefreshDefaults.LoadingIndicator(pull, syncing, Modifier.align(Alignment.TopCenter))
                }) {
                    // Each view fades and rises in, as one destination replacing another; one list state serves them all,
                    // so the old view is not kept alongside to fade out.
                    val arrive = remember { Animatable(1f) }
                    var shownView by remember { mutableStateOf(view) }
                    LaunchedEffect(view) {
                        if (view == shownView) return@LaunchedEffect
                        shownView = view
                        arrive.snapTo(0f)
                        arrive.animateTo(1f, motion.defaultSpatialSpec())
                    }
                    Box(Modifier.fillMaxSize().nestedScroll(hidePill).graphicsLayer {
                        alpha = arrive.value.coerceIn(0f, 1f)
                        translationY = (1f - arrive.value) * 24.dp.toPx()
                    }) {
                    // Searching covers every view, as on the web.
                    if (query.isNotBlank()) SearchBody(app, all, query, onOpen, onEditReminder, onOpenPdf)
                    else if (todayPill && app.todayView != "month") Agenda(app, all, colors, dailyDay, app.todayView == "week", onOpen, onEditReminder, onEditTask, onNewReminder, Modifier.fillMaxSize())
                    else if (view == "daily") DailyBody(app, all, colors, dailyDay, onOpen, onEditReminder, onEditTask, onRemindNote, reminderGroups) { remindersSelecting = it }
                    else if (view == "tasks") TasksBody(app, tasks, onOpen)
                    else if (view == "pdfs") PdfsBody(app, all, onOpenPdf)
                    else if (rows.isEmpty()) {
                        // Scrolls so that pulling to sync still works.
                        if (loaded) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                when {
                                    view == "pinned" -> "No pinned notes. Hold a note and choose Pin to top to keep it here."
                                    view == "archive" -> "No archived notes. Hold a note and choose Archive to put it away here."
                                    current != null -> "No notes in this notebook yet."
                                    tag != null -> "No notes with this tag."
                                    else -> "No notes yet."
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (notesHere) FilledTonalButton({ onNew(current?.id, tag) }) { Text("New note") }
                        }
                    }
                    else {
                        val toggle = { id: String ->
                            shutNotes = if (id in shutNotes) shutNotes - id else shutNotes + id
                            ui.edit { putStringSet("collapsedNotes", shutNotes) }
                        }
                        // Pinned notes stand apart from the rest; 0 when there is nothing to separate.
                        val rest = if (rows[0].note.pinned) rows.indexOfFirst { it.depth == 0 && !it.note.pinned }.coerceAtLeast(0) else 0
                        val endRoom = if (selecting) PILL_ROOM else if (notesHere) FAB_ROOM else 12.dp
                        if (grid) {
                            // Null is the break after the pinned notes.
                            val cells: List<Nested<NoteRow>?> = if (rest > 0) rows.take(rest) + null + rows.drop(rest) else rows
                            val neutral = MaterialTheme.colorScheme.outline
                            LazyVerticalStaggeredGrid(
                                StaggeredGridCells.Fixed(2), Modifier.fillMaxSize(), gridState,
                                contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = endRoom),
                                verticalItemSpacing = 8.dp,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // A note with sub-notes and the sub-notes under it take the full width, so the group stays together and in order.
                                items(cells.size, key = { cells[it]?.note?.id ?: "break" }, span = { i -> if (cells[i].let { it == null || it.hasKids || it.depth > 0 }) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane }) { i ->
                                    val (note, depth, hasKids) = cells[i] ?: return@items Spacer(Modifier.height(8.dp))
                                    var pressed by remember { mutableStateOf(false) }
                                    val sub = depth > 0
                                    val bg = noteColor(colors[note.id], dark)
                                    val rails = railColors(note, depth, byId, colors, dark, neutral)
                                    val nextDepth = cells.getOrNull(i + 1)?.depth ?: 0
                                    Box(Modifier.itemMotion(this).drawBehind {
                                        rails.forEachIndexed { k, c ->
                                            val bottom = size.height + if (nextDepth > k) 8.dp.toPx() else 0f
                                            drawRect(c, Offset((k * 16 + 6).dp.toPx(), 0f), Size(3.dp.toPx(), bottom))
                                        }
                                    }.padding(start = (depth * 16).dp)) {
                                        val on = if (selecting) note.id in selected.orEmpty() else note.id == openNote
                                        val corner by animateDpAsState(if (on) 28.dp else 16.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "cardCorner")
                                        val fill by animateColorAsState(if (on) MaterialTheme.colorScheme.secondaryContainer else bg ?: MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.motionScheme.fastEffectsSpec(), label = "cardFill")
                                        Surface(Modifier.noteBounds("${note.id}|list", 16.dp), shape = RoundedCornerShape(corner), color = fill) {
                                            Column(Modifier.fillMaxWidth().combinedClickable(onClick = { if (selecting) toggleSelected(note.id) else { from.value = "${note.id}|list"; onOpen(note.id) } }, onLongClick = {
                                                if (!selecting) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    pressed = true
                                                }
                                            }).padding(if (sub) 12.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                NoteTitle(note, hasKids, selecting, if (sub) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium, bg != null, maxLines = 2)
                                                Text(
                                                    if (note.isLocked) "Locked" else note.text.take(400).ifBlank { "No content yet" },
                                                    style = if (sub) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                                                    color = if (bg != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = if (sub) 2 else if (hasKids) 3 else 6,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (hasKids) SubNotesToggle(note.id !in shutNotes, selecting, if (sub) (-2).dp else 2.dp) { toggle(note.id) }
                                        if (selecting) Tick(note.id in selected.orEmpty())
                                        NoteMenu(app, note, all, pressed, { pressed = false }, { it() }, {}, onRemindNote, centered = true, onExport = { f -> exportNotes(listOf(note.id), f) }, onShare = { f -> shareNotes(app, context, listOf(note.id), f) }, onSelect = { selected = listOf(note.id) })
                                    }
                                }
                            }
                        } else LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(top = 4.dp, bottom = endRoom)) {
                        itemsIndexed(rows, key = { _, r -> r.note.id }) { i, (note, depth, hasKids) ->
                            var pressed by remember { mutableStateOf(false) }
                            val bg = noteColor(colors[note.id], dark)
                            val rails = railColors(note, depth, byId, colors, dark, MaterialTheme.colorScheme.outline)
                            // Drawn on the whole item so the line crosses the space between rows too.
                            Column(Modifier.itemMotion(this).drawBehind {
                                rails.forEachIndexed { k, c -> drawRect(c, Offset((k * 16 + 14).dp.toPx(), 0f), Size(3.dp.toPx(), size.height)) }
                            }.padding(start = (8 + depth * 16).dp, top = if (i > 0 && i == rest) 16.dp else 0.dp, end = 8.dp, bottom = 2.dp)) {
                            Box {
                            val on = if (selecting) note.id in selected.orEmpty() else note.id == openNote
                            val fill by animateColorAsState(if (on) MaterialTheme.colorScheme.secondaryContainer else bg ?: Color.Transparent, MaterialTheme.motionScheme.fastEffectsSpec(), label = "rowFill")
                            Column(Modifier.fillMaxWidth().noteBounds("${note.id}|list", 16.dp).clip(MaterialTheme.shapes.medium).drawBehind { drawRect(fill) }.combinedClickable(onClick = { if (selecting) toggleSelected(note.id) else { from.value = "${note.id}|list"; onOpen(note.id) } }, onLongClick = {
                                if (!selecting) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    pressed = true
                                }
                            }).padding(12.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                NoteTitle(note, hasKids, selecting, MaterialTheme.typography.bodyLarge, bg != null)
                                Text(
                                    if (note.isLocked) "Locked" else note.text.replace('\n', ' ').take(170).ifBlank { "No content yet" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (bg != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (hasKids) SubNotesToggle(note.id !in shutNotes, selecting, (-2).dp) { toggle(note.id) }
                            if (selecting) Tick(note.id in selected.orEmpty())
                            NoteMenu(app, note, all, pressed, { pressed = false }, { it() }, {}, onRemindNote, centered = true, onExport = { f -> exportNotes(listOf(note.id), f) }, onShare = { f -> shareNotes(app, context, listOf(note.id), f) }, onSelect = { selected = listOf(note.id) })
                            }
                            }
                        }
                        }
                        if (selecting) {
                            // Daily notes cannot be pinned, copied or archived, as on the web.
                            val plain = picked.filter { it.kind != "daily" }
                            val plainIds = plain.map { it.id }
                            val allPinned = plain.isNotEmpty() && plain.all { it.pinned }
                            val inArchive = view == "archive"
                            val done = { selected = null }
                            var more by remember { mutableStateOf(false) }
                            Surface(
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp).offset { IntOffset(0, -lift.roundToPx()) },
                                shape = RoundedCornerShape(36.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 6.dp,
                            ) {
                                Row(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
                                    val on = picked.isNotEmpty()
                                    PillAction("Move", R.drawable.ic_folder_input, on) { bulkMoving = true }
                                    PillAction("Share", R.drawable.ic_share_2, on) { bulkFormat = "share" }
                                    PillAction(if (allPinned) "Unpin" else "Pin", R.drawable.ic_pin, plain.isNotEmpty()) {
                                        app.scope.launch { plainIds.forEach { id -> app.updateNote(id) { j, _ -> j.put("pinned", !allPinned) } } }
                                        done()
                                    }
                                    PillAction("Delete", R.drawable.ic_trash, on) {
                                        val ids = pickedIds
                                        app.scope.launch { ids.forEach { app.trashNote(it) }; app.trashed.emit(ids) }
                                        done()
                                    }
                                    Box(Modifier.weight(1f)) {
                                        Row { PillAction("More", R.drawable.ic_ellipsis_vertical, on) { more = true } }
                                        Menu(more, { more = false }) {
                                            MenuItem("Export", { more = false; bulkFormat = "export" }, R.drawable.ic_download)
                                            if (plain.isNotEmpty()) {
                                                MenuItem("Duplicate", {
                                                    more = false
                                                    app.scope.launch { plainIds.forEach { app.duplicateNote(it) } }
                                                    done()
                                                }, R.drawable.ic_copy)
                                                MenuItem(if (inArchive) "Unarchive" else "Archive", {
                                                    more = false
                                                    app.scope.launch { plainIds.forEach { id -> app.updateNote(id) { j, now -> j.put("archivedAt", if (inArchive) JSONObject.NULL else now) } } }
                                                    done()
                                                }, R.drawable.ic_archive)
                                            }
                                            MenuItem("Tags", { more = false; bulkTags = true }, R.drawable.ic_tag)
                                            MenuItem("Color", { more = false; bulkColor = true }, R.drawable.ic_palette)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
            // Outside the Scaffold, so the dim behind an open + menu covers the top bar too.
            FabScrim(fabOpen) { fabOpen = false }
            if (todayPill && !searching && !remindersSelecting) androidx.compose.animation.AnimatedVisibility(
                pillShown.value, Modifier.align(Alignment.BottomCenter).then(floor).padding(bottom = 16.dp).offset { IntOffset(0, -lift.roundToPx()) },
                enter = androidx.compose.animation.slideInVertically(motion.defaultSpatialSpec()) { it * 2 },
                exit = androidx.compose.animation.slideOutVertically(motion.defaultSpatialSpec()) { it * 2 },
            ) { TodayPill(app, month = true) }
            if (!searching && !selecting && notesHere) {
                Box(Modifier.align(Alignment.BottomEnd).then(floor).padding(16.dp).offset { IntOffset(0, -lift.roundToPx()) }) {
                    MorphFab(fabOpen, { fabOpen = it }, Modifier.noteBounds(from.value.takeIf { it.endsWith("|fab") }, 16.dp)) {
                        if (notesHere) FabAction("New note", R.drawable.ic_square_pen) { fabOpen = false; onNew(current?.id, tag) }
                        FabAction("Add reminder", R.drawable.ic_bell) { fabOpen = false; from.value = "rem:new|fab"; onNewReminder(null, null) }
                    }
                }
            }
        }
    }
    if (wide) PermanentNavigationDrawer({ PermanentDrawerSheet(Modifier.width(300.dp)) { sheet() } }) { body() }
    else ModalNavigationDrawer({ ModalDrawerSheet { sheet() } }, drawerState = drawer) { body() }

    bulkFormat?.let { mode ->
        val noun = if (pickedIds.size == 1) "note" else "${pickedIds.size} notes"
        FormatDialog("${if (mode == "share") "Share" else "Export"} $noun", { format ->
            bulkFormat = null
            if (mode == "share") shareNotes(app, context, pickedIds, format) else exportNotes(pickedIds, format)
            selected = null
        }) { bulkFormat = null }
    }
    if (bulkMoving) NotebookPicker("Select Notebook", notebooks, { false }, { target ->
        bulkMoving = false
        val ids = pickedIds
        app.scope.launch { ids.forEach { app.moveNote(it, target) } }
        selected = null
    }, { bulkMoving = false }, onCreate = { bulkMoving = false; bulkNaming = true })
    if (bulkNaming) NameDialog("Create Notebook", "", "Create") { name ->
        bulkNaming = false
        if (name != null) {
            val ids = pickedIds
            app.scope.launch { app.createNotebook(name).let { nb -> ids.forEach { app.moveNote(it, nb) } } }
            selected = null
        }
    }
    if (bulkTags && picked.isNotEmpty()) {
        val common = picked[0].tagList.filter { t -> picked.all { t in it.tagList } }
        TagPicker(common, remember(all) { allTagPaths(all.map { it.tagList }) }, { sel ->
            bulkTags = false
            val ids = pickedIds
            val add = sel - common.toSet()
            val remove = common - sel.toSet()
            app.scope.launch { ids.forEach { id -> app.editTags(id) { tags -> (tags - remove.toSet() + add).distinct() } } }
            selected = null
        }) { bulkTags = false }
    }
    if (bulkColor) {
        val ids = pickedIds
        val common = picked.map { it.facts.color }.distinct().singleOrNull().orEmpty()
        ColorPicker(common, { color ->
            app.scope.launch { ids.forEach { id -> app.updateNote(id) { j, _ -> j.put("color", color ?: JSONObject.NULL) } } }
        }) { bulkColor = false; selected = null }
    }
    if (creating) NameDialog("New notebook", "", "Create") { name ->
        creating = false
        if (name != null) scope.launch { onView("nb:" + app.createNotebook(name)) }
    }
    naming?.let { nb ->
        NameDialog("Rename notebook", nb.name, "Rename") { name ->
            naming = null
            if (name != null) app.scope.launch { app.renameNotebook(nb.id, name) }
        }
    }
    if (tag != null && renamingTag) NameDialog("Rename tag", tag, "Rename") { name ->
        renamingTag = false
        // Same as the web: a slash nests, and everything below the tag moves with it.
        val to = name?.let(::normalizeTag).orEmpty()
        if (to.isNotEmpty() && to != tag) {
            onView("tag:$to")
            app.scope.launch { app.retag(tag, to) }
        }
    }
    if (tag != null && deletingTag) {
        val count = notes.size
        AlertDialog(
            onDismissRequest = { deletingTag = false },
            title = { Text("Delete #$tag?") },
            text = { Text("The tag and anything nested under it come off $count ${if (count == 1) "note" else "notes"}. The notes stay.") },
            confirmButton = {
                TextButton(onClick = { deletingTag = false; onView("all"); app.scope.launch { app.retag(tag, "") } }) {
                    Text("Delete tag", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deletingTag = false }) { Text("Cancel") } },
        )
    }
    deleting?.let { nb ->
        val count = all.count { it.notebookId == nb.id }
        var trash by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${nb.name.ifBlank { "Untitled" }}\"?") },
            text = {
                if (count == 0) Text("The notebook is empty.")
                else Column {
                    Text(if (trash) "Its $count ${if (count == 1) "note goes" else "notes go"} to the Trash." else "Its $count ${if (count == 1) "note stays" else "notes stay"}, outside any notebook.")
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(trash, role = Role.Checkbox) { trash = it }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(trash, null)
                        Text("Also move its notes to Trash", Modifier.padding(start = 8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { deleting = null; onView("all"); app.scope.launch { app.deleteNotebook(nb.id, trash) } }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private val PILL_ROOM = 112.dp
// The + button and its margins, so the last note scrolls clear of it.
private val FAB_ROOM = 88.dp

@Composable
fun BoxScope.Tick(on: Boolean) {
    val motion = MaterialTheme.motionScheme
    val c = MaterialTheme.colorScheme
    val morph = animateFloatAsState(if (on) 1f else 0f, motion.fastSpatialSpec(), label = "tickShape")
    val fill = animateColorAsState(if (on) c.primary else c.surface, motion.fastEffectsSpec(), label = "tickFill")
    val edge = animateColorAsState(if (on) c.primary else c.outline, motion.fastEffectsSpec(), label = "tickEdge")
    // Read in the draw phase, so the morph redraws without recomposing.
    Box(
        Modifier.align(Alignment.TopEnd).padding(12.dp).size(22.dp).drawBehind {
            drawMorph(TickMorph, morph.value, fill.value)
            drawMorph(TickMorph, morph.value, edge.value, Stroke(1.5.dp.toPx()))
        },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(on, enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Icon(painterResource(R.drawable.ic_check), "Selected", Modifier.size(15.dp), tint = c.onPrimary)
        }
    }
}

/** `icon` null is the three dots. Squeezes its corners while pressed. */
@Composable
fun androidx.compose.foundation.layout.RowScope.PillAction(label: String, icon: Int, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 10.dp else 20.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "pillCorner")
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(corner)).clickable(press, ripple(), enabled = enabled, onClick = onClick).alpha(if (enabled) 1f else .38f).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize))
    }
}

/** One color per ancestor, outermost first; a parent without a color gets `neutral`. */
private fun railColors(note: NoteRow, depth: Int, byId: Map<String, NoteRow>, colors: Map<String, String>, dark: Boolean, neutral: Color): List<Color> {
    val out = ArrayList<Color>(depth)
    var up = note.parentId?.let(byId::get)
    repeat(depth) {
        out += up?.let { noteColor(colors[it.id], dark) } ?: neutral
        up = up?.parentId?.let(byId::get)
    }
    return out.asReversed()
}

/** Sits at the end of the title line, so every title starts on the same edge. */
@Composable
private fun BoxScope.SubNotesToggle(open: Boolean, selecting: Boolean, nudge: Dp, onToggle: () -> Unit) =
    IconButton(onToggle, Modifier.align(Alignment.TopEnd).padding(end = if (selecting) 32.dp else 0.dp).offset(y = nudge)) {
        Icon(painterResource(R.drawable.ic_chevron_down), if (open) "Hide sub-notes" else "Show sub-notes", Modifier.size(22.dp).turned(open))
    }

@Composable
private fun NoteTitle(note: NoteRow, hasKids: Boolean, selecting: Boolean, style: TextStyle, colored: Boolean, maxLines: Int = 1) = OnNoteColor(colored) {
    // Only the title makes room for the toggle and tick beside it; the preview below keeps the full width.
    Row(Modifier.padding(end = (if (hasKids) 36.dp else 0.dp) + (if (selecting) 28.dp else 0.dp)), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // On cards the icons keep to the right edge, on the first line of a title that wraps.
        val mark = Modifier.size(14.dp).alignBy { it.measuredHeight * 6 / 7 }
        Text(note.title.ifBlank { "Untitled" }, Modifier.weight(1f, fill = maxLines > 1).alignByBaseline(), style = style, fontWeight = FontWeight.SemiBold, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        if (note.pinned) Icon(painterResource(R.drawable.ic_pin), "Pinned", mark, tint = MaterialTheme.colorScheme.primary)
        if (note.isLocked) Icon(painterResource(R.drawable.ic_lock), "Locked", mark, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDone: (String?) -> Unit) {
    var name by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
        confirmButton = { TextButton(enabled = name.text.isNotBlank(), onClick = { onDone(name.text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
    )
}

/** Which notes a view lists, by the same rules as ListColumn.tsx: archived notes and daily notes stay out of All. */
fun listFor(view: String, notes: List<NoteRow>, today: String = dateKey()): List<NoteRow> {
    val shelved = notes.filter { it.archivedAt == null }
    return when {
        // Daily notes with something in them, plus today's; archived ones too, as on the web.
        view == "daily" -> notes.filter { it.kind == "daily" && (it.text.isNotBlank() || it.date == today) }.sortedByDescending { it.date }
        view == "pinned" -> shelved.filter { it.pinned }
        view == "archive" -> notes.filter { it.archivedAt != null }
        view.startsWith("nb:") -> shelved.filter { it.notebookId == view.removePrefix("nb:") }
        view.startsWith("tag:") -> shelved.filter { noteHasTag(it.tagList, view.removePrefix("tag:")) }
        else -> shelved.filter { it.kind == "note" }
    }
}

/** Dims the screen under an open + menu; a tap on it closes the menu. */
@Composable
fun FabScrim(open: Boolean, onClose: () -> Unit) = AnimatedVisibility(open, enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()), exit = fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec())) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .4f)).clickable(interactionSource = null, indication = null, onClick = onClose))
}

/** A + button that morphs into a round × and unfolds [actions] above it. */
@Composable
fun MorphFab(open: Boolean, onOpen: (Boolean) -> Unit, modifier: Modifier = Modifier, actions: @Composable FloatingActionButtonMenuScope.() -> Unit) =
    FloatingActionButtonMenu(open, button = {
        ToggleFloatingActionButton(open, onOpen, modifier.semantics { stateDescription = if (open) "Expanded" else "Collapsed" }) {
            Icon(painterResource(R.drawable.ic_plus), "Add", Modifier.graphicsLayer { rotationZ = 135f * checkedProgress }.animateIcon({ checkedProgress }))
        }
    }, content = actions)

/** One action of the expanded + button. */
@Composable
fun FloatingActionButtonMenuScope.FabAction(label: String, icon: Int, onClick: () -> Unit) =
    FloatingActionButtonMenuItem(onClick, text = { Text(label) }, icon = { Icon(painterResource(icon), null, Modifier.size(20.dp)) })

@Composable
private fun ListPartsSample() = Surface {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            val wide = Modifier.size(48.dp, 40.dp)
            FilledTonalIconButton(onClick = {}, connectedShapes(0, 3), wide) { Icon(painterResource(R.drawable.ic_search), "Search") }
            FilledTonalIconToggleButton(true, {}, connectedToggleShapes(1, 3), wide) { Icon(painterResource(R.drawable.ic_layout_grid), "Grid view", Modifier.size(22.dp)) }
            FilledTonalIconButton(onClick = {}, connectedShapes(2, 3), wide) { Icon(painterResource(R.drawable.ic_ellipsis_vertical), "More") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(48.dp)) { Tick(false) }
            Box(Modifier.size(48.dp)) { Tick(true) }
        }
        Row(Modifier.fillMaxWidth()) {
            PillAction("Move", R.drawable.ic_folder_input, true) {}
            PillAction("Pin", R.drawable.ic_pin, false) {}
            PillAction("More", R.drawable.ic_ellipsis_vertical, true) {}
        }
        Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.BottomEnd) {
            MorphFab(true, {}) {
                FabAction("New note", R.drawable.ic_square_pen) {}
                FabAction("Add reminder", R.drawable.ic_bell) {}
            }
        }
    }
}

@Preview(name = "List parts light")
@Composable
private fun ListPartsLight() = SheafTheme(dark = false) { ListPartsSample() }

@Preview(name = "List parts dark")
@Composable
private fun ListPartsDark() = SheafTheme(dark = true) { ListPartsSample() }

@Preview(name = "List parts dynamic", wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE)
@Composable
private fun ListPartsDynamic() = SheafTheme(dark = false, wallpaper = true) { ListPartsSample() }

/** A down chevron that turns to point along the line when [open] is false, on the theme's spring. */
@Composable
private fun Modifier.turned(open: Boolean): Modifier {
    val shut = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 90f else -90f
    val turn = animateFloatAsState(if (open) 0f else shut, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "turn")
    return graphicsLayer { rotationZ = turn.value }
}
