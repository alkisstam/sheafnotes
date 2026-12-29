package io.cleannotes.app

import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.ui.semantics.heading
import androidx.compose.material3.HorizontalDivider
import java.time.format.FormatStyle
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import androidx.compose.foundation.layout.heightIn
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.input.ImeAction
import org.json.JSONObject
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalLayoutApi::class)
@Composable
/** `pdf` is the web's PdfTarget as JSON text: {fileId, page?, query?}. */
fun NoteScreen(
    app: App, id: String, live: List<NoteRow>, tag: String?, pdf: String?, peekBack: Boolean, onClose: () -> Unit, onOpenTag: (String) -> Unit, onOpenNote: (String) -> Unit, onFollowLink: (String) -> Unit,
    onRemindNote: (String) -> Unit, onRemindTask: (noteId: String, taskId: String) -> Unit,
    /** Set when a new note opens beside this one, which then stays. */
    onNewNote: ((String) -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    side: Boolean = false,
) {
    val allTags = remember(live) { allTagPaths(live.map { it.tagList }) }
    // Read up front so the first frame already has the note's color.
    val first = remember(id) { runBlocking { app.db.dao().note(id).first() } }
    val note by remember(id) { app.db.dao().note(id) }.collectAsStateWithLifecycle(first)
    val notebooks by remember { app.db.dao().liveNotebooks() }.collectAsStateWithLifecycle(emptyList())
    val view = remember(id) { NoteViewState() }
    val unlocked by app.lock.unlocked.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    // Queued behind the page's last save, so an empty check sees what was typed.
    val discard = { app.enqueue { app.discardIfEmpty(id) } }
    // A focused WebView leaving during the note's exit transition re-enters Compose measure and crashes ("layout state is not idle").
    val back = { if (view.imageOpen) view.closeViewer() else if (view.pdfOpen) view.closePdf() else { view.web?.clearFocus(); view.flush { discard(); onClose() } } }
    val viewing = view.pdfOpen || view.imageOpen
    val context = LocalContext.current
    val dark = LocalDark.current
    val bg = remember(note?.raw, dark) { note?.let { noteColor(it.facts.color, dark) } }
    view.onOpenNote = { target ->
        if (live.any { it.id == target }) view.flush { onFollowLink(target) }
        else Toast.makeText(context, "That note was deleted", Toast.LENGTH_SHORT).show()
    }
    view.dating?.let { (due, remind, task) ->
        // A reminder on a to-do is set on the reminder page; a day alone only puts it in To-dos.
        DueDialog(due, remind, view::setDue, { view.dating = null }, onAddReminder = task.ifEmpty { null }?.let { t ->
            { day: String? -> if (day != null && day != due) view.setDue(day, remind) else view.dating = null; view.flush { onRemindTask(id, t) } }
        })
    }
    // Saving pending keystrokes first keeps the editor from adopting a copy older than what it shows.
    if (view.tagging) note?.let { n ->
        TagPicker(n.tagList, allTags, { sel -> view.tagging = false; view.flush { app.scope.launch { app.editTags(id) { sel } } } }) { view.tagging = false }
    }
    if (view.linking) NotePicker("Link to note", live.filter { it.id != id }, { t -> view.linkNote(t.id, t.title.ifBlank { "Untitled" }) }, { view.linking = false }, if (view.linked) view::unlinkNote else null)
    if (view.reminding) LaunchedEffect(Unit) {
        view.reminding = false
        view.flush { onRemindNote(id) }
    }
    val backGesture = Modifier.predictiveBack(peek = peekBack && !viewing) { back() }
    BackHandler(adding) { adding = false }
    // Pending keystrokes are saved and sent when the app goes to the background.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { view.flush { app.sync.runInBackground() } }
    Box(Modifier.noteBounds(LocalOpenFrom.current.value.takeIf { it.startsWith("$id|") }, 0.dp).then(backGesture).fillMaxSize()) {
        Scaffold(
            containerColor = bg ?: MaterialTheme.colorScheme.background,
            snackbarHost = { snackbar?.let { SnackbarHost(it, Modifier.imePadding()) } },
            topBar = {
                // The PDF viewer has its own toolbar, and an image fills the screen; back still closes them.
                if (!viewing) TopAppBar(
                    colors = if (bg != null) TopAppBarDefaults.topAppBarColors(containerColor = bg, actionIconContentColor = MaterialTheme.colorScheme.onSurface) else TopAppBarDefaults.topAppBarColors(),
                    title = {
                        // Daily notes step to the day before or after, creating it if needed, as on the web.
                        val date = note?.date?.takeIf { note?.kind == "daily" }
                        if (date != null) {
                            val go = { days: Long ->
                                view.flush { app.scope.launch { app.dailyNote(addDays(date, days)).let { withContext(Dispatchers.Main) { onOpenNote(it) } } } }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { go(-1) }, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_chevron_left), "Previous day") }
                                IconButton(onClick = { go(1) }, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_chevron_right), "Next day") }
                            }
                        } else note?.let { n ->
                            // Where the note lives: the note it is under, which opens, or else its notebook.
                            val parent = live.find { it.id == n.parentId }
                            val place = parent?.title?.ifBlank { "Untitled" } ?: notebooks.find { it.id == n.notebookId }?.name?.ifBlank { "Untitled" }
                            if (place != null) Row(
                                Modifier.clip(CircleShape).then(if (parent != null) Modifier.clickable { view.onOpenNote?.invoke(parent.id) } else Modifier).heightIn(min = 48.dp).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val color = MaterialTheme.colorScheme.onSurfaceVariant
                                Icon(painterResource(if (parent != null) R.drawable.ic_corner_left_up else R.drawable.ic_book_open), if (parent != null) "Open parent note" else "Notebook", Modifier.size(16.dp), tint = color)
                                Text(place, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    },
                    navigationIcon = { IconButton(onClick = back, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_arrow_left), "Back") } },
                    actions = {
                        IconButton(onClick = view::undo, enabled = view.canUndo, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_undo), "Undo", Modifier.size(22.dp)) }
                        IconButton(onClick = view::redo, enabled = view.canRedo, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_redo), "Redo", Modifier.size(22.dp)) }
                        IconButton(onClick = { menu = true }, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_ellipsis_vertical), "More") }
                        note?.let { n -> NoteMenu(app, n, live, menu, { menu = false }, view::flush, onClose, onRemindNote, onLinkNote = view::startLink, onExport = view::export, onShare = { f -> view.flush { shareNotes(app, context, listOf(id), f) } }) }
                    },
                )
            },
        ) { pad ->
            note?.let { n ->
                Column(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize().imePadding()) {
                    val openable = remember(n.raw, unlocked) { app.lock.isOpenable(n) }
                    if (!openable) LockedPanel(app, Modifier.weight(1f))
                    else NoteView(app, n, view, pdf, remember(live, id) { linkedReminder(live, id)?.facts?.remindAt?.toString() }, Modifier.weight(1f).fillMaxWidth(), side)
                }
            }
        }
        // Outside the Scaffold, so the dim behind an open + menu covers the top bar too.
        FabScrim(adding) { adding = false }
        val lift by animateDpAsState(if (snackbar?.currentSnackbarData != null) 64.dp else 0.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "snackbarLift")
        // With a physical keyboard the formatting bar and this show together, so it moves up.
        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = if (hasKeyboard()) 56.dp else 0.dp).padding(16.dp).offset { IntOffset(0, -lift.roundToPx()) }) {
            // Out of the way while typing, and over the PDF viewer or an open image.
            if (!viewing && !WindowInsets.isImeVisible) MorphFab(adding, { adding = it }) {
                // A sub-note keeps this note, so only leaving for a sibling may discard it.
                val open = { leaving: Boolean, make: suspend () -> String? ->
                    adding = false
                    view.flush {
                        if (leaving && onNewNote == null) discard()
                        app.scope.launch { make()?.let { withContext(Dispatchers.Main) { (onNewNote ?: onOpenNote)(it) } } }
                    }
                }
                FabAction("New note", R.drawable.ic_square_pen) { open(true) { app.newNote(note?.notebookId, tag) } }
                FabAction("New sub-note", R.drawable.ic_file_plus) { open(false) { app.newSubNote(id, tag) } }
                FabAction("Add image", R.drawable.ic_image) { adding = false; view.pick("image") }
                FabAction("Add PDF", R.drawable.ic_file_text) { adding = false; view.pick("pdf") }
            }
        }
    }
}

/** The note's ⋮ menu, also opened by a long press in the list. `before` runs first, to save pending keystrokes. */
@Composable
fun NoteMenu(
    app: App, note: NoteRow, live: List<NoteRow>, expanded: Boolean, onDismiss: () -> Unit, before: (() -> Unit) -> Unit, onTrashed: () -> Unit, onRemind: (String) -> Unit,
    centered: Boolean = false,
    onLinkNote: (() -> Unit)? = null,
    onExport: ((String) -> Unit)? = null,
    onShare: ((String) -> Unit)? = null,
    onSelect: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val id = note.id
    var nesting by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var coloring by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    // A lock action waiting on the password dialog.
    var unlocking by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    val notebooks by remember { app.db.dao().liveNotebooks() }.collectAsStateWithLifecycle(emptyList())
    val act = { block: suspend () -> Unit -> onDismiss(); before { app.scope.launch { block() } } }
    val items: @Composable () -> Unit = {
        if (onSelect != null) MenuItem("Select", { onDismiss(); onSelect() }, R.drawable.ic_square_check)
        // Same toggles as the web's note menu; daily notes cannot be pinned, archived or moved there either.
        val daily = note.kind == "daily"
        if (!daily) MenuItem(if (note.pinned) "Unpin" else "Pin to top", {
            act { app.updateNote(id) { j, _ -> j.put("pinned", !note.pinned) } }
        }, if (note.pinned) R.drawable.ic_pin_off else R.drawable.ic_pin)
        if (!daily) MenuItem(if (note.archivedAt != null) "Unarchive" else "Archive", {
            act { app.updateNote(id) { j, now -> j.put("archivedAt", if (note.archivedAt != null) JSONObject.NULL else now) } }
        }, if (note.archivedAt != null) R.drawable.ic_archive_restore else R.drawable.ic_archive)
        if (onSelect != null || !daily) HorizontalDivider()
        if (onLinkNote != null) MenuItem("Link to note", { onDismiss(); onLinkNote() }, R.drawable.ic_file_symlink)
        if (!daily) MenuItem("Move into note…", { onDismiss(); nesting = true }, R.drawable.ic_file_input)
        if (note.parentId != null) {
            MenuItem("Move to top level", {
                act { app.updateNote(id) { j, _ -> j.put("parentId", JSONObject.NULL) } }
            }, R.drawable.ic_corner_left_up)
        }
        if (!daily) MenuItem("Move to notebook", { onDismiss(); moving = true }, R.drawable.ic_folder_input)
        MenuItem("Background color", { onDismiss(); coloring = true }, R.drawable.ic_palette)
        MenuItem(if (linkedReminder(live, id) != null) "Edit reminder" else "Add reminder", { onDismiss(); before { onRemind(id) } }, R.drawable.ic_bell)
        HorizontalDivider()
        if (onShare != null) MenuItem("Share", { onDismiss(); sharing = true }, R.drawable.ic_share_2)
        if (onExport != null) MenuItem("Export", { onDismiss(); exporting = true }, R.drawable.ic_download)
        if (note.kind == "note") {
            val locked = note.isLocked
            MenuItem(if (locked) "Remove lock" else "Lock note", {
                onDismiss()
                val run: suspend () -> Unit = {
                    try {
                        if (locked) app.lock.removeLock(id) else app.lock.lockNote(id)
                        app.said.emit(if (locked) "Lock removed" else "Note locked")
                    } catch (e: Exception) {
                        app.said.emit(e.message ?: "That did not work.")
                    }
                }
                val ready = if (locked) app.lock.isOpenable(note) else app.lock.canLock()
                before { if (ready) app.scope.launch { run() } else unlocking = run }
            }, if (locked) R.drawable.ic_lock_open else R.drawable.ic_lock)
        }
        HorizontalDivider()
        MenuItem("Move to Trash", {
            onDismiss()
            before { app.scope.launch { app.trashNote(id); app.trashed.emit(listOf(id)) }; onTrashed() }
        }, R.drawable.ic_trash)
    }
    // A long press in the list opens it in the middle of the screen; the note page's ⋮ drops it from the corner.
    if (centered) {
        if (expanded) Dialog(onDismiss) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.background) {
                Column(Modifier.width(280.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    Text(
                        note.title.ifBlank { note.date?.let(::longDate) ?: "Untitled" }, Modifier.padding(24.dp, 12.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    items()
                }
            }
        }
    } else Menu(expanded, onDismiss) {
        items()
        val at = { ms: Long -> Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()) }
        Text(
            listOfNotNull(
                "Created ${at(note.facts.createdAt).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}",
                // The welcome note carries a fixed edit time from before it was made.
                if (note.updatedAt >= note.facts.createdAt) "Last edited ${at(note.updatedAt).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))}" else null,
            ).joinToString("\n"),
            Modifier.padding(24.dp, 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    unlocking?.let { job ->
        UnlockDialog(app) { ok ->
            unlocking = null
            if (ok) app.scope.launch { job() }
        }
    }
    if (coloring) ColorPicker(note.facts.color, { color ->
        before { app.scope.launch { app.updateNote(id) { j, _ -> j.put("color", color ?: JSONObject.NULL) } } }
    }) { coloring = false }
    if (exporting && onExport != null) FormatDialog("Export note", { exporting = false; onExport(it) }) { exporting = false }
    if (sharing && onShare != null) FormatDialog("Share note", { sharing = false; onShare(it) }) { sharing = false }
    if (nesting) {
        // The note itself and its own sub-notes cannot hold it; nestNote() also refuses them.
        val inside = mutableSetOf(id)
        var grew = true
        while (grew) grew = live.filter { it.parentId in inside }.map { it.id }.any { inside.add(it) }
        val targets = live.filter { it.archivedAt == null && it.id !in inside }
        NotePicker("Move into note", targets, { t ->
            nesting = false
            before {
                app.scope.launch {
                    if (!app.nestNote(id, t.id)) withContext(Dispatchers.Main) {
                        Toast.makeText(context, "A note cannot go inside its own sub-note", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }, { nesting = false })
    }
    if (moving) {
        NotebookPicker("Move to notebook", notebooks, { note.notebookId == it?.id }, { target -> moving = false; before { app.scope.launch { app.moveNote(id, target) } } }, { moving = false })
    }
}

@Composable
fun FormatDialog(title: String, onPick: (String) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column {
            listOf("pdf" to "PDF", "txt" to "Text", "json" to "JSON", "html" to "HTML").forEach { (format, label) ->
                Text(label, Modifier.fillMaxWidth().clickable { onPick(format) }.padding(vertical = 12.dp))
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

/** `onCreate` adds a last row for making a new notebook. */
@Composable
fun NotebookPicker(title: String, notebooks: List<NotebookRow>, selected: (NotebookRow?) -> Boolean, onPick: (String?) -> Unit, onDismiss: () -> Unit, onCreate: (() -> Unit)? = null) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            (listOf<NotebookRow?>(null) + notebooks).forEach { nb ->
                Row(Modifier.fillMaxWidth().clickable { onPick(nb?.id) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected(nb), onClick = { onPick(nb?.id) })
                    Text(nb?.name?.ifBlank { "Untitled" } ?: "No notebook")
                }
            }
            if (onCreate != null) Row(Modifier.fillMaxWidth().clickable(onClick = onCreate).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_plus), null, Modifier.padding(horizontal = 12.dp).size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Create Notebook", color = MaterialTheme.colorScheme.primary)
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

/** Three rows of presets, each scrolling sideways. A tap applies at once, so the dialog stays open to try others. */
@Composable
fun ColorPicker(initial: String, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf<String?>(initial) }
    val dark = LocalDark.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Background color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                NotePalettes.forEach { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(p.label, style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(2.dp)) {
                            items(NoteHues, key = { it.id }) { h ->
                                val color = "${p.id}-${h.id}"
                                val on = color == current
                                Box(
                                    Modifier.size(42.dp).clip(CircleShape).background(noteColor(color, dark)!!)
                                        .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
                                        .clickable { current = color; onPick(color) }
                                        .semantics { contentDescription = "${p.label} ${h.label}"; selected = on },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = { TextButton(onClick = { current = null; onPick(null) }, enabled = noteColor(current, dark) != null) { Text("No color") } },
    )
}

/** A list of notes by title to pick one from, with a search field behind the icon at the top right. */
@Composable
fun NotePicker(title: String, notes: List<NoteRow>, onPick: (NoteRow) -> Unit, onDismiss: () -> Unit, onUnlink: (() -> Unit)? = null) {
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val q = foldQuery(query)
    val shown = notes.filter { q.isEmpty() || fold(it.title.ifBlank { "Untitled" }).first.contains(q) }
        .sortedBy { it.title.ifBlank { "Untitled" }.lowercase() }
    LaunchedEffect(searching) { if (searching) focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f))
                IconButton(onClick = { searching = !searching; query = "" }) {
                    Icon(painterResource(if (searching) R.drawable.ic_x else R.drawable.ic_search), if (searching) "Close search" else "Search notes")
                }
            }
        },
        text = {
            Column {
                if (searching) OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus).padding(bottom = 8.dp),
                    singleLine = true, placeholder = { Text("Search notes") },
                )
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (shown.isEmpty()) Text(if (notes.isEmpty()) "There is no other note." else "No matching note")
                    shown.forEach { t ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(t) }.padding(vertical = 10.dp)) {
                            Text(t.title.ifBlank { "Untitled" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // Tells untitled notes apart.
                            if (t.text.isNotBlank()) Text(
                                t.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        dismissButton = onUnlink?.let { { TextButton(onClick = it) { Text("Remove link") } } },
    )
}

/** The note's tags as pills to toggle, with a field below to create one; nothing changes until Save. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPicker(tags: List<String>, allTags: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(tags.toSet()) }
    var created by remember { mutableStateOf(emptySet<String>()) }
    var value by remember { mutableStateOf("") }
    val norm = normalizeTag(value)
    val shown = (allTags + tags + created).distinct().sorted()
    val add = {
        if (norm.isNotEmpty()) {
            created += norm
            selected += norm
        }
        value = ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags") },
        text = {
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (shown.isEmpty()) Text("No tags yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shown.forEach { t ->
                            val on = t in selected
                            FilterChip(
                                selected = on,
                                onClick = { selected = if (on) selected - t else selected + t },
                                label = { Text(t) },
                                shape = CircleShape,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value, { value = it }, Modifier.fillMaxWidth().padding(top = 12.dp),
                    singleLine = true,
                    placeholder = { Text("Create new tag") },
                    trailingIcon = if (norm.isNotEmpty()) {
                        { IconButton(onClick = add) { Icon(painterResource(R.drawable.ic_plus), "Create tag", Modifier.size(20.dp)) } }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(selected.toList()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
