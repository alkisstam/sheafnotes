package io.cleannotes.app

import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.edit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.roundToInt

/** How much larger than usual the phone's text size draws the agenda's small labels. */
@Composable
private fun labelScale() = with(LocalDensity.current) { 11.sp.toDp() / 11.dp }

private fun weekDays(day: String): List<String> {
    val d = LocalDate.parse(day)
    val start = d.minusDays(((d.dayOfWeek.value % 7 - firstDayOfWeek() + 7) % 7).toLong())
    return List(7) { start.plusDays(it.toLong()).toString() }
}

/** Port of the web's Agenda: the picked day, or its week on wide screens, as a timeline of reminders and timed to-dos. */
@Composable
fun Agenda(
    app: App, all: List<NoteRow>, colors: Map<String, String>, dailyDay: MutableState<String>, week: Boolean,
    onOpen: (String) -> Unit, onEdit: (String) -> Unit, onEditTask: (noteId: String, taskId: String) -> Unit,
    onMore: (at: String, title: String?) -> Unit, modifier: Modifier = Modifier,
) {
    var day by dailyDay
    val textScale = labelScale()
    val gutter = 12.dp + 40.dp * textScale
    val days = remember(week, day) { if (week) weekDays(day) else listOf(day) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - now.second * 1000L); now = LocalDateTime.now() } }
    val today = now.toLocalDate().toString()
    val timed = remember(all, days) { reminderItems(all).filter { it.at.toLocalDate().toString() in days }.groupBy { it.at.toLocalDate().toString() } }
    val allDay = remember(all, days) {
        all.filter { it.trashedAt == null && it.archivedAt == null }.flatMap { it.facts.tasks }.filter { it.due in days && it.remind == null }.groupBy { it.due!! }
    }
    var add by remember { mutableStateOf<Add?>(null) }
    // The block showing its resize handles, by item key.
    var picked by remember { mutableStateOf<String?>(null) }
    var hour by remember { mutableFloatStateOf(app.ui.getFloat("agendaHour", 56f)) }
    val hourDp = hour.dp
    val hourPx = with(LocalDensity.current) { hourDp.toPx() }
    val scroll = rememberScrollState()
    LaunchedEffect(week) { scroll.scrollTo(((if (today in days) now.hour - 1 else 8).coerceAtLeast(0) * hourPx).roundToInt()) }
    val c = MaterialTheme.colorScheme
    val dark = LocalDark.current
    val haptic = LocalHapticFeedback.current
    val open = { r: ReminderItem ->
        when {
            r.taskId != null -> onEditTask(r.noteId, r.taskId)
            r.kind == "reminder" -> onEdit(r.noteId)
            else -> onOpen(r.noteId)
        }
    }

    Surface(modifier, color = c.background) { Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ day = addDays(day, if (week) -7 else -1) }) { Icon(painterResource(R.drawable.ic_chevron_left), if (week) "Previous week" else "Previous day") }
            Text(
                if (week) "${shortDate(days.first())} – ${shortDate(days.last())}" else longDate(day),
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
            if (today !in days) TextButton({ day = today }) { Text("Today") }
            IconButton({ day = addDays(day, if (week) 7 else 1) }) { Icon(painterResource(R.drawable.ic_chevron_right), if (week) "Next week" else "Next day") }
        }
        if (week) Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(gutter))
            days.forEach { d ->
                val date = LocalDate.parse(d)
                val on = d == today
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Show day") { day = d; app.todayView = "day" }
                        .semantics { contentDescription = (if (on) "Today, " else "") + longDate(d) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize))
                    Box(Modifier.size(8.dp + 20.dp * textScale).clip(CircleShape).background(if (on) c.primary else c.surface), contentAlignment = Alignment.Center) {
                        Text("${date.dayOfMonth}", color = if (on) c.onPrimary else c.onSurface, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        // A full day scrolls here rather than push the hours off the screen.
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp, max = 180.dp).verticalScroll(rememberScrollState())) {
            Text("All day", Modifier.width(gutter).padding(top = 10.dp, end = 6.dp), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.End)
            days.forEach { d ->
                BoxWithConstraints(Modifier.weight(1f)) {
                    // Phone week columns: the title takes the tick's room and wraps, and the day view shows what doesn't fit.
                    val narrow = maxWidth < TICK_ROOM
                    val tasks = allDay[d].orEmpty()
                    val shown = if (narrow && tasks.size > 2) tasks.take(2) else tasks
                    Column(Modifier.fillMaxWidth().heightIn(min = 36.dp).clickable(onClickLabel = "Add") { add = Add(d, null, null) }
                        .semantics { contentDescription = "All day, ${longDate(d)}" }.padding(if (narrow) 1.dp else 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        shown.forEach { t ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(c.secondaryContainer).clickable { onEditTask(t.noteId, t.id) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (!narrow) Tick(t.done, if (t.done) "Mark ${t.text} not done" else "Mark ${t.text} done", c.onSecondaryContainer, Modifier.height(48.dp), Alignment.Center) {
                                    app.scope.launch { app.setTaskAttrs(t.noteId, t.id, mapOf("checked" to !t.done)) }
                                }
                                Text(
                                    t.text, if (narrow) Modifier.padding(3.dp) else Modifier.padding(end = 8.dp), maxLines = if (narrow) 3 else 1, overflow = TextOverflow.Ellipsis,
                                    style = if (narrow) MaterialTheme.typography.labelSmall.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph) else MaterialTheme.typography.labelMedium,
                                    color = c.onSecondaryContainer, textDecoration = if (t.done) TextDecoration.LineThrough else null,
                                )
                            }
                        }
                        val more = tasks.size - shown.size
                        if (more > 0) Text(
                            "+$more",
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Show day") { day = d; app.todayView = "day" }
                                .semantics { contentDescription = "$more more" }.padding(vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium, color = c.primary, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        HorizontalDivider()
        // Two fingers pinch the hour height; one finger is left to the scroll, taps and holds below.
        Box(Modifier.weight(1f).pointerInput(Unit) {
            awaitEachGesture {
                var zoomed = false
                do {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.count { it.pressed } < 2) continue
                    val next = (hour * e.calculateZoom()).coerceIn(28f, 160f)
                    val anchor = scroll.value + e.calculateCentroid().y
                    scroll.dispatchRawDelta(anchor * (next / hour - 1))
                    hour = next
                    zoomed = true
                    e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
                if (zoomed) app.ui.edit { putFloat("agendaHour", hour) }
            }
        }.verticalScroll(scroll).padding(bottom = 88.dp)) {
            val line = c.outlineVariant
            val gutterPx = with(LocalDensity.current) { gutter.toPx() }
            Row(
                Modifier.fillMaxWidth().height(hourDp * 24).drawBehind {
                    for (h in 1..23) drawLine(line, Offset(gutterPx, h * hourPx), Offset(size.width, h * hourPx), 1f)
                    if (days.size > 1) days.indices.forEach { i ->
                        val x = gutterPx + i * (size.width - gutterPx) / days.size
                        drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f)
                    }
                },
            ) {
                val is24 = DateFormat.is24HourFormat(LocalContext.current)
                Box(Modifier.width(gutter).fillMaxHeight()) {
                    for (h in 1..23) Text(
                        if (is24) "%02d:00".format(h) else LocalTime.of(h, 0).format(DateTimeFormatter.ofPattern("h a")),
                        Modifier.offset(y = hourDp * h - 7.dp * textScale).width(gutter).padding(end = 6.dp), maxLines = 1,
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, textAlign = TextAlign.End,
                    )
                }
                days.forEachIndexed { i, d ->
                    // Hold and drag on an empty stretch: start and end minutes of the new item.
                    var sweep by remember(d) { mutableStateOf<Pair<Int, Int>?>(null) }
                    val minuteAt = { y: Float -> (y / hourPx * 60).toInt() }
                    BoxWithConstraints(
                        Modifier.weight(1f).fillMaxHeight().pointerInput(d, hourPx) {
                            detectTapGestures { o ->
                                if (picked != null) { picked = null; return@detectTapGestures }
                                val m = (minuteAt(o.y) / 30 * 30).coerceIn(0, 1410)
                                add = Add(d, m, null)
                            }
                        }.pointerInput(d, hourPx, timed) {
                            var from = 0
                            detectDragGesturesAfterLongPress(
                                onDragStart = { o ->
                                    // A hold on a block is the block's own; it picks the block instead.
                                    val m = minuteAt(o.y)
                                    if (timed[d].orEmpty().any { m - (it.at.hour * 60 + it.at.minute) in 0 until maxOf(it.minutes, 30) }) { from = -1; return@detectDragGesturesAfterLongPress }
                                    picked = null
                                    from = (m / 15 * 15).coerceIn(0, 1410)
                                    sweep = from to from + 30
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragCancel = { sweep = null },
                                onDragEnd = { sweep?.let { (a, b) -> add = Add(d, a, b - a) }; sweep = null },
                            ) { change, _ ->
                                if (from < 0) return@detectDragGesturesAfterLongPress
                                change.consume()
                                val to = ((minuteAt(change.position.y) + 14) / 15 * 15).coerceIn(0, 1440)
                                // Dragging up from the start point selects the time before it.
                                sweep = if (to >= from) from to maxOf(to, from + 30) else to.coerceAtMost(from - 15) to from + 15
                            }
                        },
                    ) {
                        val colW = maxWidth
                        val colPx = constraints.maxWidth.toFloat()
                        laneItems(timed[d].orEmpty()).forEach { lane ->
                            key(lane.item.key) {
                                Block(
                                    app, lane, colW, colPx, hourPx, hourDp, days, i, noteColor(colors[lane.item.noteId], dark), picked == lane.item.key,
                                    onPick = { picked = lane.item.key },
                                ) { if (picked != null) picked = null else open(lane.item) }
                            }
                        }
                        sweep?.let { (a, b) ->
                            Box(
                                Modifier.offset(y = hourDp * (a / 60f)).fillMaxWidth().height(hourDp * ((b - a) / 60f)).padding(horizontal = 1.dp)
                                    .clip(RoundedCornerShape(8.dp)).background(c.primary.copy(alpha = .15f)).border(2.dp, c.primary, RoundedCornerShape(8.dp)).padding(6.dp, 4.dp),
                            ) {
                                Text(
                                    "${timeText(LocalTime.of(a / 60, a % 60))} – ${timeText(LocalTime.MIDNIGHT.plusMinutes(b.toLong()))}",
                                    style = MaterialTheme.typography.labelMedium, color = c.primary, maxLines = 1,
                                )
                            }
                        }
                        if (d == today) {
                            val y = hourDp * ((now.hour * 60 + now.minute) / 60f)
                            Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(c.error).zIndex(-1f))
                            Box(Modifier.offset(x = (-4).dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(c.error).zIndex(2f))
                        }
                    }
                }
            }
        }
    }
    }
    add?.let { QuickAdd(app, it, onMore) { add = null } }
}

/** A new item from the calendar: its day, start minute (null for all day) and length (null for the default). */
private data class Add(val day: String, val start: Int?, val minutes: Int?)

/** Narrower than this, an item has no tick: its 48dp touch area would leave no room for the title. */
private val TICK_ROOM = 112.dp

/** A small round tick for the agenda's tight rows, in a touch area 48dp wide and as tall as [modifier] makes it. */
@Composable
private fun Tick(on: Boolean, label: String, color: Color, modifier: Modifier, align: Alignment, onClick: () -> Unit) = Box(
    modifier.width(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = align,
) {
    Box(Modifier.padding(vertical = 3.dp).size(18.dp).clip(CircleShape).border(1.5.dp, color, CircleShape).background(if (on) color else Color.Transparent))
}

/**
 * One timed item. Long-press picks it: an outline with a handle on its top and bottom edges to change its start or end.
 * Dragging after the long-press moves it, across days in the week view.
 */
@Composable
private fun Block(
    app: App, lane: Lane, colW: Dp, colPx: Float, hourPx: Float, hourDp: Dp, days: List<String>, index: Int, color: Color?, picked: Boolean,
    onPick: () -> Unit, onClick: () -> Unit,
) {
    val r = lane.item
    val haptic = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var dy by remember { mutableFloatStateOf(0f) }
    var dx by remember { mutableFloatStateOf(0f) }
    var dTop by remember { mutableFloatStateOf(0f) }
    var dEnd by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val reset = { dy = 0f; dx = 0f; dTop = 0f; dEnd = 0f }
    LaunchedEffect(r.at, r.minutes) { reset() }
    val base = r.at.hour * 60 + r.at.minute
    val snap = { px: Float -> (px / hourPx * 60 / 15).roundToInt() * 15 }
    // Functions, not values: the gesture handlers outlive a composition and must read the drag as it is now.
    fun start() = if (dTop != 0f) (base + snap(dTop)).coerceIn(0, base + r.minutes - 15) else (base + snap(dy)).coerceIn(0, 1440 - minOf(r.minutes, 1425))
    fun length() = if (dTop != 0f) base + r.minutes - start() else (r.minutes + snap(dEnd)).coerceIn(15, 1440 - start())
    fun shift() = (dx / colPx).roundToInt().coerceIn(-index, days.size - 1 - index)
    fun commit() {
        held = false
        val at = LocalDate.parse(days[index + shift()]).atStartOfDay().plusMinutes(start().toLong())
        val minutes = length()
        if (at == r.at && minutes == r.minutes) return reset()
        app.scope.launch {
            if (r.taskId != null) app.setTaskAttrs(r.noteId, r.taskId, mapOf("due" to at.toLocalDate().toString(), "remind" to at.toLocalTime().toString(), "minutes" to minutes))
            else app.updateNote(r.noteId) { n, _ -> n.put("remindAt", at.toString().take(16)).put("minutes", minutes) }
        }
    }
    val start = start()
    val length = length()
    val laneW = colW / lane.lanes
    // Phone week columns: no room for the times, and titles keep to one line rather than break mid-word.
    val narrow = laneW < 64.dp
    val ticks = laneW >= TICK_ROOM
    val tall = length > 30 && !narrow
    val fill = color ?: c.primaryContainer
    val ink = if (color != null) c.onSurface else c.onPrimaryContainer
    val shape = RoundedCornerShape(8.dp)
    // The box reaches past the block by half a handle each way, so the handles can be grabbed where they stick out.
    val pad = 12.dp

    Box(
        Modifier
            .offset(x = laneW * lane.lane, y = hourDp * (start / 60f) - pad)
            .width(laneW)
            .height(maxOf(hourDp / 2, hourDp * (length / 60f)) - 2.dp + pad * 2)
            .zIndex(if (held || picked) 1f else 0f)
            .graphicsLayer { translationX = shift() * colPx },
    ) {
        Surface(
            Modifier
                .padding(horizontal = 1.dp, vertical = pad)
                .fillMaxSize()
                .pointerInput(r, colPx, hourPx, days, index) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { held = true; onPick(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragCancel = { held = false; reset() },
                        onDragEnd = { commit() },
                    ) { change, amount -> change.consume(); dx += amount.x; dy += amount.y }
                }
                // A long-press ends in a click on release; that one only picks the block.
                .clickable(onClick = { if (!held) onClick() })
                // Short and narrow blocks leave the times out.
                .semantics {
                    val from = LocalTime.of(start / 60, start % 60)
                    contentDescription = "${r.title}, ${timeText(from)} – ${timeText(from.plusMinutes(length.toLong()))}" + if (r.done) ", done" else ""
                },
            shape = shape,
            color = fill,
            border = if (picked) BorderStroke(2.dp, c.primary) else null,
            shadowElevation = if (held) 6.dp else 0.dp,
        ) {
            Row(verticalAlignment = Alignment.Top) {
                if (ticks) Tick(r.done, if (r.done) "Mark ${r.title} not done" else "Mark ${r.title} done", ink, Modifier.heightIn(max = 48.dp).fillMaxHeight(), Alignment.TopCenter) {
                    // As for the block itself, letting go after a long-press is not a tap.
                    if (!held) app.scope.launch { tick(app, r) }
                }
                Column(Modifier.padding(start = if (ticks) 0.dp else 4.dp, top = 3.dp, end = 4.dp, bottom = 3.dp)) {
                    Text(
                        r.title, maxLines = if (tall) 2 else 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold, color = ink, textDecoration = if (r.done) TextDecoration.LineThrough else null,
                    )
                    if (tall || (!narrow && (held || picked))) {
                        val from = LocalTime.of(start / 60, start % 60)
                        Text("${timeText(from)} – ${timeText(from.plusMinutes(length.toLong()))}", style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
                    }
                }
            }
        }
        if (picked) {
            Handle(Modifier.align(Alignment.TopStart).padding(start = 8.dp), c.primary, r, hourPx, { dTop += it }, ::commit, reset)
            Handle(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp), c.primary, r, hourPx, { dEnd += it }, ::commit, reset)
        }
    }
}

/** A round grip on a picked block's edge; dragging it moves that edge. */
@Composable
private fun Handle(modifier: Modifier, color: Color, r: ReminderItem, hourPx: Float, onDrag: (Float) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit) = Box(
    modifier.size(24.dp).pointerInput(r, hourPx) {
        detectVerticalDragGestures(onDragEnd = onEnd, onDragCancel = onCancel) { change, amount -> change.consume(); onDrag(amount) }
    },
    contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background).border(2.dp, color, CircleShape))
}

/** Tapping an empty slot or sweeping out a stretch: a title, reminder or to-do, and More… for the full reminder form. */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun QuickAdd(app: App, add: Add, onMore: (at: String, title: String?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var reminder by remember { mutableStateOf(add.start != null) }
    val allowReminders = rememberReminderPermission()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val time = add.start?.let { "%02d:%02d".format(it / 60, it % 60) }
    val at = "${add.day}T${time ?: "09:00"}"
    val rings = LocalDateTime.parse(at).takeIf { reminder || time != null }
    val ctx = LocalContext.current
    val submit = {
        val t = text.trim()
        if (t.isNotEmpty()) {
            val save = {
                app.scope.launch { if (reminder) app.newReminder(t, at, add.minutes) else app.quickAddTask(t, add.day, time, add.day, add.minutes) }
                rings?.let { confirmReminder(ctx, it) }
                onDismiss()
            }
            if (rings != null) allowReminders(save) else save()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val from = add.start?.let { LocalTime.of(it / 60, it % 60) }
            Text(
                longDate(add.day) + (from?.let { " · " + timeText(it) } ?: "") + (add.minutes?.let { " – " + timeText(from!!.plusMinutes(it.toLong())) } ?: ""),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Title") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            Segments(listOf("Reminder", "To-do"), if (reminder) 0 else 1) { reminder = it == 0 }
            if (rings != null && isPast(rings)) PastTimeWarning()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (reminder) TextButton({ onDismiss(); onMore(at, text.trim().ifEmpty { null }) }) { Text("More…") }
                Spacer(Modifier.width(8.dp))
                Button(submit, enabled = text.isNotBlank()) { Text("Add") }
            }
        }
    }
}

/** Today's Month, Week and Day as a floating pill; the picked one shows its name. Wide screens leave Month out, as the list shows it. */
@Composable
fun TodayPill(app: App, month: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val shown = app.todayView.takeIf { month || it != "month" } ?: "day"
    Surface(modifier, shape = CircleShape, color = c.surfaceContainerHigh, shadowElevation = 6.dp) {
        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOfNotNull(
                Triple("month", "Month", R.drawable.ic_calendar_days).takeIf { month },
                Triple("week", "Week", R.drawable.ic_calendar_range),
                Triple("day", "Day", R.drawable.ic_calendar_day),
            ).forEach { (key, label, icon) ->
                val on = key == shown
                Row(
                    Modifier.clip(CircleShape).background(if (on) c.secondaryContainer else Color.Transparent)
                        .selectable(on, role = Role.Tab) { app.todayView = key }
                        .animateContentSize(motion.fastSpatialSpec())
                        .heightIn(min = 44.dp).padding(horizontal = if (on) 16.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(icon), if (on) null else label, Modifier.size(22.dp), tint = if (on) c.onSecondaryContainer else c.onSurfaceVariant)
                    if (on) Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, color = c.onSecondaryContainer)
                }
            }
        }
    }
}

/** Hides [visible] while the content scrolls down and shows it again on the way back up. */
@Composable
fun rememberHideOnScroll(visible: MutableState<Boolean>) = remember {
    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
            if (available.y < -4f) visible.value = false else if (available.y > 4f) visible.value = true
            return Offset.Zero
        }
    }
}
