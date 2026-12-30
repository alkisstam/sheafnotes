package io.cleannotes.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.content.edit
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

class FolderEntry(val name: String, val size: Long, val modified: Long, val directory: Boolean)

/** The web's SyncFolder in src/lib/folderSync.ts. A path is a name, or `files/` and a name. */
interface SyncFolder {
    /** Empty without a `files` folder. Throws SyncError if the sync folder itself is missing. */
    fun list(dir: String): List<FolderEntry>
    /** Null if the file is gone. */
    fun open(path: String): InputStream?
    /** Creates `files` if needed, never the sync folder itself. */
    fun write(path: String, block: (OutputStream) -> Unit): FolderEntry
    fun remove(path: String)
}

private const val CLOSED = "The sync folder can't be opened. Choose it again."

/** A folder chosen in Android's file picker. */
class TreeFolder(context: Context, private val tree: Uri) : SyncFolder {
    private val resolver = context.contentResolver
    private val root = DocumentsContract.getTreeDocumentId(tree)
    /** Document ids by name, per listed folder: Android finds files by id, and looking one up means listing its folder. */
    private val known = mutableMapOf<String, MutableMap<String, String>>()

    private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private fun <T> access(block: () -> T): T = try { block() } catch (e: SecurityException) { throw SyncError(CLOSED) }

    /** Null when the document is gone. */
    private fun query(uri: Uri): List<Pair<String, FolderEntry>>? = access {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE)
        try {
            resolver.query(uri, columns, null, null, null)?.use { c ->
                List(c.count) {
                    c.moveToPosition(it)
                    c.getString(0) to FolderEntry(c.getString(1).orEmpty(), c.getLong(2), c.getLong(3), c.getString(4) == Document.MIME_TYPE_DIR)
                }
            }
        } catch (e: IllegalArgumentException) {
            // What the storage provider throws for a document that no longer exists.
            null
        }
    }

    fun name() = query(uri(root))?.firstOrNull()?.second?.name ?: throw SyncError(CLOSED)

    private fun ids(dir: String) = known[dir] ?: run { list(dir); known.getValue(dir) }

    private fun split(path: String) = path.substringBeforeLast('/', "") to path.substringAfterLast('/')

    override fun list(dir: String): List<FolderEntry> {
        val id = if (dir.isEmpty()) root else ids("")[dir]
        // A listed folder that cannot be read is not an empty one.
        val found = if (id == null) emptyList() else query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)) ?: throw SyncError(CLOSED)
        known[dir] = found.associateTo(mutableMapOf()) { (docId, e) -> e.name to docId }
        return found.map { it.second }
    }

    override fun open(path: String): InputStream? {
        val (dir, name) = split(path)
        val id = ids(dir)[name] ?: return null
        return access {
            try {
                resolver.openInputStream(uri(id))
            } catch (e: FileNotFoundException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
    }

    private fun create(parent: String, type: String, name: String) =
        DocumentsContract.createDocument(resolver, uri(parent), type, name)?.let(DocumentsContract::getDocumentId) ?: throw IOException("Could not create $name")

    private fun delete(id: String) {
        try {
            DocumentsContract.deleteDocument(resolver, uri(id))
        } catch (_: FileNotFoundException) {
        } catch (_: IllegalArgumentException) {
        }
    }

    /** Android adds "(1)" when the name is taken, so a file that arrived since the listing would leave a stray copy. */
    private fun named(id: String, name: String): FolderEntry {
        val entry = query(uri(id))?.firstOrNull()?.second
        if (entry?.name == name) return entry
        delete(id)
        throw IOException("$name could not be stored under its name")
    }

    override fun write(path: String, block: (OutputStream) -> Unit): FolderEntry = access {
        val (dir, name) = split(path)
        val parent = if (dir.isEmpty()) root else ids("").getOrPut(dir) { create(root, Document.MIME_TYPE_DIR, dir).also { named(it, dir) } }
        val files = ids(dir)
        val temp = "$name.tmp"
        files.remove(temp)?.let(::delete)
        val id = create(parent, "application/octet-stream", temp)
        try {
            (resolver.openOutputStream(uri(id), "wt") ?: throw IOException("Could not write $name")).use(block)
        } catch (e: Exception) {
            delete(id)
            throw e
        }
        // Renaming onto an existing file does not replace it. If this stops in between, the next run writes the file again.
        files.remove(name)?.let(::delete)
        val done = DocumentsContract.renameDocument(resolver, uri(id), name)?.let(DocumentsContract::getDocumentId) ?: id
        named(done, name).also { files[name] = done }
    }

    override fun remove(path: String) = access {
        val (dir, name) = split(path)
        ids(dir).remove(name)?.let(::delete) ?: Unit
    }
}

// ---- What a folder holds ----

enum class FolderState { SYNCED, ONLINE, EMPTY, OTHER }

// Exact names only, so the copies that cloud apps make of a file in conflict are never read.
private val ID = Regex("[\\w-]{1,100}")
private val NOTES = Regex("notes-[\\w-]{1,100}\\.sheafenc")
private val ATTACHMENT = Regex("([\\w-]{1,100})\\.sheafenc")
/** What some cloud apps leave in place of a notes file that is only online. The other two are unfinished writes. */
private val PLACEHOLDER = Regex("notes-[\\w-]{1,100}\\.sheafenc\\.(?!crswap$|tmp$).*")
private const val KEEP_UNUSED = 7 * 24 * 60 * 60 * 1000L

private fun stateOf(entries: List<FolderEntry>): FolderState {
    val visible = entries.filter { !it.name.startsWith(".") && it.name != "desktop.ini" }
    return when {
        visible.isEmpty() -> FolderState.EMPTY
        visible.any { !it.directory && NOTES.matches(it.name) } -> FolderState.SYNCED
        visible.any { PLACEHOLDER.matches(it.name) } -> FolderState.ONLINE
        else -> FolderState.OTHER
    }
}

/**
 * Sync through a folder that another app keeps the same on every device. Mirrors src/lib/folderSync.ts.
 * Each device writes only its own notes file, so two devices never write over each other.
 */
class FolderSync(context: Context, private val db: AppDb, private val sync: Sync) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val blobDir = File(context.filesDir, "blobs")
    private val dao = db.dao()

    fun inspect(folder: SyncFolder) = stateOf(folder.list(""))

    /** Whether these words open any notes file in the folder. */
    fun wordsFit(folder: SyncFolder, words: String) =
        folder.list("").any { !it.directory && NOTES.matches(it.name) && readNotes(folder, words, it.name) != null }

    private class NotesFile(val text: String, val notes: List<JSONObject>, val notebooks: List<JSONObject>, val tombstones: List<JSONObject>)

    /** Null if the file is gone, incomplete, or not one of ours. */
    private fun readNotes(folder: SyncFolder, words: String, name: String): NotesFile? = try {
        folder.open(name)?.use { input ->
            val text = Crypto.DecryptingInputStream(input.buffered(), words, name).reader().readText()
            val data = JSONObject(text)
            fun rows(key: String) = (data.optJSONArray(key) ?: JSONArray()).let { a -> List(a.length()) { a.getJSONObject(it) } }
            NotesFile(text, rows("notes"), rows("notebooks"), rows("tombstones"))
                .takeIf { data.optString("format") == "clean-notes-backup" && data.has("notes") && it.notes.all(::validNote) }
        }
    } catch (e: SyncError) {
        throw e
    } catch (e: Exception) {
        null
    }

    // ---- Attachment files: u32 length, JSON { table, data }, then the bytes. data is what server sync sends. ----

    private fun store(folder: SyncFolder, words: String, path: String, a: AttachmentRow) {
        val head = """{"table":"${a.tbl}","data":${a.raw}}""".toByteArray()
        folder.write(path) { out ->
            DataOutputStream(Crypto.EncryptingOutputStream(out, words, Crypto.WORD_ITERATIONS, name = path)).use { o ->
                o.writeInt(head.size)
                o.write(head)
                File(blobDir, a.id).inputStream().use { it.copyTo(o) }
            }
        }
    }

    /** Puts the bytes in place and returns the record, or null if the file is gone, incomplete, or another attachment. */
    private fun fetch(folder: SyncFolder, words: String, path: String, id: String): AttachmentRow? {
        val tmp = File(blobDir, "$id.tmp")
        return try {
            folder.open(path)?.use { input ->
                val data = DataInputStream(Crypto.DecryptingInputStream(input.buffered(), words, path))
                val record = JSONObject(String(ByteArray(data.readInt()).also(data::readFully)))
                val table = record.getString("table")
                val meta = record.getJSONObject("data")
                require((table == "files" || table == "images") && meta.getString("id") == id)
                // Reading to the end also checks the last chunk, so only a whole file is moved into place.
                tmp.outputStream().use { data.copyTo(it) }
                check(tmp.renameTo(File(blobDir, id)))
                AttachmentRow(id, table, meta.getLong("createdAt"), meta.toString())
            }
        } catch (e: SyncError) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            tmp.delete()
        }
    }

    // ---- One sync run ----

    private fun digest(text: String) = Crypto.b64(MessageDigest.getInstance("SHA-256").digest(text.toByteArray()))

    /** Only the first one: a note can hold the same words. */
    private fun withoutTime(text: String) = text.replaceFirst(Regex("\"exportedAt\":\\d+,"), "")

    /** Merges what other devices wrote, then writes what this one has that the folder lacks. Returns how many files could not be read. */
    suspend fun pass(folder: SyncFolder, words: String): Int {
        val tree = prefs.getString("tree", null)
        // Sync can be turned off during a run, which then must not leave behind what it saw.
        fun save(key: String, value: String) {
            if (prefs.getString("tree", null) == tree) prefs.edit { putString(key, value) }
        }
        val own = "notes-${prefs.getString("device", null)}.sheafenc"
        val seen = JSONObject(prefs.getString("seen", null) ?: "{}")
        fun mark(e: FolderEntry) = "${e.size} ${e.modified}"
        var hash = prefs.getString("hash", null)
        var unread = 0

        val root = folder.list("")
        // An unplugged drive or a fault can show a full folder as empty. Filling it again could hide the real files.
        if (stateOf(root) == FolderState.EMPTY && seen.length() > 0) {
            throw SyncError("The sync folder looks empty. If it shouldn't be, restart this device. Otherwise choose the folder again.")
        }

        val notesFiles = root.filter { !it.directory && NOTES.matches(it.name) }
        for (e in notesFiles) {
            // Some storage gives no time, which reads as 0. The size alone does not show every edit.
            if (e.modified > 0 && seen.optString(e.name) == mark(e)) continue
            val file = readNotes(folder, words, e.name)
            if (file == null) {
                // Its own file is simply written again.
                if (e.name == own) hash = null else unread++
                continue
            }
            val merged = sync.merge(file.notes, file.notebooks, file.tombstones, emptyList())
            if (merged.deleted > 0) sync.collectOrphans()
            // Someone else wrote it: a copy of this device's data with the same id. Compare with what the file holds now.
            if (e.name == own) hash = digest(withoutTime(file.text))
            seen.put(e.name, mark(e))
            save("seen", seen.toString())
        }
        val readAll = unread == 0 && root.none { PLACEHOLDER.matches(it.name) }

        // Sorted, so the same data always gives the same text.
        val (notes, notebooks, tombstones) = db.withTransaction {
            Triple(dao.allNotes().sortedBy { it.id }, dao.allNotebooks().sortedBy { it.id }, dao.allTombstones().sortedBy { it.id })
        }
        val used = notes.flatMap { noteFileIds(JSONObject(it.raw)) }.filter(ID::matches).toSet()
        val have = dao.attachments().filter { File(blobDir, it.id).exists() }.associateBy { it.id }
        val attachments = folder.list("files").filter { !it.directory && ATTACHMENT.matches(it.name) }
        val stored = attachments.map { it.name.removeSuffix(".sheafenc") }.toSet()
        val tooBig = mutableListOf<String>()
        for (id in used) {
            val path = "files/$id.sheafenc"
            val local = have[id]
            if (id in stored && local == null) {
                val row = fetch(folder, words, path, id)
                if (row == null) unread++ else sync.merge(emptyList(), emptyList(), emptyList(), listOf(row))
            } else if (id !in stored && local != null) {
                if (File(blobDir, id).length() > MAX_UPLOAD) tooBig += id else store(folder, words, path, local)
            }
        }
        sync.warnTooBig(tooBig)

        fun list(items: List<String>) = items.joinToString(",", "[", "]")
        val dead = tombstones.map { JSONObject().put("id", it.id).put("table", it.tbl).put("deletedAt", it.deletedAt).toString() }
        val text = """{"format":"clean-notes-backup","version":3,"exportedAt":${System.currentTimeMillis()},""" +
            """"notes":${list(notes.map { it.raw })},"notebooks":${list(notebooks.map { it.raw })},"tombstones":${list(dead)},"files":[],"blobs":[],"images":[]}"""
        val now = digest(withoutTime(text))
        if (now != hash || notesFiles.none { it.name == own }) {
            val written = folder.write(own) { out ->
                Crypto.EncryptingOutputStream(out, words, Crypto.WORD_ITERATIONS, name = own).use { it.write(text.toByteArray()) }
            }
            seen.put(own, mark(written))
            save("seen", seen.toString())
        }
        save("hash", now)

        // Counted from when this device first saw it unused: a file's own time says nothing about notes that are still arriving.
        val since = JSONObject(prefs.getString("unused", null) ?: "{}")
        val unused = JSONObject()
        val time = System.currentTimeMillis()
        for (id in stored - used) {
            val first = since.optLong(id, time)
            if (readAll && first < time - KEEP_UNUSED) folder.remove("files/$id.sheafenc") else unused.put(id, first)
        }
        save("unused", unused.toString())
        return unread
    }
}
