package io.cleannotes.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.PersistableBundle
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

private const val WRONG_WORDS = "Those words aren't right. Check the spelling and order."

/** The words in a code from Add a device. Throws SyncError for any other code. */
fun wordsInCode(code: String): String {
    val o = try { JSONObject(code) } catch (e: JSONException) { throw SyncError("That is not a code from Sheaf Notes.") }
    if (o.has("token")) throw SyncError("That is a server code. Use Connect to server.")
    if (!o.has("words")) throw SyncError("That is not a code from Sheaf Notes.")
    return Words.parse(o.optString("words")) ?: throw SyncError(WRONG_WORDS)
}

fun folderProblem(e: Exception): String {
    if (e is CancellationException) throw e
    if (e is SyncError) return e.message!!
    Log.e("CleanNotes", "Folder", e)
    return "That folder can't be opened. Choose another one."
}

/** Copies the words without showing them in Android's clipboard preview. */
fun copyWords(context: Context, words: String) {
    val clip = ClipData.newPlainText("Sync words", words)
    // The name of ClipDescription.EXTRA_IS_SENSITIVE, which exists from Android 13; older versions ignore it.
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

@Composable
fun CopyWordsButton(words: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    TextButton({ copyWords(context, words); copied = true }) { Text(if (copied) "Copied" else "Copy words") }
}

/** The 24 words, numbered down two columns. */
@Composable
fun WordGrid(words: String) = Row(Modifier.fillMaxWidth()) {
    words.split(" ").withIndex().chunked(12).forEach { column ->
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            column.forEach { (i, word) ->
                Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}", Modifier.widthIn(min = 20.dp).alignByBaseline(), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(word, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Turns on folder sync: the web's FolderSync.tsx as one screen. Sync stays off until the last step, so leaving early changes nothing. */
@Composable
fun FolderScreen(sync: Sync, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tree by rememberSaveable { mutableStateOf<Uri?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var joining by rememberSaveable { mutableStateOf(false) }
    // New words for an empty folder, shown before anything is written.
    var words by rememberSaveable { mutableStateOf<String?>(null) }
    var typed by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val attempt = { job: suspend () -> Unit ->
        busy = true
        error = null
        scope.launch {
            try {
                job()
            } catch (e: Exception) {
                error = folderProblem(e)
            } finally {
                busy = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) attempt {
            tree = null
            words = null
            val found = sync.lookAt(uri)
            name = found.name
            joining = found.synced
            tree = uri
        }
    }
    // MainActivity closes this screen and starts the first sync once sync is on.
    val turnOn = { read: () -> String -> attempt { sync.useFolder(tree!!, read()) } }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Use a folder") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_left), "Back") } },
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).imePadding().fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp).wrapContentWidth().widthIn(max = 640.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val problem = @Composable {
                error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
            }
            val again = @Composable {
                TextButton({ picker.launch(null) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Choose another folder") }
            }
            val fresh = words
            when {
                tree == null -> {
                    Text("Choose a folder on this phone. Another app, such as Syncthing, has to copy it in both directions. Sheaf Notes encrypts everything it puts there.")
                    problem()
                    Button({ picker.launch(null) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Checking…" else "Choose folder") }
                }
                joining -> {
                    Text("\"$name\" already has synced notes. On a device that syncs with it, open Settings → Sync → Add a device. Scan the code there, or type the 24 words.")
                    Button({
                        error = null
                        GmsBarcodeScanning.getClient(context).startScan()
                            .addOnSuccessListener { code -> turnOn { wordsInCode(code.rawValue.orEmpty()) } }
                            .addOnFailureListener { error = "The scanner is not available on this phone. Enter the words instead." }
                    }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Scan code") }
                    OutlinedTextField(
                        typed, { typed = it }, Modifier.fillMaxWidth(), label = { Text("The 24 words, in order") }, minLines = 3,
                        // A password keyboard, so it neither changes the words nor learns them.
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                    )
                    problem()
                    OutlinedButton({ turnOn { Words.parse(typed) ?: throw SyncError(WRONG_WORDS) } }, Modifier.fillMaxWidth(), enabled = !busy && typed.isNotBlank()) {
                        Text(if (busy) "Checking…" else "Turn on sync")
                    }
                    again()
                }
                fresh == null -> {
                    Text("No synced notes in \"$name\" yet. If another device already uses this folder, wait until its files arrive.")
                    problem()
                    Button({ words = Words.new() }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Start syncing here") }
                    again()
                }
                else -> {
                    Text("Save these 24 words", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    WordGrid(fresh)
                    Text("Anyone with these words and the folder can read your notes. Keep them in a password manager, not in the same cloud storage.")
                    Text("If you lose them and every device, the folder can't be opened.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    problem()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)) {
                        CopyWordsButton(fresh)
                        Button({ turnOn { fresh } }, enabled = !busy) { Text("I've saved them") }
                    }
                }
            }
        }
    }
}
