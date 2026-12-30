package io.cleannotes.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class SyncError(message: String) : Exception(message)

// Matches client_max_body_size in server/nginx-location.conf.
const val MAX_UPLOAD = 200L * 1024 * 1024

private const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** Same LWW rule as the web merge: newer edit wins, and a delete at or after the edit wins over it. */
fun accepts(incoming: Long, current: Long?, diedAt: Long?) =
    (diedAt ?: -1) < incoming && (current == null || incoming > current)

private fun JSONObject.str(key: String) = if (isNull(key)) null else optString(key)
private fun JSONObject.long(key: String) = if (isNull(key)) null else optLong(key)

fun noteRow(n: JSONObject) = NoteRow(
    id = n.getString("id"),
    title = n.optString("title"),
    text = n.optString("text"),
    notebookId = n.str("notebookId"),
    kind = n.optString("kind", "note"),
    date = n.str("date"),
    pinned = n.optBoolean("pinned"),
    updatedAt = n.getLong("updatedAt"),
    trashedAt = n.long("trashedAt"),
    archivedAt = n.long("archivedAt"),
    raw = n.toString(),
    tags = n.optJSONArray("tags")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty().joinToString("\n"),
    parentId = n.str("parentId"),
)

/** Client for server/sync.mjs, mirroring serverSync() in src/lib/sync.ts, or sync through a folder; never both. */
class Sync(private val context: Context, private val db: AppDb) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val blobDir = File(context.filesDir, "blobs").apply { mkdirs() }
    private val dao = db.dao()
    private val lock = Mutex()
    private val warnedTooBig = mutableSetOf<String>()

    private val folderSync = FolderSync(context, db, this)

    /** On, through a server or a folder. */
    val paired = MutableStateFlow(prefs.contains("token") || prefs.contains("tree"))
    /** Files in the sync folder that could not be read on the last run. */
    val unread = MutableStateFlow(prefs.getInt("unread", 0))
    val syncedAt = MutableStateFlow(prefs.getLong("syncedAt", 0))

    /** Accepts the JSON from the web app's pairing QR code. */
    fun pair(qr: String) {
        val o = JSONObject(qr)
        if (o.has("words")) throw SyncError("That is a folder code. Use a folder instead.")
        pair(o.getString("url"), o.getString("token"))
    }

    fun pair(url: String, token: String) {
        if (prefs.contains("tree")) throw SyncError("Turn off folder sync first.")
        val base = url.trim().trimEnd('/') + "/"
        require(base.startsWith("https://")) { "The server address must start with https://" }
        require(token.isNotBlank()) { "The token is empty" }
        // -1, so rows that came from a server (savedAt 0) go to this one too, as after a server rebuild.
        prefs.edit { putString("url", base); putString("token", token.trim()); putLong("seq", 0); putLong("lastPushAt", -1) }
        paired.value = true
        SyncWorker.schedule(context)
    }

    fun address() = prefs.getString("url", null)

    /** Turns sync on through a folder. The caller starts the first sync. */
    suspend fun useFolder(tree: Uri, words: String) {
        if (prefs.contains("token")) throw SyncError("Turn off server sync first.")
        choose(tree, words)
    }

    /** Moves to another folder, or finds the same one again, with the same words and device id. */
    suspend fun changeFolder(tree: Uri) = choose(tree, folderWords()!!)

    /** The folder's name, or null when syncing with a server or not at all. */
    val folder = MutableStateFlow(prefs.getString("folder", null))
    fun folderWords() = prefs.getString("words", null)

    class Found(val name: String, val synced: Boolean)

    /** What a folder is called and whether devices already sync with it. Throws SyncError if it cannot be used. */
    suspend fun lookAt(tree: Uri) = withContext(Dispatchers.IO) { usable(TreeFolder(context, tree)) }

    private fun usable(folder: TreeFolder) = when (folderSync.inspect(folder)) {
        FolderState.ONLINE -> throw SyncError("The files in this folder are only online. Set the folder to stay on this device in your cloud app.")
        FolderState.OTHER -> throw SyncError("Choose an empty folder, or the one your other devices sync with.")
        FolderState.SYNCED -> Found(folder.name(), true)
        FolderState.EMPTY -> Found(folder.name(), false)
    }

    /** What to tell the user when [run] fails. */
    fun problem(e: Exception) = when {
        e is SyncError -> e.message!!
        folder.value != null -> "Sync failed. It will try again later."
        else -> "Sync failed. Check your connection."
    }

    /** Waits for a sync that is still going, so that one cannot save what it saw in the old folder. */
    private suspend fun choose(tree: Uri, words: String) = lock.withLock {
        withContext(Dispatchers.IO) {
            val chosen = TreeFolder(context, tree)
            val found = usable(chosen)
            if (found.synced && !folderSync.wordsFit(chosen, words)) throw SyncError("These words don't match this folder, or its files are still arriving.")
            // Leaving the screen stops it here. From here on nothing suspends, so sync is never left half on.
            ensureActive()
            context.contentResolver.takePersistableUriPermission(tree, FOLDER_ACCESS)
            prefs.getString("tree", null)?.toUri()?.let { if (it != tree) release(it) }
            prefs.edit {
                putString("tree", tree.toString()); putString("folder", found.name); putString("words", words)
                remove("seen"); remove("hash"); remove("unread"); remove("unused")
                if (!prefs.contains("device")) putString("device", UUID.randomUUID().toString())
            }
            folder.value = found.name
            unread.value = 0
            paired.value = true
            SyncWorker.schedule(context)
        }
    }

    private fun release(tree: Uri) = try {
        context.contentResolver.releasePersistableUriPermission(tree, FOLDER_ACCESS)
    } catch (_: SecurityException) {
        // Already taken away in Android's settings.
    }

    /** The device id stays, so turning folder sync on again reuses the same notes file. */
    fun unpair() {
        SyncWorker.cancel(context)
        val tree = prefs.getString("tree", null)
        val device = prefs.getString("device", null)
        prefs.edit { clear(); if (device != null) putString("device", device) }
        tree?.toUri()?.let(::release)
        paired.value = false
        folder.value = null
        syncedAt.value = 0
        unread.value = 0
    }

    /** Hands the sync to WorkManager, so it finishes after the app closes and waits for a network if there is none. */
    fun runInBackground() {
        if (paired.value) SyncWorker.now(context)
    }

    fun schedule() {
        if (paired.value) SyncWorker.soon(context)
    }

    suspend fun run() {
        while (lock.withLock { withContext(Dispatchers.IO) { if (prefs.contains("tree")) folderPass() else pass() } }) {}
    }

    /** False: a folder never needs a second round. */
    private suspend fun folderPass(): Boolean {
        val tree = prefs.getString("tree", null) ?: return false
        val stillOn = { prefs.getString("tree", null) == tree }
        val left = try {
            folderSync.pass(TreeFolder(context, tree.toUri()), folderWords()!!)
        } catch (e: SyncError) {
            // Turning sync off closes the folder under a run that is still going.
            if (stillOn()) throw e else return false
        }
        if (!stillOn()) return false
        val now = System.currentTimeMillis()
        prefs.edit { putInt("unread", left); putLong("syncedAt", now) }
        unread.value = left
        syncedAt.value = now
        return false
    }

    /** One sync round with a server. True when the server turned out rebuilt and a second round must send everything. */
    private suspend fun pass(): Boolean {
        val since = prefs.getLong("seq", 0)
        val pushFrom = prefs.getLong("lastPushAt", 0)
        // Read in one transaction with the start time, so no local write stamped before it can land after these reads.
        var startedAt = 0L
        var notes = emptyList<NoteRow>()
        var tombstones = emptyList<TombstoneRow>()
        var notebooks = emptyList<NotebookRow>()
        var files = emptyList<AttachmentRow>()
        db.withTransaction {
            startedAt = System.currentTimeMillis()
            notes = dao.notesSince(pushFrom)
            tombstones = dao.tombstonesSince(pushFrom)
            notebooks = dao.notebooksSince(pushFrom)
            // The server drops files no note uses, so each pushed note's own go along, in case they were dropped.
            files = dao.attachments().filter { a -> a.savedAt > pushFrom || notes.any { it.raw.contains(a.id) } }
        }
        // Skipped, so one file the server refuses does not stop every sync.
        val tooBig = files.filter { File(blobDir, it.id).length() > MAX_UPLOAD }
        warnTooBig(tooBig.map { it.id })
        files = files - tooBig.toSet()
        // Bytes go first, so no device ever sees a file record whose bytes are missing.
        for (f in files) {
            if (request("HEAD", "api/blob/${f.id}") != null) continue
            request("PUT", "api/blob/${f.id}", type = "application/octet-stream", upload = File(blobDir, f.id))
        }
        val out = notes.map {
            JSONObject().put("table", "notes").put("id", it.id).put("time", it.updatedAt).put("data", JSONObject(it.raw))
        } + files.map {
            JSONObject().put("table", it.tbl).put("id", it.id).put("time", it.time).put("data", JSONObject(it.raw))
        } + notebooks.map {
            JSONObject().put("table", "notebooks").put("id", it.id).put("time", it.time).put("data", JSONObject(it.raw))
        } + tombstones.map {
            JSONObject().put("table", "tombstones").put("id", it.id).put("time", it.deletedAt)
                .put("data", JSONObject().put("id", it.id).put("table", it.tbl).put("deletedAt", it.deletedAt))
        }
        val body = JSONObject().put("since", since).put("records", JSONArray(out)).toString()
        val res = JSONObject(String(request("POST", "api/sync", body.toByteArray(), "application/json") ?: throw SyncError("The sync server was not found.")))
        // A rebuilt or restored server has lost changes: send everything again and fetch all.
        // -1, since rows that came from the server have savedAt 0.
        val knownId = prefs.getString("serverId", null)
        prefs.edit { putString("serverId", res.optString("id")) }
        if ((!knownId.isNullOrEmpty() && knownId != res.optString("id")) || res.getLong("seq") < since) {
            prefs.edit { putLong("seq", 0); putLong("lastPushAt", -1) }
            return true
        }
        val records = res.getJSONArray("records").let { a -> List(a.length()) { a.getJSONObject(it) } }

        // Bytes first, like the web client: a PDF or image record is only kept once its file is here.
        val have = dao.attachmentIds().toSet()
        val attachments = records.filter { (it.getString("table") == "files" || it.getString("table") == "images") && it.getString("id") !in have }
            .mapNotNull { r ->
                val id = r.getString("id")
                val tmp = File(blobDir, "$id.tmp")
                request("GET", "api/blob/$id", saveTo = tmp) ?: return@mapNotNull null
                tmp.renameTo(File(blobDir, id))
                AttachmentRow(id, r.getString("table"), r.getLong("time"), r.getJSONObject("data").toString())
            }

        val merged = merge(
            records.filter { it.getString("table") == "notes" }.map { it.getJSONObject("data") },
            records.filter { it.getString("table") == "notebooks" }.map { it.getJSONObject("data") },
            records.filter { it.getString("table") == "tombstones" }.map { it.getJSONObject("data") },
            attachments,
        )
        // Only after deletes, as on the web: a file dropped from a note may come back with Undo.
        if (merged.deleted > 0) collectOrphans()
        val now = System.currentTimeMillis()
        // A backup import during this sync may have moved the marker back; keep that.
        val pushMarker = prefs.getLong("lastPushAt", 0).let { if (it >= pushFrom) startedAt else it }
        prefs.edit { putLong("seq", res.getLong("seq")); putLong("lastPushAt", pushMarker); putLong("syncedAt", now) }
        syncedAt.value = now
        return false
    }

    /** Says so once per file. */
    fun warnTooBig(ids: List<String>) {
        if (ids.map(warnedTooBig::add).any { it }) Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, "A PDF or image is over 200 MB, too large to sync. It stays on this device.", Toast.LENGTH_LONG).show()
        }
    }

    class MergeResult(val added: Int, val updated: Int, val deleted: Int, val oldest: Long)

    /**
     * Port of mergeSnapshot() in src/lib/backup.ts, for sync and backup import alike: per row the newer edit wins,
     * and a delete counts as an edit. `savedAt` marks rows as this device's to push (a backup's rows may be news to the server).
     */
    suspend fun merge(
        notes: List<JSONObject>,
        notebooks: List<JSONObject>,
        tombstones: List<JSONObject>,
        attachments: List<AttachmentRow>,
        savedAt: Long = 0,
    ): MergeResult = db.withTransaction {
        var added = 0
        var updated = 0
        var deleted = 0
        var oldest = Long.MAX_VALUE
        val have = dao.attachmentIds().toSet()
        attachments.forEach {
            if (it.id in have) return@forEach
            dao.put(it.copy(savedAt = savedAt))
            oldest = minOf(oldest, it.time)
        }
        val incoming = tombstones.filter { t -> t.getLong("deletedAt") > (dao.diedAt(t.getString("id")) ?: -1) }
        incoming.forEach {
            dao.put(TombstoneRow(it.getString("id"), it.getString("table"), it.getLong("deletedAt")))
            oldest = minOf(oldest, it.getLong("deletedAt"))
        }
        for (nb in notebooks) {
            val id = nb.getString("id")
            val time = nb.long("updatedAt") ?: nb.getLong("createdAt")
            if (!accepts(time, dao.notebookTime(id), dao.diedAt(id))) continue
            dao.put(NotebookRow(id, nb.optString("name"), time, nb.toString()))
            oldest = minOf(oldest, time)
        }
        for (n in notes) {
            val id = n.getString("id")
            val time = n.getLong("updatedAt")
            val current = dao.noteTime(id)
            if (!accepts(time, current, dao.diedAt(id))) continue
            if (current == null) added++ else updated++
            dao.put(noteRow(n).copy(savedAt = savedAt))
            oldest = minOf(oldest, time)
        }
        for (t in incoming) {
            val id = t.getString("id")
            val at = t.getLong("deletedAt")
            deleted += if (t.getString("table") == "notes") dao.deleteNote(id, at) else dao.deleteNotebook(id, at)
        }
        MergeResult(added, updated, deleted, oldest)
    }

    /** After an import: rows keep their old edit times, so notebooks and deletes (pushed by time) need the marker moved back. */
    fun pushAgainFrom(oldest: Long) {
        if (oldest <= prefs.getLong("lastPushAt", 0)) prefs.edit { putLong("lastPushAt", oldest - 1) }
    }

    /** Same as collectOrphanFiles() in src/lib/actions.ts: drops PDFs and images no note refers to, trashed ones included. */
    suspend fun collectOrphans() {
        // A file just added to a note is stored before the note is; give the note time to catch up.
        val before = System.currentTimeMillis() - 5 * 60_000
        val raws = dao.allRaw()
        val orphans = dao.attachments().filter { a -> a.time < before && raws.none { it.contains(a.id) } }.map { it.id }
        if (orphans.isEmpty()) return
        dao.deleteAttachments(orphans)
        orphans.forEach { File(blobDir, it).delete() }
    }

    /**
     * Returns the body, or null on 404. [upload] and [saveTo] stream a file each way, so a large PDF never sits in memory;
     * with [saveTo] the returned body is empty.
     */
    private fun request(method: String, path: String, body: ByteArray? = null, type: String? = null, upload: File? = null, saveTo: File? = null): ByteArray? {
        val base = prefs.getString("url", null) ?: throw SyncError("Not paired.")
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("Authorization", "Bearer ${prefs.getString("token", "")}")
            if (body != null || upload != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", type)
                c.setFixedLengthStreamingMode(upload?.length() ?: body!!.size.toLong())
                c.outputStream.use { out -> if (upload != null) upload.inputStream().use { it.copyTo(out) } else out.write(body!!) }
            }
            return when (c.responseCode) {
                200 -> c.inputStream.use { input ->
                    if (saveTo == null) input.readBytes() else ByteArray(0).also { saveTo.outputStream().use { input.copyTo(it) } }
                }
                404 -> null
                401 -> throw SyncError("The sync server did not accept the token.")
                else -> throw SyncError("The sync server answered ${c.responseCode}.")
            }
        } finally {
            c.disconnect()
        }
    }
}
