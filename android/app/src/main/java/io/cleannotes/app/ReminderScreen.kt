package io.cleannotes.app

import androidx.compose.material3.Button
import android.widget.Toast
import android.content.Context
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import kotlin.math.roundToInt
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TimeInput
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.fadeOut

import androidx.compose.animation.fadeIn

import androidx.compose.animation.shrinkVertically

import androidx.compose.animation.expandVertically

import android.text.format.DateFormat
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.IconToggleButtonShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

private data class Todo(val id: String, val text: String, val done: Boolean)

val REPEATS = listOf(null to "Don't repeat", "daily" to "Daily", "weekly" to "Weekly", "monthly" to "Monthly", "yearly" to "Yearly")

/**
 * Adds or edits a reminder note (kind "reminder"): title, attached note, to-dos, date, time and repeat. [id] null makes a new one,
 * attached to [attach] if given. With [task] (note id to to-do id) it edits that to-do's own text, date and time instead.
 */
@Composable
fun ReminderScreen(
    app: App, id: String?, attach: String?, task: Pair<String, String>?, onClose: () -> Unit, onTrashed: () -> Unit, onOpenNote: (String) -> Unit,
    // A new reminder's time ("YYYY-MM-DDTHH:MM") and title, from Today's calendar.
    at: String? = null, title: String? = null,
    /** Kept true while the form holds changes that closing it would drop. */
    unsaved: MutableState<Boolean>,
) {
    // An existing reminder opens to view; Edit switches to the form, and Cancel goes back with the changes dropped.
    val existing = remember {
        id != null || task?.let { (noteId, taskId) ->
            runBlocking { app.db.dao().noteOnce(noteId) }?.let { row -> extractTasks(noteId, row.title, JSONObject(row.raw).getJSONObject("content")).find { it.id == taskId }?.remind }
        } != null
    }
    var editing by rememberSaveable { mutableStateOf(!existing) }
    var rev by rememberSaveable { mutableIntStateOf(0) }
    key(rev) {
        ReminderForm(app, id, attach, task, onClose, onTrashed, onOpenNote, editing, if (existing) { on, drop -> editing = on; if (drop) rev++ } else null, at, title, unsaved)
    }
}

@Composable
private fun ReminderForm(
    app: App, id: String?, attach: String?, task: Pair<String, String>?, onClose: () -> Unit, onTrashed: () -> Unit, onOpenNote: (String) -> Unit,
    editing: Boolean, onEdit: ((on: Boolean, drop: Boolean) -> Unit)?, startAt: String?, given: String?, unsaved: MutableState<Boolean>,
) {
    val ro = !editing
    val ctx = LocalContext.current
    val note = remember(id) { id?.let { runBlocking { app.db.dao().noteOnce(it) } }?.let { JSONObject(it.raw) } }
    val todo = remember(task) {
        task?.let { (noteId, taskId) ->
            runBlocking { app.db.dao().noteOnce(noteId) }?.let { row -> extractTasks(noteId, row.title, JSONObject(row.raw).getJSONObject("content")).find { it.id == taskId } }
        }
    }
    // The to-do was deleted meanwhile.
    if (task != null && todo == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    var ref by rememberSaveable { mutableStateOf(task?.first ?: note?.let(::noteRef) ?: attach) }
    val refRow = remember(ref) { ref?.let { runBlocking { app.db.dao().noteOnce(it) } }?.takeIf { it.trashedAt == null } }
    val nextHour = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0).plusHours(1)
    val start = remember(id) {
        note?.let(::noteRemindAt)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?: todo?.let(::taskAt)
            ?: todo?.due?.let { runCatching { java.time.LocalDate.parse(it).atTime(nextHour.toLocalTime()) }.getOrNull() }
            ?: startAt?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?: nextHour
    }
    // Only to-do lists at the top of the document are edited here; anything else in it is kept as it is.
    val content = remember(id) { note?.getJSONObject("content") ?: JSONObject().put("type", "doc").put("content", JSONArray()) }
    val blocks = remember(id) { content.optJSONArray("content")?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty() }
    var title by rememberSaveable { mutableStateOf(note?.optString("title") ?: todo?.text ?: refRow?.title ?: given.orEmpty()) }
    var favorite by rememberSaveable { mutableStateOf(note?.optBoolean("favorite") ?: false) }
    var repeat by rememberSaveable { mutableStateOf(note?.let(::noteRepeat)) }
    val images = remember(id) { mutableStateListOf<String>().apply { addAll(topImages(content)) } }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        app.scope.launch { uris.forEach { u -> importImage(app, u)?.let { withContext(Dispatchers.Main) { images += it } } } }
    }
    val todos = remember(id) {
        val lists = JSONObject().put("type", "doc").put("content", JSONArray(blocks.filter { it.optString("type") == "taskList" }))
        mutableStateListOf<Todo>().apply { addAll(extractTasks("", "", lists).map { Todo(it.id, it.text, it.done) }) }
    }
    var focusTodo by remember { mutableStateOf<String?>(null) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val date = rememberDatePickerState(initialSelectedDateMillis = keyToMillis(start.toLocalDate().toString()))
    var hour by rememberSaveable { mutableIntStateOf(start.hour) }
    var minute by rememberSaveable { mutableIntStateOf(start.minute) }
    val day = date.selectedDateMillis?.let(::millisToKey) ?: dateKey()
    val allowReminders = rememberReminderPermission()
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (id == null && task == null && attach == null) titleFocus.requestFocus() }
    val addTodo = {
        val t = Todo(UUID.randomUUID().toString(), "", false)
        todos += t
        focusTodo = t.id
    }

    val was = remember(id) { note?.let(::noteRemindAt) ?: todo?.let(::taskAt)?.toString() }
    val wasDone = remember(id) { note?.let(::noteDone) ?: todo?.done ?: false }
    val chosen = java.time.LocalDate.parse(day).atTime(hour, minute)
    // A completed reminder keeps its old time without a warning.
    val kept = wasDone && chosen.toString() == was
    val past = isPast(chosen) && !kept
    val save = save@{
        open = null
        // Only times still to come get an alarm, so a repeating one starts at its next time.
        val rings = repeat?.takeIf { isPast(chosen) && !kept }?.let { nextRepeat(chosen, it, LocalDateTime.now()) } ?: chosen
        val at = rings.toString()
        if (at != was) confirmReminder(ctx, rings)
        if (task != null && todo != null) {
            val name = title.trim()
            app.scope.launch {
                app.updateNote(task.first, contentChanged = true) { n, _ ->
                    var c = patchTask(n.getJSONObject("content"), task.second, mapOf("due" to day, "remind" to "%02d:%02d".format(hour, minute)))
                    if (name != todo.text) c = renameTask(c, task.second, name)
                    n.put("content", c).put("text", docText(c))
                }
            }
            if (onEdit != null) onEdit(false, false) else onClose()
            return@save
        }
        var doc = JSONObject().put("type", "doc").put("content", JSONArray(blocks.filter { it.optString("type") !in listOf("taskList", "noteImage") }))
        todos.filter { it.text.isNotBlank() }.forEach { t ->
            doc = appendTask(doc, t.id, t.text.trim(), null)
            if (t.done) doc = patchTask(doc, t.id, mapOf("checked" to true))
        }
        images.forEach { img ->
            doc.getJSONArray("content").put(JSONObject().put("type", "noteImage").put("attrs", JSONObject().put("imageId", img).put("alt", "").put("width", 100)))
        }
        if (doc.getJSONArray("content").length() == 0) doc.put("content", JSONArray().put(JSONObject().put("type", "paragraph")))
        val fav = favorite
        val rep = repeat
        val name = title.trim()
        val attached = ref
        app.scope.launch {
            if (id == null) {
                val now = System.currentTimeMillis()
                app.saveNote(
                    JSONObject()
                        .put("id", UUID.randomUUID().toString())
                        .put("title", name)
                        .put("content", doc)
                        .put("text", docText(doc))
                        .put("notebookId", JSONObject.NULL)
                        .put("tags", JSONArray())
                        .put("kind", "reminder")
                        .put("pinned", false)
                        .put("createdAt", now)
                        .put("updatedAt", now)
                        .put("trashedAt", JSONObject.NULL)
                        .put("remindAt", at)
                        .put("repeat", rep ?: JSONObject.NULL)
                        .put("favorite", fav)
                        .put("doneAt", JSONObject.NULL)
                        .put("noteRef", attached ?: JSONObject.NULL),
                )
            } else app.updateNote(id, contentChanged = true) { n, _ ->
                // A new time makes a completed reminder active again.
                if (noteRemindAt(n) != at) n.put("doneAt", JSONObject.NULL)
                n.put("title", name).put("content", doc).put("text", docText(doc))
                    .put("remindAt", at).put("repeat", rep ?: JSONObject.NULL).put("favorite", fav).put("noteRef", attached ?: JSONObject.NULL)
            }
        }
        if (onEdit != null) onEdit(false, false) else onClose()
    }
    val cancel = { if (onEdit != null) onEdit(false, true) else onClose() }
    var askDelete by remember { mutableStateOf(false) }
    val entered = listOf(title, favorite, repeat, ref, day, hour, minute, todos.filter { it.text.isNotBlank() }, images.toList()).toString()
    val opened = rememberSaveable(editing) { entered }
    var askDiscard by remember { mutableStateOf(false) }
    val changed = editing && entered != opened
    DisposableEffect(changed) {
        unsaved.value = changed
        onDispose { unsaved.value = false }
    }
    BackHandler(changed) { askDiscard = true }
    if (askDiscard) AlertDialog(
        onDismissRequest = { askDiscard = false },
        title = { Text(if (id == null && task == null) "Discard this reminder?" else "Discard your changes?") },
        confirmButton = { TextButton(onClick = { askDiscard = false; onClose() }) { Text("Discard", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Keep editing") } },
    )

    val clear = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )
    Box(Modifier.noteBounds(LocalOpenFrom.current.value.takeIf { it.startsWith("rem:") }, 0.dp).fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            val canDelete = id != null || task != null && todo?.remind != null
            val count = listOf(ro, canDelete, task == null).count { it }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween, Alignment.End),
            ) { CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                var i = 0
                if (ro) FilledTonalIconButton(onClick = { onEdit?.invoke(true, false) }, connectedShapes(i++, count)) {
                    Icon(painterResource(R.drawable.ic_pencil), "Edit reminder")
                }
                if (canDelete) FilledTonalIconButton(onClick = {
                    if (id != null) { app.scope.launch { app.trashNote(id); app.trashed.emit(listOf(id)) }; onTrashed() } else askDelete = true
                }, connectedShapes(i++, count)) {
                    Icon(painterResource(R.drawable.ic_trash), if (id != null) "Move reminder to Trash" else "Remove reminder")
                }
                // To-dos have no favorite flag of their own.
                if (task == null) FilledTonalIconButton(onClick = {
                    favorite = !favorite
                    val fav = favorite
                    if (ro && id != null) app.scope.launch { app.updateNote(id) { n, _ -> n.put("favorite", fav) } }
                }, connectedShapes(i, count)) {
                    Icon(
                        painterResource(if (favorite) R.drawable.ic_star_filled else R.drawable.ic_star),
                        if (favorite) "Remove from favorites" else "Add to favorites",
                        tint = if (favorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                }
            } }
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(8.dp)) {
                    TextField(
                        title, { title = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp).focusRequester(titleFocus),
                        readOnly = ro,
                        placeholder = { Text("Title") },
                        textStyle = MaterialTheme.typography.titleLarge,
                        colors = clear,
                    )
                    refRow?.let { r ->
                        NoteCard(r, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), onRemove = if (task == null && !ro) ({ ref = null }) else null) { onOpenNote(r.id) }
                    }
                    if (task == null) todos.forEachIndexed { i, t ->
                        val focus = remember(t.id) { FocusRequester() }
                        LaunchedEffect(focusTodo) { if (focusTodo == t.id) { focus.requestFocus(); focusTodo = null } }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoundTick(t.done, if (t.done) "Mark to-do not done" else "Mark to-do done") { if (!ro) todos[i] = t.copy(done = !t.done) }
                            TextField(
                                t.text, { todos[i] = t.copy(text = it.replace("\n", "")) },
                                Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent { e ->
                                    // Backspace in an empty to-do removes it.
                                    (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && t.text.isEmpty()).also { if (it) todos.removeAt(i) }
                                },
                                readOnly = ro,
                                placeholder = { Text("To-do") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { addTodo() }),
                                colors = clear,
                            )
                        }
                    }
                    if (task == null && images.isNotEmpty()) Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        images.forEach { img ->
                            Box {
                                Thumb(app, img, 96.dp)
                                if (!ro) IconButton(onClick = { images -= img }, Modifier.align(Alignment.TopEnd).size(32.dp)) {
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                        Icon(painterResource(R.drawable.ic_x), "Remove image", Modifier.padding(4.dp).size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (task == null && !ro) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Icon(painterResource(R.drawable.ic_image), "Add image")
                        }
                        IconButton(onClick = addTodo) { Icon(painterResource(R.drawable.ic_circle_check), "Add to-do") }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                    Option(R.drawable.ic_calendar_days, dueLabel(day), open == "date", enabled = !ro) { open = if (open == "date") null else "date" }
                    AnimatedVisibility(open == "date", enter = opening(), exit = closing()) {
                        DatePicker(date, title = null, headline = null, showModeToggle = false, colors = DatePickerDefaults.colors(containerColor = Color.Transparent))
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                    Option(R.drawable.ic_clock, LocalTime.of(hour, minute).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)), open == "time", enabled = !ro) {
                        open = if (open == "time") null else "time"
                    }
                    AnimatedVisibility(open == "time", enter = opening(), exit = closing()) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) { WheelTimePicker(hour, minute, DateFormat.is24HourFormat(ctx)) { h, m -> hour = h; minute = m } }
                    }
                    AnimatedVisibility(!ro && past && repeat == null, enter = opening(), exit = closing()) {
                        Row(Modifier.fillMaxWidth().padding(start = 58.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PastTimeWarning(Modifier.weight(1f))
                            TextButton(onClick = {
                                val next = keyToMillis(addDays(dateKey(), 1))
                                date.selectedDateMillis = next
                                date.displayedMonthMillis = next
                            }) { Text("Use tomorrow") }
                        }
                    }
                    if (task == null) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                    if (task == null) Option(R.drawable.ic_repeat, REPEATS.first { it.first == repeat }.second, open == "repeat", dim = repeat == null, enabled = !ro) {
                        open = if (open == "repeat") null else "repeat"
                    }
                    AnimatedVisibility(open == "repeat", enter = opening(), exit = closing()) {
                        Column(Modifier.padding(bottom = 8.dp)) {
                            REPEATS.forEach { (key, label) ->
                                Row(Modifier.fillMaxWidth().clickable { repeat = key; open = null }.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(repeat == key, { repeat = key; open = null })
                                    Text(label)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(112.dp))
        }
        if (!ro) Surface(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).height(48.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = cancel, Modifier.width(96.dp)) { Text("Cancel", fontWeight = FontWeight.SemiBold) }
                Button(onClick = { if (chosen.toString() != was) allowReminders(save) else save() }, Modifier.width(96.dp), enabled = title.isNotBlank()) { Text("Save", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("Remove reminder?") },
        confirmButton = {
            TextButton(onClick = {
                askDelete = false
                if (task != null) app.scope.launch { app.setTaskAttrs(task.first, task.second, mapOf("remind" to null)) }
                onClose()
            }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
    )
}

/** Copies a picked picture into the app as the editor does; its image id, or null when it can't be read. */
private suspend fun importImage(app: App, uri: Uri): String? = withContext(Dispatchers.IO) {
    val id = UUID.randomUUID().toString()
    val tmp = app.incomingFile(id)
    runCatching {
        app.contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.path, o)
        check(o.outWidth > 0) { "Not an image" }
        val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        app.saveAttachment(
            "images",
            JSONObject().put("id", id).put("name", name ?: "image").put("size", tmp.length()).put("width", o.outWidth).put("height", o.outHeight)
                .put("createdAt", System.currentTimeMillis()).put("type", app.contentResolver.getType(uri) ?: o.outMimeType ?: "image/png"),
        )
        id
    }.onFailure { tmp.delete() }.getOrNull()
}

/** A picture from the app's files, decoded no larger than [px] on its short side needs; null until loaded or when it can't be read. */
@Composable
private fun rememberPicture(app: App, id: String, px: Int): ImageBitmap? = produceState<ImageBitmap?>(null, id, px) {
    value = withContext(Dispatchers.IO) {
        val f = File(File(app.filesDir, "blobs"), id)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var sample = 1
        while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= px) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }
}.value

/** A picture as a rounded square [size] wide. Tapping it opens it full screen, unless [onClick] is given. */
@Composable
fun Thumb(app: App, id: String, size: Dp, onClick: (() -> Unit)? = null) {
    val bitmap = rememberPicture(app, id, with(LocalDensity.current) { size.roundToPx() })
    var viewing by rememberSaveable { mutableStateOf(false) }
    Surface(onClick = onClick ?: { viewing = true }, modifier = Modifier.size(size), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        bitmap?.let { Image(it, "Open image", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
    if (viewing) PictureViewer(app, id) { viewing = false }
}

/** A picture over a black screen; pinch to zoom, drag when zoomed, tap or back to close. */
@Composable
private fun PictureViewer(app: App, id: String, onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val screen = LocalWindowInfo.current.containerSize
    val bitmap = rememberPicture(app, id, minOf(screen.width, screen.height))
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoom = rememberTransformableState { z, pan, _ ->
        scale = (scale * z).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan * scale
    }
    Box(Modifier.fillMaxSize().background(Color.Black).transformable(zoom).clickable(interactionSource = null, indication = null, onClick = onClose), contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(it, null, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }, contentScale = ContentScale.Fit)
        }
        IconButton(onClick = onClose, Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp)) {
            Icon(painterResource(R.drawable.ic_x), "Close image", tint = Color.White)
        }
    }
}

/** A note attached to a reminder: its title, and a preview of its text unless [compact]. Tapping opens it; [onRemove] detaches it. */
@Composable
fun NoteCard(note: NoteRow, modifier: Modifier = Modifier, compact: Boolean = false, onRemove: (() -> Unit)? = null, onClick: () -> Unit) = Box(modifier) {
    Surface(onClick = onClick, shape = RoundedCornerShape(if (compact) 14.dp else 20.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.padding(if (compact) 8.dp else 12.dp).padding(end = if (onRemove != null) 24.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(if (compact) 28.dp else 36.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_file_text), null, Modifier.size(if (compact) 15.dp else 18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(note.title.ifBlank { "Untitled" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                if (!compact && note.text.isNotBlank()) Text(
                    note.text.replace('\n', ' '), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (onRemove != null) IconButton(onClick = onRemove, Modifier.align(Alignment.TopEnd).size(32.dp)) {
        Icon(painterResource(R.drawable.ic_x), "Detach note", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun Option(icon: Int, label: String, open: Boolean, dim: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(16.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(22.dp))
        Text(
            label, Modifier.padding(start = 20.dp).weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = if (open) MaterialTheme.colorScheme.primary else if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }

fun isPast(at: LocalDateTime) = !at.isAfter(LocalDateTime.now())

/** Goes beside a picked reminder time that [isPast]. */
@Composable
fun PastTimeWarning(modifier: Modifier = Modifier) = Text(
    "This time has passed, so it won't ring.", modifier.semantics { liveRegion = LiveRegionMode.Polite },
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
)

/** Says when a saved reminder rings. A toast, because saving can close the app when it was opened from a widget. */
fun confirmReminder(ctx: Context, at: LocalDateTime) =
    Toast.makeText(ctx, if (isPast(at)) "Saved. That time has passed, so it won't ring." else "Reminder set: ${atLabel(at)}", Toast.LENGTH_LONG).show()

/** Shapes for button [i] of [n] in a connected group: round outer corners, small inner ones. */
@Composable
fun connectedShapes(i: Int, n: Int): IconButtonShapes = when {
    n == 1 -> IconButtonDefaults.shapes()
    i == 0 -> IconButtonDefaults.shapes(ButtonGroupDefaults.connectedLeadingButtonShape, ButtonGroupDefaults.connectedLeadingButtonPressShape)
    i == n - 1 -> IconButtonDefaults.shapes(ButtonGroupDefaults.connectedTrailingButtonShape, ButtonGroupDefaults.connectedTrailingButtonPressShape)
    else -> IconButtonDefaults.shapes(ShapeDefaults.Small, ButtonGroupDefaults.connectedMiddleButtonPressShape)
}

/** As [connectedShapes], for a toggle: it rounds fully when checked. */
@Composable
fun connectedToggleShapes(i: Int, n: Int): IconToggleButtonShapes = connectedShapes(i, n).let {
    IconToggleButtonShapes(it.shape, it.pressedShape, ButtonGroupDefaults.connectedButtonCheckedShape)
}

/** Hours and minutes (and AM/PM in 12-hour locales) as scrolling wheels, like the Clock app's. */
@Composable
private fun WheelTimePicker(hour: Int, minute: Int, is24h: Boolean, onChange: (hour: Int, minute: Int) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val big = MaterialTheme.typography.displayMedium
    var typing by rememberSaveable { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
    if (typing) {
        val typed = rememberTimePickerState(hour, minute, is24h)
        LaunchedEffect(typed) { snapshotFlow { typed.hour to typed.minute }.drop(1).collect { (h, m) -> change(h, m) } }
        TimeInput(typed)
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        if (is24h) Wheel(24, hour, "Hour", true, big, { "%02d".format(it) }) { change(it, minute) }
        else Wheel(12, hour % 12, "Hour", true, big, { "${if (it == 0) 12 else it}" }) { change(it + if (hour >= 12) 12 else 0, minute) }
        Text(":", Modifier.padding(horizontal = 8.dp), style = big)
        Wheel(60, minute, "Minute", true, big, { "%02d".format(it) }) { change(hour, it) }
        if (!is24h) {
            val amPm = java.text.DateFormatSymbols.getInstance().amPmStrings
            Wheel(2, if (hour >= 12) 1 else 0, "AM or PM", false, MaterialTheme.typography.titleLarge, { amPm[it] }) { change(hour % 12 + it * 12, minute) }
        }
    }
    IconButton(onClick = { typing = !typing }) { Icon(painterResource(if (typing) R.drawable.ic_clock else R.drawable.ic_keyboard), if (typing) "Use the wheels" else "Type the time") }
    }
}

/** One wheel of [count] values, three rows tall; the middle row is the picked one. A looping wheel runs on in both directions. */
@Composable
private fun Wheel(count: Int, value: Int, name: String, loop: Boolean, style: TextStyle, label: (Int) -> String, onPick: (Int) -> Unit) {
    val row = 56.dp
    val half = with(LocalDensity.current) { row.toPx() / 2 }
    val pick by rememberUpdatedState(onPick)
    // A looping wheel is a long run of repeats started in the middle; a fixed one has a blank row at each end.
    val total = if (loop) count * 1000 else count + 2
    val valueAt = { i: Int -> if (loop) i % count else i - 1 }
    val state = rememberLazyListState(if (loop) count * 500 + value - 1 else value)
    val centre by remember { derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 2 else 1 } }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(state) {
        snapshotFlow { centre }.drop(1).collect {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            valueAt(it).takeIf { v -> v in 0 until count }?.let(pick)
        }
    }
    // To TalkBack a wheel is one slider: a swipe up or down moves it by one.
    val spoken = Modifier.clearAndSetSemantics {
        contentDescription = name
        stateDescription = label(value)
        progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..(count - 1).toFloat(), count - 2)
        setProgress { to -> scope.launch { state.scrollToItem(state.firstVisibleItemIndex + to.roundToInt() - value) }; true }
    }
    LazyColumn(spoken.height(row * 3).width(if (loop) 88.dp else 64.dp), state, flingBehavior = rememberSnapFlingBehavior(state)) {
        items(total) { i ->
            val v = valueAt(i)
            Box(
                Modifier.height(row).fillMaxWidth().clickable(interactionSource = null, indication = null, enabled = v in 0 until count) { scope.launch { state.animateScrollToItem(i - 1) } },
                contentAlignment = Alignment.Center,
            ) {
                if (v in 0 until count) Text(
                    label(v),
                    Modifier.graphicsLayer { val on = i == centre; alpha = if (on) 1f else 0.35f; scaleX = if (on) 1f else 0.8f; scaleY = scaleX },
                    style = style,
                )
            }
        }
    }
}

@Composable
private fun opening() = MaterialTheme.motionScheme.let { expandVertically(it.defaultSpatialSpec()) + fadeIn(it.defaultEffectsSpec()) }

@Composable
private fun closing() = MaterialTheme.motionScheme.let { shrinkVertically(it.defaultSpatialSpec()) + fadeOut(it.fastEffectsSpec()) }
