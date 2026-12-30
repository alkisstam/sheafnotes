package io.cleannotes.app

import androidx.compose.runtime.movableContentOf
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material3.SnackbarResult
import android.provider.Settings
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.BoundsTransform
import kotlinx.coroutines.CancellationException

import android.content.Intent
import android.net.Uri
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.MutableState
import androidx.core.content.IntentCompat
import android.graphics.Color
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

fun ago(time: Long): CharSequence =
    if (System.currentTimeMillis() - time < 60_000) "just now"
    else DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNoteAnim = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
// "<note id>|<where>" of the item tapped to open a note, so its note grows out of that item and shrinks back into it.
val LocalOpenFrom = staticCompositionLocalOf { mutableStateOf("") }
// True while a back gesture that returns to the list is held, and until its closing animation ends, so the list shows behind.
/** The note open beside the list on wide screens, so its card shows as picked. */
val LocalOpenNote = compositionLocalOf<String?> { null }

val SPLIT_WIDTH = 700.dp
val SIDEBAR_WIDTH = 1200.dp
/** From here a new note or a followed link opens beside the open note. */
val TWO_NOTES_WIDTH = 1000.dp

val LocalBackPeek = staticCompositionLocalOf { mutableStateOf(false) }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.noteBounds(key: String?, rest: Dp): Modifier {
    if (key == null) return this
    val shared = LocalShared.current ?: return this
    val anim = LocalNoteAnim.current ?: return this
    val motion = MaterialTheme.motionScheme
    val r by anim.transition.animateDp({ motion.defaultSpatialSpec() }, label = "corner") { if (it == EnterExitState.Visible) rest else 16.dp - rest }
    return with(shared) {
        sharedBounds(
            rememberSharedContentState(key), anim,
            enter = fadeIn(motion.defaultEffectsSpec()), exit = fadeOut(motion.defaultEffectsSpec()),
            boundsTransform = BoundsTransform { _, _ -> motion.defaultSpatialSpec() },
            // The expressive spring overshoots, which would take the radius below zero.
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(r.coerceAtLeast(0.dp))),
        )
            // Content keeps its final size and is clipped, so the editor is not re-laid out every frame.
            .skipToLookaheadSize()
    }
}

class MainActivity : ComponentActivity() {
    private val shared = mutableStateOf<Intent?>(null)

    private fun receive(intent: Intent?) {
        if (intent?.action in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE, Reminders.OPEN_NOTE, WidgetActions.NEW_NOTE, WidgetActions.NEW_REMINDER, WidgetActions.EDIT_REMINDER)) shared.value = intent
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    // Locked notes lock again when the app comes back after the time chosen in Settings.
    override fun onStart() {
        super.onStart()
        (application as App).lock.onStart()
    }

    override fun onStop() {
        super.onStop()
        (application as App).lock.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A rotation or a return from Recents replays the original intent, which must not make a second note.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) receive(intent)
        enableEdgeToEdge()
        val app = application as App
        setContent {
            CleanTheme(app) {
                // Status bar icons follow the app's theme, which Settings can set apart from the system's.
                val dark = LocalDark.current
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
                NotesApp(app, shared)
            }
        }
    }
}

@Composable
fun NotesApp(app: App, shared: MutableState<Intent?>) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        app.trashed.collectLatest { ids ->
            val label = if (ids.size == 1) "Moved to Trash" else "${ids.size} moved to Trash"
            if (snackbar.showSnackbar(label, "Undo") == SnackbarResult.ActionPerformed) app.scope.launch { ids.forEach { app.restoreNote(it) } }
        }
    }
    LaunchedEffect(Unit) { app.said.collect { snackbar.showSnackbar(it) } }
    var syncing by remember { mutableStateOf(false) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    // A second note open beside [openId] on wide screens.
    var sideId by rememberSaveable { mutableStateOf<String?>(null) }
    // Notes left by following a link, so closing a note returns to the one that linked to it.
    var trail by rememberSaveable { mutableStateOf(listOf<String>()) }
    var connecting by rememberSaveable { mutableStateOf(false) }
    var addingFolder by rememberSaveable { mutableStateOf(false) }
    // The reminder being added ("new") or edited.
    var reminderId by rememberSaveable { mutableStateOf<String?>(null) }
    // A new reminder's attached note, or the to-do ("noteId/taskId") whose reminder is edited.
    var reminderAttach by rememberSaveable { mutableStateOf<String?>(null) }
    var reminderTask by rememberSaveable { mutableStateOf<String?>(null) }
    // A new reminder's time and title, from Today's calendar or + on another day.
    var reminderAt by rememberSaveable { mutableStateOf<String?>(null) }
    var reminderTitle by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(reminderId) { if (reminderId == null) { reminderAt = null; reminderTitle = null } }
    // Opened from a home-screen widget: closing what it opened leaves the app instead of showing the list.
    var fromWidget by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    // One key per view, matching View in src/lib/types.ts: "all", "trash", "nb:<id>", ...
    var view by rememberSaveable { mutableStateOf("all") }
    // Reminders became part of Today.
    if (view == "reminders") view = "daily"
    // A PDF to open with the note, when the note was opened from the PDFs list.
    var openPdf by rememberSaveable { mutableStateOf<String?>(null) }
    // Out here, so the list keeps its scroll while a note is open in its place, and has its notes on its first frame back.
    val read by app.notes.collectAsStateWithLifecycle(null)
    val notes = read.orEmpty()
    val remindNote = { noteId: String ->
        reminderAttach = noteId
        reminderTask = null
        reminderId = linkedReminder(notes, noteId)?.id ?: "new"
    }
    val remindTask = { noteId: String, taskId: String ->
        reminderAttach = null
        reminderTask = "$noteId/$taskId"
        reminderId = "task"
    }
    val listState = rememberLazyListState()
    val gridState = rememberLazyStaggeredGridState()
    // Here so the picked day survives opening a note from Daily notes.
    val dailyDay = rememberSaveable { mutableStateOf(dateKey()) }
    val paired by app.sync.paired.collectAsState()
    val openFrom = rememberSaveable { mutableStateOf("") }
    val peeking = remember { mutableStateOf(false) }
    // The list as last drawn at rest, and a picture of it taken when a note covers it, drawn behind a note being swiped back.
    val listLayer = rememberGraphicsLayer()
    var listShot by remember { mutableStateOf<ImageBitmap?>(null) }
    val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    // From here the list stays beside the open note.
    val split = width >= SPLIT_WIDTH
    val twoNotes = width >= TWO_NOTES_WIDTH
    // Gone when the screen narrows, or when the list opens the same note.
    LaunchedEffect(twoNotes, openId) { if (!twoNotes || openId == null || sideId == openId) sideId = null }
    val runSync = {
        if (!syncing && paired) scope.launch {
            syncing = true
            try {
                app.sync.run()
            } catch (e: Exception) {
                snackbar.showSnackbar(app.sync.problem(e))
            } finally {
                syncing = false
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { runSync() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { app.sync.runInBackground() }

    LaunchedEffect(paired) {
        if (paired) {
            connecting = false
            addingFolder = false
            runSync()
        }
    }

    LaunchedEffect(shared.value) {
        val intent = shared.value ?: return@LaunchedEffect
        if (intent.action in listOf(Reminders.OPEN_NOTE, WidgetActions.NEW_NOTE, WidgetActions.NEW_REMINDER, WidgetActions.EDIT_REMINDER)) {
            connecting = false
            addingFolder = false
            reminderId = null
            view = "all"
            trail = emptyList()
            sideId = null
            openPdf = null
            openFrom.value = ""
            fromWidget = intent.getBooleanExtra("widget", false)
            val noteId = intent.getStringExtra("noteId")
            val taskId = intent.getStringExtra("taskId")
            when (intent.action) {
                WidgetActions.NEW_NOTE -> openId = app.newNote()
                WidgetActions.NEW_REMINDER -> { openId = null; reminderAttach = null; reminderTask = null; reminderId = "new" }
                WidgetActions.EDIT_REMINDER -> {
                    openId = null
                    reminderAttach = null
                    reminderTask = taskId?.let { "$noteId/$it" }
                    reminderId = if (taskId != null) "task" else noteId
                }
                else -> openId = noteId
            }
            shared.value = null
            return@LaunchedEffect
        }
        app.sharedFiles = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        val note = app.newNote(title = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(), body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
        connecting = false
        addingFolder = false
        fromWidget = false
        view = "all"
        trail = emptyList()
        sideId = null
        openPdf = null
        openId = note
        // Last, because changing the key cancels this effect.
        shared.value = null
    }

    if (addingFolder) {
        Box(Modifier.predictiveBack { addingFolder = false }) { FolderScreen(app.sync, onBack = { addingFolder = false }) }
    } else if (view == "settings" && !connecting) {
        Box(Modifier.predictiveBack { view = "all" }) { SettingsScreen(app, onBack = { view = "all" }, onConnect = { connecting = true }, onFolder = { addingFolder = true }) }
    } else if (view == "trash") {
        Box(Modifier.predictiveBack { view = "all" }) { TrashScreen(app, onBack = { view = "all" }) }
    } else if (connecting) {
        Box(Modifier.predictiveBack { connecting = false }) { PairScreen(app.sync, onBack = { connecting = false }) }
    } else {
    // The editor, a note, or the list; on wide screens the list stays beside the note and the editor is a pop-up.
    val unsaved = remember { mutableStateOf(false) }
    // Movable, so a rotation that swaps the two layouts below keeps what was being typed, and the editor its undo history.
    val reminderPane = movable<Unit> {
        ReminderScreen(
            app, reminderId.takeIf { it != "new" && it != "task" }, reminderAttach,
            reminderTask?.takeIf { reminderId == "task" }?.split('/')?.let { it[0] to it[1] },
            onClose = { if (fromWidget) activity?.finish() else reminderId = null },
            // To the list even from a widget, since its message has the Undo.
            onTrashed = { fromWidget = false; reminderId = null },
            onOpenNote = { reminderId = null; trail = emptyList(); sideId = null; openPdf = null; openId = it },
            at = reminderAt, title = reminderTitle, unsaved = unsaved,
        )
    }
    val notePane = movable<String> { id ->
        // Keyed, so switching to another note (a new sub-note) builds a fresh editor for it.
        key(id) {
            NoteScreen(
                app, id, notes, view.removePrefix("tag:").takeIf { view.startsWith("tag:") }, openPdf, peekBack = trail.isEmpty() && !fromWidget && !split,
                onClose = {
                    if (fromWidget && trail.isEmpty()) activity?.finish()
                    // The note beside takes its place.
                    else if (sideId != null) { openId = sideId; sideId = null; trail = emptyList(); openPdf = null }
                    else { openId = trail.lastOrNull(); trail = trail.dropLast(1); openPdf = null }
                },
                onOpenTag = { fromWidget = false; openId = null; trail = emptyList(); view = "tag:$it" },
                onOpenNote = { openId = it },
                onFollowLink = { if (twoNotes) sideId = it else { trail = trail + id; openId = it; openPdf = null } },
                // Opened from inside a note, so there is no card to grow out of.
                onRemindNote = { openFrom.value = ""; remindNote(it) },
                onRemindTask = { n, t -> openFrom.value = ""; remindTask(n, t) },
                onNewNote = if (twoNotes) { it -> sideId = it } else null,
                // Beside the list, the list shows the messages.
                snackbar = snackbar.takeIf { !split },
            )
        }
    }
    val sidePane = movable<String> { id ->
        key(id) {
            NoteScreen(
                app, id, notes, view.removePrefix("tag:").takeIf { view.startsWith("tag:") }, null, peekBack = false,
                onClose = { sideId = null },
                onOpenTag = { fromWidget = false; openId = null; trail = emptyList(); view = "tag:$it" },
                onOpenNote = { sideId = it },
                onFollowLink = { sideId = it },
                onRemindNote = { openFrom.value = ""; remindNote(it) },
                onRemindTask = { n, t -> openFrom.value = ""; remindTask(n, t) },
                onNewNote = { sideId = it },
                side = true,
            )
        }
    }
    val newReminder = { at: String?, title: String? ->
        reminderAttach = null; reminderTask = null; reminderAt = at; reminderTitle = title; reminderId = "new"
    }
    val listPane = movable<Unit> {
        NoteList(
            app, syncing, snackbar, view, notes, listState, gridState, dailyDay,
            loaded = read != null,
            onView = { view = it },
            onSync = { runSync() },
            onOpen = { trail = emptyList(); sideId = null; openPdf = null; openId = it },
            onOpenPdf = { note, target -> sideId = null; openPdf = target; openId = note },
            onNew = { nb, tag ->
                scope.launch {
                    val id = app.newNote(nb, tag)
                    // The new note grows out of the + button, as a card's note grows out of the card.
                    if (twoNotes && openId != null) sideId = id
                    else {
                        openFrom.value = "$id|fab"
                        openId = id
                    }
                }
            },
            onNewReminder = newReminder,
            onEditReminder = { reminderAttach = null; reminderTask = null; reminderId = it },
            onEditTask = remindTask,
            onRemindNote = { openFrom.value = ""; remindNote(it) },
            agendaToggle = !split,
            sidebar = sideId == null,
        )
    }
    if (split) {
        CompositionLocalProvider(LocalOpenFrom provides openFrom, LocalBackPeek provides peeking, LocalOpenNote provides openId) {
            Row(Modifier.fillMaxSize()) {
                // Sidebar and list from 1200dp, as the list keeps its own permanent drawer there.
                // Two notes take the sidebar's room.
                Box(Modifier.width(if (width >= SIDEBAR_WIDTH && sideId == null) 640.dp else 340.dp).fillMaxHeight()) { listPane(Unit) }
                VerticalDivider()
                Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.background)) {
                    openId?.let { notePane(it) } ?: if (view == "daily") {
                        val pillShown = remember { mutableStateOf(true) }
                        Agenda(
                            app, notes, remember(notes) { notes.associate { it.id to it.facts.color } }, dailyDay, app.todayView == "week",
                            onOpen = { trail = emptyList(); openPdf = null; openId = it },
                            onEdit = { reminderAttach = null; reminderTask = null; reminderId = it },
                            onEditTask = remindTask, onMore = newReminder,
                            modifier = Modifier.fillMaxSize().nestedScroll(rememberHideOnScroll(pillShown)).safeDrawingPadding().padding(top = 8.dp),
                        )
                        androidx.compose.animation.AnimatedVisibility(
                            pillShown.value, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
                            enter = androidx.compose.animation.slideInVertically { it * 2 }, exit = androidx.compose.animation.slideOutVertically { it * 2 },
                        ) { TodayPill(app, month = false) }
                    } else Text(
                        "Pick a note, or begin a new one",
                        Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                sideId?.takeIf { twoNotes && openId != null }?.let { id ->
                    VerticalDivider()
                    Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.background)) { sidePane(id) }
                }
            }
            if (reminderId != null) Dialog(
                { if (fromWidget) activity?.finish() else reminderId = null },
                // A stray tap outside must not drop what was typed; Back asks first.
                DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = !unsaved.value),
            ) {
                Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(.9f).fillMaxHeight(.9f), RoundedCornerShape(28.dp)) {
                    key(reminderId, reminderTask) { reminderPane(Unit) }
                }
            }
        }
    } else @OptIn(ExperimentalSharedTransitionApi::class) SharedTransitionLayout {
        val motion = MaterialTheme.motionScheme
        // Keyed on open-or-not, so moving between notes swaps them without the card animation.
        // The reminder editor is in here too, so it grows out of its card as a note does.
        val screen = if (reminderId != null) "reminder:$reminderId/$reminderTask" else openId?.let { "note:$it" }
        val transition = updateTransition(screen, label = "note")
        LaunchedEffect(screen != null) {
            if (screen != null && listShot == null && listLayer.size.width > 0) listShot = listLayer.toImageBitmap()
        }
        LaunchedEffect(transition.isRunning) {
            if (transition.isRunning) return@LaunchedEffect
            peeking.value = false
            if (screen == null) listShot = null
        }
        Box(Modifier.fillMaxSize()) {
        if (peeking.value) listShot?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        transition.AnimatedContent(contentKey = { it?.substringBefore(':') }, transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) }) { target ->
            val id = target?.takeIf { it.startsWith("note:") }?.removePrefix("note:")
            CompositionLocalProvider(LocalShared provides this@SharedTransitionLayout, LocalNoteAnim provides this, LocalOpenFrom provides openFrom, LocalBackPeek provides peeking) {
                if (target?.startsWith("reminder:") == true) {
                    val back = Modifier.predictiveBack(peek = openId == null && !fromWidget) { if (fromWidget) activity?.finish() else reminderId = null }
                    key(target) { Box(back) { reminderPane(Unit) } }
                } else if (id != null) {
                    notePane(id)
                } else {
                    // Recorded only at rest, so the picture never misses the card a note is growing out of.
                    val still = transition.currentState == transition.targetState
                    Box(Modifier.drawWithContent { if (still) { listLayer.record { this@drawWithContent.drawContent() }; drawLayer(listLayer) } else drawContent() }) {
                        listPane(Unit)
                    }
                }
            }
        }
        }
    }
    }
}

@Composable
private fun <T> movable(content: @Composable (T) -> Unit): @Composable (T) -> Unit {
    val latest by rememberUpdatedState(content)
    return remember { movableContentOf { it: T -> latest(it) } }
}

/** List items fade and slide with the theme's springs as they come, go and move. */
@Composable
fun Modifier.itemMotion(item: LazyItemScope): Modifier = MaterialTheme.motionScheme.let { with(item) { animateItem(it.defaultEffectsSpec(), it.defaultSpatialSpec(), it.defaultEffectsSpec()) } }

@Composable
fun Modifier.itemMotion(item: LazyStaggeredGridItemScope): Modifier = MaterialTheme.motionScheme.let { with(item) { animateItem(it.defaultEffectsSpec(), it.defaultSpatialSpec(), it.defaultEffectsSpec()) } }

/** True when the system's "Remove animations" (animator scale 0) is on; Compose then snaps its own animations, this covers gesture-driven ones. */
@Composable
fun animationsOff(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * Back for a whole screen: while the gesture is held the screen shrinks toward the far edge with rounded corners, as the
 * system does between apps; [onBack] runs when it is let go, and a cancelled gesture springs back. Call it where a
 * BackHandler would go, since handlers composed later take precedence. With [peek], the list shows behind while it is held.
 */
@Composable
fun Modifier.predictiveBack(enabled: Boolean = true, peek: Boolean = false, onBack: () -> Unit): Modifier {
    val peeking = LocalBackPeek.current
    val progress = remember { Animatable(0f) }
    var fromLeft by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val still = animationsOff()
    val back by rememberUpdatedState(onBack)
    PredictiveBackHandler(enabled) { events ->
        try {
            events.collect { e ->
                fromLeft = e.swipeEdge == BackEventCompat.EDGE_LEFT
                if (peek) peeking.value = true
                if (!still) progress.snapTo(e.progress)
            }
            back()
            // For screens that stay (the note closing its PDF viewer); one that leaves is gone before this matters.
            scope.launch { progress.animateTo(0f, spring) }
        } catch (e: CancellationException) {
            if (peek) peeking.value = false
            scope.launch { progress.animateTo(0f, spring) }
            throw e
        }
    }
    return graphicsLayer {
        // Eased, so the screen behind shows from the first few millimetres of the swipe.
        val p = 1f - (1f - progress.value).let { it * it * it }
        if (p <= 0f) return@graphicsLayer
        val s = 1f - .1f * p
        scaleX = s
        scaleY = s
        translationX = (if (fromLeft) 1 else -1) * 8.dp.toPx() * p
        shape = RoundedCornerShape(32.dp * p)
        clip = true
    }
}
