package io.cleannotes.app

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.edit
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.WeekFields
import java.util.Locale

/** Today, Scheduled and Completed as three cards in one row; picking the shown one again hides its list. */
@Composable
fun ReminderTiles(groups: ReminderGroups, tab: String?, onTab: (String?) -> Unit) {
    Row(Modifier.padding(12.dp, 4.dp, 12.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple("today", "Today", R.drawable.ic_calendar_days) to groups.today.size,
            Triple("scheduled", "Scheduled", R.drawable.ic_clock) to groups.scheduled.size,
            Triple("completed", "Completed", R.drawable.ic_circle_check) to groups.completed.size,
        ).forEach { (t, count) ->
            val (key, label, icon) = t
            val on = tab == key
            Surface(
                selected = on,
                onClick = { onTab(if (on) null else key) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(14.dp)) {
                    Icon(painterResource(icon), null, Modifier.size(20.dp))
                    Text("$count", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headlineSmall)
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize))
                }
            }
        }
    }
}

/** The picked group's reminders as cards, below [top] (Today's calendar and tiles). */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun RemindersBody(
    app: App, groups: ReminderGroups, colors: Map<String, String>, tab: String, top: LazyListScope.() -> Unit,
    onOpen: (String) -> Unit, onEdit: (String) -> Unit, onEditTask: (noteId: String, taskId: String) -> Unit, onSelecting: (Boolean) -> Unit,
) {
    val list = when (tab) {
        "scheduled" -> groups.scheduled
        "completed" -> groups.completed
        else -> groups.today
    }
    val haptic = LocalHapticFeedback.current
    val from = LocalOpenFrom.current
    // Keys of the picked reminders; null outside select mode.
    var selected by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val toggle = { key: String -> selected = selected.orEmpty().let { if (key in it) it - key else it + key } }
    LaunchedEffect(tab) { selected = null }
    LaunchedEffect(selected != null) { onSelecting(selected != null) }
    // Picking another day or tile drops this list, so select mode must not outlive it.
    DisposableEffect(Unit) { onDispose { onSelecting(false) } }
    BackHandler(selected != null) { selected = null }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        top()
        if (list.isEmpty()) item {
            Text(
                when (tab) {
                    "scheduled" -> "Nothing scheduled"
                    "completed" -> "No completed reminders"
                    else -> "Nothing due today"
                },
                Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val sections = if (tab == "scheduled") scheduledSections(list, LocalDate.now(), WeekFields.of(Locale.getDefault()).firstDayOfWeek) else listOf("" to list)
        sections.forEach { (label, rows) ->
        if (label.isNotEmpty()) item(key = "h:$label") {
            Text(label, Modifier.itemMotion(this).padding(start = 16.dp, top = 8.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(rows, key = { it.key }) { r ->
            ReminderCard(
                app, r, colors[r.noteId], selected != null, r.key in selected.orEmpty(),
                Modifier.padding(12.dp, 4.dp).fillMaxWidth().itemMotion(this).noteBounds("rem:${r.key}|reminders", 16.dp),
                onClick = {
                    if (selected != null) toggle(r.key)
                    else if (r.kind != "reminder" && r.taskId == null) onOpen(r.noteId)
                    else {
                        from.value = "rem:${r.key}|reminders"
                        if (r.taskId != null) onEditTask(r.noteId, r.taskId) else onEdit(r.noteId)
                    }
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (selected == null) selected = listOf(r.key) else toggle(r.key)
                },
                onToggle = { toggle(r.key) },
                onOpen = onOpen,
            )
        }
        }
    }
    var askDelete by remember { mutableStateOf(false) }
    selected?.let { keys ->
        val picked = list.filter { it.key in keys }
        val allOn = list.isNotEmpty() && picked.size == list.size
        val allDone = picked.isNotEmpty() && picked.all { it.done }
        // To-dos have no favorite flag of their own.
        val favable = picked.filter { it.taskId == null }
        val allFav = favable.isNotEmpty() && favable.all { it.favorite }
        // A to-do with only a date has no reminder to delete.
        val deletable = picked.filter { !it.allDay }
        val done = { selected = null }
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
        ) {
            Column {
            Row(Modifier.padding(start = 24.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${picked.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { selected = if (allOn) emptyList() else list.map { it.key } }) { Text(if (allOn) "Deselect all" else "Select all") }
                TextButton(onClick = done) { Text("Cancel") }
            }
            Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
                PillAction(if (allDone) "Restore" else "Complete", R.drawable.ic_circle_check, picked.isNotEmpty()) {
                    app.scope.launch { picked.forEach { complete(app, it, !allDone) } }
                    done()
                }
                PillAction(if (allFav) "Unfavorite" else "Favorite", if (allFav) R.drawable.ic_star_filled else R.drawable.ic_star, favable.isNotEmpty()) {
                    app.scope.launch { favable.forEach { r -> app.updateNote(r.noteId) { n, _ -> n.put("favorite", !allFav) } } }
                    done()
                }
                PillAction("Delete", R.drawable.ic_trash, deletable.isNotEmpty()) {
                    if (deletable.all { it.standalone }) { app.scope.launch { deleteReminders(app, deletable) }; done() } else askDelete = true
                }
            }
            }
        }
        if (askDelete) AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(if (deletable.size > 1) "Remove ${deletable.size} reminders?" else "Remove reminder?") },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    app.scope.launch { deleteReminders(app, deletable) }
                    done()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
        )
    }
    }
}

/** One reminder as a card: tick, title, time and its attached note. In select mode the circle picks the card instead. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
fun ReminderCard(
    app: App, r: ReminderItem, color: String?, selecting: Boolean, picked: Boolean, modifier: Modifier,
    onClick: () -> Unit, onLongClick: () -> Unit, onToggle: () -> Unit, onOpen: (String) -> Unit,
) {
    val late = !r.done && if (r.allDay) r.at.toLocalDate().isBefore(LocalDate.now()) else r.at.isBefore(LocalDateTime.now())
    val shape = RoundedCornerShape(16.dp)
    val bg = noteColor(color, LocalDark.current)
    Surface(
        modifier = modifier.clip(shape).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = shape,
        color = bg ?: MaterialTheme.colorScheme.surfaceContainer,
        border = if (picked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) { OnNoteColor(bg != null) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
            if (selecting) RoundTick(picked, if (picked) "Deselect ${r.title}" else "Select ${r.title}", onToggle)
            else RoundTick(r.done, if (r.done) "Mark ${r.title} not done" else "Mark ${r.title} done") { app.scope.launch { tick(app, r) } }
            Column(Modifier.weight(1f)) {
                Text(
                    r.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (r.done) TextDecoration.LineThrough else null,
                    color = if (r.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (if (late) "Overdue · " else "") + if (r.allDay) dueLabel(r.at.toLocalDate().toString()) else atLabel(r.at),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (r.repeat != null) Icon(painterResource(R.drawable.ic_repeat), "Repeats ${r.repeat}", Modifier.padding(start = 6.dp).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                r.todos.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundTick(t.done, if (t.done) "Mark ${t.text} not done" else "Mark ${t.text} done") {
                            if (selecting) onToggle() else app.scope.launch { app.setTaskAttrs(r.noteId, t.id, mapOf("checked" to !t.done)) }
                        }
                        Text(
                            t.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (t.done) TextDecoration.LineThrough else null,
                            color = if (t.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (r.images.isNotEmpty()) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.images.take(4).forEach { Thumb(app, it, 48.dp, if (selecting) onToggle else null) }
                }
                r.ref?.let { n -> NoteCard(n, Modifier.padding(top = 8.dp), compact = true) { if (selecting) onToggle() else onOpen(n.id) } }
            }
            if (r.favorite) Box(Modifier.padding(start = 8.dp)) {
                Icon(painterResource(R.drawable.ic_star_filled), "Favorite", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    } }
}

/** A reminder's long-press menu, the same actions as its right-click menu on the web. */
@Composable
fun ReminderMenu(app: App, r: ReminderItem, onDismiss: () -> Unit) {
    var askDelete by remember { mutableStateOf(false) }
    if (askDelete) AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove reminder?") },
        confirmButton = {
            TextButton(onClick = { onDismiss(); app.scope.launch { deleteReminders(app, listOf(r)) } }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) else Dialog(onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.background) {
            Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 240.dp).padding(vertical = 8.dp)) {
                MenuItem(if (r.done) "Restore" else "Complete", { onDismiss(); app.scope.launch { complete(app, r, !r.done) } }, R.drawable.ic_circle_check)
                // To-dos have no favorite flag of their own.
                if (r.taskId == null) MenuItem(if (r.favorite) "Unfavorite" else "Favorite", {
                    onDismiss(); app.scope.launch { app.updateNote(r.noteId) { n, _ -> n.put("favorite", !r.favorite) } }
                }, if (r.favorite) R.drawable.ic_star_filled else R.drawable.ic_star)
                // Without its reminder, a to-do stays listed on its day.
                if (r.standalone) MenuItem("Move to Trash", { onDismiss(); app.scope.launch { deleteReminders(app, listOf(r)) } }, R.drawable.ic_trash)
                else if (!r.allDay) MenuItem("Remove reminder", { askDelete = true }, R.drawable.ic_trash)
            }
        }
    }
}

private suspend fun complete(app: App, r: ReminderItem, done: Boolean) =
    if (r.taskId != null) app.setTaskAttrs(r.noteId, r.taskId, mapOf("checked" to done))
    else setDone(app, r.noteId, r.kind == "reminder", done)

/** A circle that morphs into a filled cookie with a tick when [on]. */
@Composable
fun RoundTick(on: Boolean, label: String, onClick: () -> Unit) = IconButton(onClick = onClick, Modifier.semantics { contentDescription = label }) {
    val motion = MaterialTheme.motionScheme
    val c = MaterialTheme.colorScheme
    val morph = animateFloatAsState(if (on) 1f else 0f, motion.fastSpatialSpec(), label = "roundTick")
    val fill = animateColorAsState(if (on) c.primary else Color.Transparent, motion.fastEffectsSpec(), label = "roundTickFill")
    val edge = animateColorAsState(if (on) c.primary else c.outline, motion.fastEffectsSpec(), label = "roundTickEdge")
    Box(
        Modifier.size(22.dp).drawBehind {
            drawMorph(TickMorph, morph.value, fill.value)
            drawMorph(TickMorph, morph.value, edge.value, Stroke(2.dp.toPx()))
        },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(on, enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(15.dp), tint = c.onPrimary)
        }
    }
}

@Composable
private fun TicksSample() = Surface { Row(Modifier.padding(8.dp)) { RoundTick(false, "Off") {}; RoundTick(true, "On") {} } }

@Preview(name = "RoundTick light")
@Composable
private fun TicksLight() = SheafTheme(dark = false) { TicksSample() }

@Preview(name = "RoundTick dark")
@Composable
private fun TicksDark() = SheafTheme(dark = true) { TicksSample() }

@Preview(name = "RoundTick dynamic", wallpaper = Wallpapers.YELLOW_DOMINATED_EXAMPLE)
@Composable
private fun TicksDynamic() = SheafTheme(dark = false, wallpaper = true) { TicksSample() }

/** Made with Add reminder, so it goes to the Trash as a note does. */
private val ReminderItem.standalone get() = taskId == null && kind == "reminder"

/** Standalone reminders go to the Trash, with Undo; other notes and to-dos only lose their reminder. */
private suspend fun deleteReminders(app: App, items: List<ReminderItem>) {
    items.forEach { r ->
        when {
            r.taskId != null -> app.setTaskAttrs(r.noteId, r.taskId, mapOf("remind" to null))
            r.standalone -> app.trashNote(r.noteId)
            else -> app.updateNote(r.noteId) { n, _ -> n.put("remindAt", JSONObject.NULL).put("repeat", JSONObject.NULL) }
        }
    }
    items.filter { it.standalone }.map { it.noteId }.takeIf { it.isNotEmpty() }?.let { app.trashed.emit(it) }
}

/** A to-do ticks in its note; a repeating reminder moves to its next time; any other reminder is marked done, or undone. */
suspend fun tick(app: App, r: ReminderItem) {
    if (r.taskId != null) return app.setTaskAttrs(r.noteId, r.taskId, mapOf("checked" to !r.done))
    if (r.repeat != null && !r.done) app.updateNote(r.noteId) { n, _ -> n.put("remindAt", nextRepeat(r.at, r.repeat, maxOf(r.at, LocalDateTime.now())).toString().take(16)) }
    else setDone(app, r.noteId, r.kind == "reminder", !r.done)
}

/** Completes or restores a note's own reminder; one made with Add reminder ticks or unticks its to-dos along with it. */
suspend fun setDone(app: App, noteId: String, own: Boolean, done: Boolean) {
    app.updateNote(noteId, contentChanged = own) { n, now ->
        n.put("doneAt", if (done) now else JSONObject.NULL)
        if (own) n.put("content", checkAllTasks(n.getJSONObject("content"), done))
    }
}
