package io.cleannotes.app

import kotlinx.coroutines.Job
import androidx.compose.foundation.clickable
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.heightIn
import android.os.Build
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading

@Composable
fun SettingsScreen(app: App, onBack: () -> Unit, onConnect: () -> Unit, onFolder: () -> Unit) {
    val theme by app.theme.collectAsState()
    val webFonts by app.webFonts.collectAsState()
    val wallpaper by app.wallpaperColors.collectAsState()
    val paired by app.sync.paired.collectAsState()
    val syncedAt by app.sync.syncedAt.collectAsState()
    val folder by app.sync.folder.collectAsState()
    val unread by app.sync.unread.collectAsState()
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    var syncNote by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var message by remember { mutableStateOf<Job?>(null) }
    // Replaces the message on screen, so a result does not wait behind its own progress.
    val say = { text: String, duration: SnackbarDuration ->
        message?.cancel()
        message = scope.launch { snackbar.showSnackbar(text, duration = duration) }
    }
    val syncNow = {
        syncing = true
        syncNote = null
        scope.launch {
            syncNote = try {
                app.sync.run()
                null
            } catch (e: Exception) {
                app.sync.problem(e)
            } finally {
                syncing = false
            }
        }
    }
    var showWords by remember { mutableStateOf(false) }
    var folderNote by remember { mutableStateOf<String?>(null) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            folderNote = try {
                app.sync.changeFolder(uri)
                syncNow()
                null
            } catch (e: Exception) {
                folderProblem(e)
            }
        }
    }
    var busy by remember { mutableStateOf(false) }
    var storage by remember { mutableStateOf("") }

    LaunchedEffect(busy) {
        storage = withContext(Dispatchers.IO) {
            val db = listOf("", "-wal", "-shm").sumOf { app.getDatabasePath("clean-notes$it").length() }
            val blobs = File(app.filesDir, "blobs").listFiles().orEmpty().sumOf { it.length() }
            "Notes ${formatBytes(db)} · PDFs and images ${formatBytes(blobs)}"
        }
    }
    val backupJob = { what: String, job: suspend () -> String ->
        busy = true
        say("$what…", SnackbarDuration.Indefinite)
        scope.launch {
            val result = try {
                job()
            } catch (e: Throwable) {
                // OutOfMemoryError included: a huge file should fail with a message, not close the app.
                e.message ?: "That did not work."
            } finally {
                busy = false
            }
            say(result, SnackbarDuration.Long)
        }
    }
    // Held from the password dialog until the system's file dialog returns; memory only.
    var exportPassword by remember { mutableStateOf<String?>(null) }
    var askExportPassword by remember { mutableStateOf(false) }
    var encryptedImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backupJob("Exporting") { app.backup.export(uri); "Backup saved." }
    }
    val encryptedExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pw = exportPassword
        exportPassword = null
        if (uri != null && pw != null) backupJob("Exporting") { app.backup.export(uri, pw); "Encrypted backup saved." }
    }
    val summary = { r: Sync.MergeResult ->
        // Same summary as the web's import.
        if (r.added + r.updated + r.deleted == 0) "Nothing new: this device already has everything in that backup."
        else listOfNotNull(
            r.added.takeIf { it > 0 }?.let { "$it added" },
            r.updated.takeIf { it > 0 }?.let { "$it updated" },
            r.deleted.takeIf { it > 0 }?.let { "$it deleted" },
        ).joinToString(", ").replaceFirstChar { it.uppercase() } + "."
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            if (app.backup.isEncrypted(uri)) encryptedImport = uri
            else backupJob("Importing") { summary(app.backup.import(uri)) }
        }
    }
    var unlocking by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf(false) }
    var disconnecting by remember { mutableStateOf(false) }
    val unlocked by app.lock.unlocked.collectAsState()
    var lockAfter by remember { mutableIntStateOf(app.lock.lockAfterMinutes) }
    var purge by remember { mutableIntStateOf(app.purgeDays) }
    var hasPassword by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(unlocked) { hasPassword = app.lock.hasPassword() }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(
            title = { Text("Settings") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_left), "Back") } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 24.dp)
                .wrapContentWidth().widthIn(max = 640.dp),
        ) {
            // Same order as the web's settings.
            Section("Appearance") {
                val themes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                Picker("Theme", themes.map { it.second }, themes.indexOfFirst { it.first == theme }) { app.setTheme(themes[it].first) }
                Picker("Fonts", listOf("Web fonts", "Phone fonts"), if (webFonts) 0 else 1) { app.setWebFonts(it == 0) }
                // Wallpaper colours exist from Android 12.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Picker("Colors", listOf("Sheaf", "Wallpaper"), if (wallpaper) 1 else 0) { app.setWallpaperColors(it == 1) }
            }
            Section("Reminders", "Completed reminders go to the Trash. To-dos in notes are left alone.") {
                Choices("Delete completed reminders", R.drawable.ic_trash, listOf(0 to "Never", 7 to "After 7 days", 15 to "After 15 days", 30 to "After 30 days"), purge) { app.purgeDays = it; purge = it }
            }
            Section("Sync", if (folder != null) "\"Last synced\" is when this phone last read and wrote the folder. The app that copies it may still be working." else null) {
                if (paired) {
                    Item(
                        if (syncing) "Syncing…" else "Sync now", R.drawable.ic_refresh_cw,
                        syncNote ?: listOfNotNull(
                            folder?.let { "Syncing with the folder \"$it\"." },
                            if (syncedAt == 0L) "Not synced yet." else "Last synced ${ago(syncedAt)}.",
                            when (unread) { 0 -> null; 1 -> "1 file can't be read yet."; else -> "$unread files can't be read yet." },
                        ).joinToString(" "),
                        enabled = !syncing, failed = syncNote != null, onClick = { syncNow() },
                    )
                    if (folder != null) {
                        Item("Add a device", R.drawable.ic_plus, "Shows the 24 words the other device asks for.") { showWords = true }
                        Item("Change folder", R.drawable.ic_folder_input, folderNote, enabled = !syncing, failed = folderNote != null) { folderPicker.launch(null) }
                        Item("Turn off", R.drawable.ic_x) { disconnecting = true }
                    } else Item("Disconnect", R.drawable.ic_x, app.sync.address()) { disconnecting = true }
                } else {
                    Item("Connect to server", R.drawable.ic_refresh_cw, "Notes stay on this phone. Connect to a Sheaf Notes server to keep your devices in step.", onClick = onConnect)
                    Item("Use a folder", R.drawable.ic_folder_input, "Notes are encrypted. Another app, such as Syncthing, has to copy the folder in both directions.", onClick = onFolder)
                }
            }
            Section(
                "Locked notes",
                "Locked notes are encrypted with AES-256. Their titles, tags and notebooks stay visible, and their PDFs and images are not encrypted. If you forget the password, locked notes cannot be recovered.",
            ) {
                when {
                    hasPassword == false -> Item("Set password", R.drawable.ic_lock, "No password is set.") { unlocking = true }
                    unlocked -> Item("Lock now", R.drawable.ic_lock, "Unlocked for now.") { app.lock.lockNow() }
                    else -> Item("Unlock", R.drawable.ic_lock_open, "Locked.") { unlocking = true }
                }
                if (hasPassword == true && app.lock.localVault() != null) Item("Change password", R.drawable.ic_pencil) { changing = true }
                if (hasPassword == true) Choices(
                    "Lock again after the app is away for", R.drawable.ic_clock,
                    listOf(1 to "1 minute", 5 to "5 minutes", 15 to "15 minutes", 60 to "1 hour", 0 to "Only when I lock or the app restarts"), lockAfter,
                ) { app.lock.lockAfterMinutes = it; lockAfter = it }
            }
            Section("Backup") {
                Item("Export", R.drawable.ic_download, "One file with every note, notebook, PDF and image, in the web app's backup format.", enabled = !busy) { exporter.launch("sheaf-notes-backup-${dateKey()}.json") }
                Item("Export encrypted", R.drawable.ic_lock, "Encrypted backups use AES-256 with a key made from your password. Without the password they cannot be restored.", enabled = !busy) { askExportPassword = true }
                Item("Import", R.drawable.ic_file_input, "Importing merges: the newer edit of each note wins.", enabled = !busy) { importer.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }
            }
            Section("Storage") {
                val version = remember { app.packageManager.getPackageInfo(app.packageName, 0).versionName }
                Item(storage, R.drawable.ic_library, "Sheaf Notes $version")
            }
        }
    }
    if (disconnecting) AlertDialog(
        onDismissRequest = { disconnecting = false },
        title = { Text(if (folder != null) "Turn off folder sync?" else "Disconnect from server?") },
        text = {
            Text(
                if (folder != null) "This phone stops syncing. Your notes stay here and in the folder."
                else "This phone stops syncing. Your notes stay here and on the server. To sync again, you will need to pair this phone again.",
            )
        },
        confirmButton = { TextButton({ disconnecting = false; syncNote = null; folderNote = null; app.sync.unpair() }) { Text(if (folder != null) "Turn off" else "Disconnect", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ disconnecting = false }) { Text("Cancel") } },
    )
    if (showWords) app.sync.folderWords()?.let { words ->
        AlertDialog(
            onDismissRequest = { showWords = false },
            title = { Text("Add a device") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("On the other device, choose the same folder in Settings → Sync and enter these words.")
                    WordGrid(words)
                    Text("Anyone with these words and the folder can read your notes.")
                }
            },
            confirmButton = { TextButton({ showWords = false }) { Text("Done") } },
            dismissButton = { CopyWordsButton(words) },
        )
    }
    if (unlocking) UnlockDialog(app) { unlocking = false }
    if (changing) PasswordDialog(
        title = "Change password",
        body = "Locked notes stay locked. Other devices use the new password once they sync.",
        confirm = "Change",
        repeat = true,
        current = true,
        onSubmit = { pw, cur ->
            try {
                app.lock.changePassword(cur, pw)
                null
            } catch (e: Crypto.WrongPassword) {
                "The current password is not right."
            }
        },
        onDismiss = { changing = false },
    )
    if (askExportPassword) PasswordDialog(
        title = "Export encrypted backup",
        body = "The backup is encrypted with AES-256, using a key made from this password. Keep the password safe: without it the backup cannot be restored.",
        confirm = "Continue",
        repeat = true,
        onSubmit = { pw, _ ->
            exportPassword = pw
            encryptedExporter.launch("sheaf-notes-backup-${dateKey()}.sheafenc")
            null
        },
        onDismiss = { askExportPassword = false },
    )
    encryptedImport?.let { uri ->
        PasswordDialog(
            title = "Restore encrypted backup",
            body = "Enter the password this backup was encrypted with.",
            confirm = "Restore",
            onSubmit = { pw, _ ->
                try {
                    val r = app.backup.import(uri, pw)
                    say(summary(r), SnackbarDuration.Long)
                    null
                } catch (e: Crypto.WrongPassword) {
                    "Wrong password, or the file is damaged."
                }
            },
            onDismiss = { encryptedImport = null },
        )
    }
}

/** A titled group of rows that read as one block; [note] explains the whole group. */
@Composable
private fun Section(title: String, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(16.dp, 24.dp, 16.dp, 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
    if (note != null) Text(note, Modifier.padding(16.dp, 8.dp, 16.dp, 0.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** One row of a [Section]: what it is or does, with its state or an explanation under it. */
@Composable
private fun Item(title: String, icon: Int, note: String? = null, enabled: Boolean = true, failed: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraSmall).background(c.surfaceContainer)
            .then(if (onClick != null) Modifier.clickable(enabled, role = Role.Button, onClick = onClick) else Modifier)
            .alpha(if (enabled) 1f else .38f).heightIn(min = 56.dp).padding(16.dp, 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = c.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = if (failed) c.error else c.onSurfaceVariant)
        }
    }
}

@Composable
private fun Picker(title: String, labels: List<String>, picked: Int, onPick: (Int) -> Unit) =
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.extraSmall).padding(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Segments(labels, picked, MaterialTheme.colorScheme.background, onPick)
    }

/** A setting with its current choice under it; a tap lists the others. */
@Composable
private fun Choices(title: String, icon: Int, options: List<Pair<Int, String>>, picked: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Item(title, icon, options.firstOrNull { it.first == picked }?.second) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(value == picked, role = Role.RadioButton) { onPick(value); open = false }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(value == picked, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("Cancel") } },
    )
}

/** A single choice as connected buttons: the picked one is tinted and rounds out, the others are filled with [rest]. */
@Composable
fun Segments(labels: List<String>, picked: Int, rest: Color = Color.Unspecified, onPick: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        labels.forEachIndexed { i, label ->
            ToggleButton(
                i == picked, { onPick(i) }, Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(
                    containerColor = rest,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer, checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) { Text(label, maxLines = 1) }
        }
    }

@Composable
private fun SegmentsSample() = Surface { Column(Modifier.padding(16.dp)) { Segments(listOf("System", "Light", "Dark"), 1) {} } }

@Preview(name = "Segments light")
@Composable
private fun SegmentsLight() = SheafTheme(dark = false) { SegmentsSample() }

@Preview(name = "Segments dark")
@Composable
private fun SegmentsDark() = SheafTheme(dark = true) { SegmentsSample() }

@Preview(name = "Segments dynamic", wallpaper = Wallpapers.RED_DOMINATED_EXAMPLE)
@Composable
private fun SegmentsDynamic() = SheafTheme(dark = false, wallpaper = true) { SegmentsSample() }
