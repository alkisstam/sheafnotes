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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

@Composable
fun SettingsScreen(app: App, onBack: () -> Unit, onConnect: () -> Unit) {
    val theme by app.theme.collectAsState()
    val webFonts by app.webFonts.collectAsState()
    val wallpaper by app.wallpaperColors.collectAsState()
    val paired by app.sync.paired.collectAsState()
    val syncedAt by app.sync.syncedAt.collectAsState()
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
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Section("Appearance") {
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                val themes = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
                Segments(themes.map { it.second }, themes.indexOfFirst { it.first == theme }) { app.setTheme(themes[it].first) }
                Text("Fonts", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
                Segments(listOf("Web fonts", "Phone fonts"), if (webFonts) 0 else 1) { app.setWebFonts(it == 0) }
                // Wallpaper colours exist from Android 12.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Text("Colors", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
                    Segments(listOf("Sheaf", "Wallpaper"), if (wallpaper) 1 else 0) { app.setWallpaperColors(it == 1) }
                }
            }
            Section("Sync") {
                if (paired) {
                    Text(app.sync.address().orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (syncedAt == 0L) "Not synced yet" else "Last synced ${ago(syncedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(enabled = !syncing, onClick = {
                            syncing = true
                            syncNote = null
                            scope.launch {
                                syncNote = try {
                                    app.sync.run()
                                    null
                                } catch (e: Exception) {
                                    if (e is SyncError) e.message else "Sync failed. Check your connection."
                                } finally {
                                    syncing = false
                                }
                            }
                        }) { Text(if (syncing) "Syncing…" else "Sync now") }
                        OutlinedButton(onClick = { app.sync.unpair() }) { Text("Disconnect") }
                    }
                    syncNote?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                } else {
                    Text("Notes stay on this phone. Connect to a Sheaf Notes server to keep your devices in step.")
                    FilledTonalButton(onClick = onConnect) { Text("Connect to server") }
                }
            }
            Section("Locked notes") {
                Text(
                    when (hasPassword) {
                        null -> ""
                        false -> "No password is set. Choose Lock note in a note's menu to set one."
                        else -> if (unlocked) "Unlocked for now." else "Locked."
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        hasPassword == false -> FilledTonalButton(onClick = { unlocking = true }) { Text("Set password") }
                        unlocked -> FilledTonalButton(onClick = { app.lock.lockNow() }) { Text("Lock now") }
                        else -> FilledTonalButton(onClick = { unlocking = true }) { Text("Unlock") }
                    }
                    if (hasPassword == true && app.lock.localVault() != null) OutlinedButton(onClick = { changing = true }) { Text("Change password") }
                }
                if (hasPassword == true) Choices(
                    "Lock again after the app is away for",
                    listOf(1 to "1 minute", 5 to "5 minutes", 15 to "15 minutes", 60 to "1 hour", 0 to "Only when I lock or the app restarts"), lockAfter,
                ) { app.lock.lockAfterMinutes = it; lockAfter = it }
                Text(
                    "Locked notes are encrypted with AES-256. Their titles, tags and notebooks stay visible, and their PDFs and images are not encrypted. If you forget the password, locked notes cannot be recovered.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Section("Reminders") {
                Choices("Delete completed reminders", listOf(0 to "Never", 7 to "After 7 days", 15 to "After 15 days", 30 to "After 30 days"), purge) { app.purgeDays = it; purge = it }
                Text(
                    "Completed reminders go to the Trash. To-dos in notes are left alone.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Section("Backup") {
                Text("One file with every note, notebook, PDF and image, in the web app's backup format. Importing merges: the newer edit of each note wins.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(enabled = !busy, onClick = { exporter.launch("sheaf-notes-backup-${dateKey()}.json") }) { Text("Export") }
                    OutlinedButton(enabled = !busy, onClick = { askExportPassword = true }) { Text("Export encrypted") }
                }
                OutlinedButton(enabled = !busy, onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }) { Text("Import") }
                Text(
                    "Encrypted backups use AES-256 with a key made from your password. Without the password they cannot be restored.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Section("Storage") {
                Text(storage, style = MaterialTheme.typography.bodyMedium)
                val version = remember { app.packageManager.getPackageInfo(app.packageName, 0).versionName }
                Text("Sheaf Notes $version", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        content()
    }
    HorizontalDivider()
}

/** A setting with its current choice under it; a tap lists the others. */
@Composable
private fun Choices(title: String, options: List<Pair<Int, String>>, picked: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 56.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(options.firstOrNull { it.first == picked }?.second.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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

/** A single choice as connected buttons: the picked one is tinted and rounds out. */
@Composable
fun Segments(labels: List<String>, picked: Int, onPick: (Int) -> Unit) =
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
