package io.cleannotes.app

import android.content.Context
import android.content.ContextWrapper
import androidx.core.content.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile

private const val DAY = 24 * 60 * 60 * 1000L

/** Web counterpart: tests/folderSync.test.ts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FolderSyncTest {
    @get:Rule val tmp = TemporaryFolder()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val words = "abandon ".repeat(23) + "art"
    private val otherWords = "zoo ".repeat(23) + "vote"
    private val vectors = JSONObject(File("../../tests/fixtures/crypto-vectors.json").readText()).getJSONObject("folder")

    private var writes = 0
    private var onWrite: () -> Unit = {}

    private inner class DirFolder(val root: File) : SyncFolder {
        private fun entry(f: File) = FolderEntry(f.name, f.length(), f.lastModified(), f.isDirectory)
        override fun list(dir: String): List<FolderEntry> {
            if (!root.exists()) throw SyncError("gone")
            return File(root, dir).listFiles().orEmpty().map(::entry)
        }
        override fun open(path: String) = File(root, path).takeIf { it.exists() }?.inputStream()
        override fun write(path: String, block: (OutputStream) -> Unit): FolderEntry {
            val f = File(root, path)
            f.parentFile!!.mkdirs()
            f.outputStream().use(block)
            writes++
            onWrite()
            return entry(f)
        }
        override fun remove(path: String) { File(root, path).delete() }
    }

    private val dir by lazy { tmp.newFolder("Sheaf Notes") }
    private val folder by lazy { DirFolder(dir) }
    private fun file(path: String) = File(dir, path)
    private fun put(path: String, data: ByteArray) = file(path).run { parentFile!!.mkdirs(); writeBytes(data) }
    private fun sealed(path: String, plain: ByteArray, with: String = words) = put(path, java.io.ByteArrayOutputStream().also { out ->
        Crypto.EncryptingOutputStream(out, with, Crypto.WORD_ITERATIONS, name = path).use { it.write(plain) }
    }.toByteArray())

    /** Its own preferences, files and database, so several devices can share one test. */
    private inner class Device(val id: String) : ContextWrapper(app) {
        override fun getSharedPreferences(name: String, mode: Int) = app.getSharedPreferences("$id-$name", mode)
        override fun getFilesDir() = File(app.filesDir, id).apply { mkdirs() }
        val db = Room.inMemoryDatabaseBuilder(app, AppDb::class.java).build()
        val dao = db.dao()
        val prefs = getSharedPreferences("sync", MODE_PRIVATE).apply { edit { putString("device", id) } }
        val sync = Sync(this, db)
        val folderSync = FolderSync(this, db, sync)
        val blobs = File(filesDir, "blobs")
        suspend fun pass() = folderSync.pass(folder, words)
        suspend fun add(vararg notes: JSONObject) = notes.forEach { dao.put(noteRow(it)) }
        /** As if the unused files it knows of were first seen this many days ago. */
        fun unusedFor(days: Int) {
            val unused = JSONObject(prefs.getString("unused", null) ?: "{}")
            unused.keys().asSequence().toList().forEach { unused.put(it, System.currentTimeMillis() - days * DAY) }
            prefs.edit { putString("unused", unused.toString()) }
        }
        suspend fun titles() = dao.allNotes().map { it.title }.sorted()
        suspend fun attach(table: String, id: String, bytes: String, time: Long = System.currentTimeMillis()) {
            File(blobs, id).writeText(bytes)
            val meta = JSONObject().put("id", id).put("name", "holiday-photo").put("size", bytes.length).put("createdAt", time)
            if (table == "images") meta.put("type", "image/png").put("width", 1).put("height", 1)
            else meta.put("pageCount", 1).put("pageTexts", JSONArray(listOf("page text"))).put("thumb", "data:x").put("encrypted", false)
            dao.put(AttachmentRow(id, table, time, meta.toString()))
        }
    }

    private val devices = mutableListOf<Device>()
    private fun device(id: String) = Device(id).also(devices::add)
    @After fun close() = devices.forEach { it.db.close() }

    private fun note(id: String, title: String = id, time: Long = 1000, vararg blocks: JSONObject) = JSONObject()
        .put("id", id).put("title", title).put("text", "").put("tags", JSONArray()).put("updatedAt", time)
        .put("content", JSONObject().put("type", "doc").put("content", JSONArray(blocks.toList())))
    private fun image(id: String) = JSONObject().put("type", "noteImage").put("attrs", JSONObject().put("imageId", id))
    private fun pdf(id: String) = JSONObject().put("type", "pdfAttachment").put("attrs", JSONObject().put("fileId", id))
    private fun failsWith(text: String, block: suspend () -> Unit) {
        val e = assertThrows(SyncError::class.java) { runBlocking { block() } }
        assertTrue(e.message, text in e.message!!)
    }

    @Test fun tellsFoldersApart() {
        val a = device("a")
        put(".stfolder", byteArrayOf())
        put("desktop.ini", byteArrayOf())
        assertEquals(FolderState.EMPTY, a.folderSync.inspect(folder))
        put("notes-x.sheafenc.tmp", byteArrayOf())
        assertEquals(FolderState.OTHER, a.folderSync.inspect(folder))
        put("notes-x.sheafenc.drivecraft", byteArrayOf())
        assertEquals(FolderState.ONLINE, a.folderSync.inspect(folder))
        put("notes-x.sheafenc", byteArrayOf())
        assertEquals(FolderState.SYNCED, a.folderSync.inspect(folder))
    }

    @Test fun checksTheWords() = runBlocking {
        val a = device("a")
        a.pass()
        assertTrue(a.folderSync.wordsFit(folder, words))
        assertFalse(a.folderSync.wordsFit(folder, otherWords))
    }

    @Test fun movesNotesNotebooksImagesAndPdfs() = runBlocking {
        val (a, b) = device("a") to device("b")
        val sent = note("n1", "Καλημέρα", 1000, image("img1"), pdf("pdf1"))
        a.add(sent)
        a.dao.put(NotebookRow("nb1", "Work", 6, """{"id":"nb1","name":"Work","createdAt":5,"updatedAt":6}"""))
        a.attach("images", "img1", "pixels", 7)
        a.attach("files", "pdf1", "%PDF bytes", 8)
        a.pass()
        assertEquals(0, b.pass())
        assertEquals(noteRow(sent), b.dao.noteOnce("n1"))
        assertEquals("Work", b.dao.notebookOnce("nb1")!!.name)
        assertEquals(a.dao.attachments().toSet(), b.dao.attachments().toSet())
        assertEquals("pixels", File(b.blobs, "img1").readText())
        assertEquals("%PDF bytes", File(b.blobs, "pdf1").readText())
    }

    @Test fun keepsBothLibrariesWhenJoining() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("one"))
        b.add(note("two"))
        a.pass(); b.pass(); a.pass()
        assertEquals(listOf("one", "two"), a.titles())
        assertEquals(listOf("one", "two"), b.titles())
    }

    @Test fun settlesEditsAndDeletesAndAnOldFileBringsNothingBack() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("n", "first", 1000))
        a.attach("images", "img1", "x", 1)
        a.pass(); b.pass()
        b.add(note("n", "older edit", 1001))
        a.add(note("n", "newer edit", 1002, image("img1")))
        b.pass(); a.pass(); b.pass()
        assertEquals(listOf("newer edit"), a.titles())
        assertEquals(listOf("newer edit"), b.titles())
        assertTrue(File(b.blobs, "img1").exists())

        val old = file("notes-b.sheafenc").readBytes()
        a.dao.deleteNoteNow("n")
        a.dao.put(TombstoneRow("n", "notes", 2000))
        a.pass(); b.pass()
        assertEquals(emptyList<String>(), b.titles())
        assertFalse("its image goes too", File(b.blobs, "img1").exists())
        put("notes-b.sheafenc", old)
        a.pass()
        assertEquals(emptyList<String>(), a.titles())
    }

    @Test fun writesNothingWhenNothingChanged() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("one", blocks = arrayOf(image("img1"))))
        a.attach("images", "img1", "x")
        b.add(note("two"))
        repeat(2) { a.pass(); b.pass() }
        val before = writes
        repeat(2) { a.pass(); b.pass() }
        assertEquals(before, writes)
    }

    @Test fun readsAChangedFileWithAnOlderTime() = runBlocking {
        val (a, b) = device("a") to device("b")
        b.add(note("n", "first", 1000))
        b.pass(); a.pass()
        val size = file("notes-b.sheafenc").length()
        b.add(note("n", "later", 2000))
        // The random salt changes the header's length a little; this needs a file of the same size.
        do {
            b.prefs.edit { remove("hash") }
            b.pass()
        } while (file("notes-b.sheafenc").length() != size)
        file("notes-b.sheafenc").setLastModified(5000)
        a.pass()
        assertEquals(listOf("later"), a.titles())
    }

    @Test fun skipsAHalfCopiedNotesFileAndReadsItOnceWhole() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("mine"))
        b.add(note("theirs"))
        b.pass()
        val whole = file("notes-b.sheafenc").readBytes()
        put("notes-b.sheafenc", whole.copyOf(whole.size - 10))
        assertEquals(1, a.pass())
        assertEquals(listOf("mine"), a.titles())
        put("notes-b.sheafenc", whole)
        assertEquals(0, a.pass())
        assertEquals(listOf("mine", "theirs"), a.titles())
    }

    @Test fun countsFilesThatOpenButHoldSomethingElseAsUnread() = runBlocking {
        val a = device("a")
        sealed("notes-c.sheafenc", """{"format":"other"}""".toByteArray())
        sealed("notes-d.sheafenc", """{"format":"clean-notes-backup","notes":[{"id":"x"}],"notebooks":[]}""".toByteArray())
        val head = """{"table":"images","data":{"id":"another","type":"image/png"}}""".toByteArray()
        sealed("files/img1.sheafenc", java.nio.ByteBuffer.allocate(4).putInt(head.size).array() + head + "png".toByteArray())
        a.add(note("n", blocks = arrayOf(image("img1"))))
        assertEquals(3, a.pass())
        assertEquals(emptyList<AttachmentRow>(), a.dao.attachments())
        assertEquals(emptyList<File>(), a.blobs.listFiles()!!.toList())
    }

    @Test fun fetchesAnImageThatArrivesLate() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("n", blocks = arrayOf(image("img1"))))
        // Three encrypted chunks: reading looks one ahead, so a shorter cut-off file fails before anything is written.
        val pixels = "pixels".repeat(400_000)
        a.attach("images", "img1", pixels)
        a.pass()
        val image = file("files/img1.sheafenc").readBytes()
        put("files/img1.sheafenc", image.copyOf(image.size - 1))
        assertEquals(1, b.pass())
        assertEquals("nothing half-written stays", emptyList<File>(), b.blobs.listFiles()!!.toList())
        file("files/img1.sheafenc").delete()
        assertEquals(0, b.pass())
        assertEquals(emptyList<AttachmentRow>(), b.dao.attachments())
        put("files/img1.sheafenc", image)
        assertEquals(0, b.pass())
        assertEquals(pixels, File(b.blobs, "img1").readText())
    }

    @Test fun rejectsSwappedAttachments() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("n", blocks = arrayOf(image("a1"), image("b1"))))
        a.attach("images", "a1", "one")
        a.attach("images", "b1", "two")
        a.pass()
        val one = file("files/a1.sheafenc").readBytes()
        put("files/a1.sheafenc", file("files/b1.sheafenc").readBytes())
        put("files/b1.sheafenc", one)
        assertEquals(2, b.pass())
        assertEquals(emptyList<AttachmentRow>(), b.dao.attachments())
    }

    @Test fun ignoresConflictCopies() = runBlocking {
        val (a, b) = device("a") to device("b")
        b.add(note("theirs"))
        b.pass()
        val copy = file("notes-b.sheafenc").readBytes()
        file("notes-b.sheafenc").delete()
        put("notes-b (1).sheafenc", copy)
        put("notes-b.sync-conflict-1.sheafenc", copy)
        assertEquals(0, a.pass())
        assertEquals(emptyList<String>(), a.titles())
    }

    @Test fun carriesALockedNotesPdfAndKeepsItsFile() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("n").put("locked", JSONObject().put("v", 1)).put("fileIds", JSONArray(listOf("p1"))))
        a.attach("files", "p1", "%PDF")
        a.pass(); b.pass()
        assertEquals("%PDF", File(b.blobs, "p1").readText())
        for (d in listOf(a, b)) {
            d.unusedFor(8)
            d.pass()
            assertTrue(file("files/p1.sheafenc").exists())
        }
    }

    @Test fun cleansUpFilesOnlyAfter7DaysUnusedAndOnlyWhenEveryNotesFileWasRead() = runBlocking {
        val a = device("a")
        a.pass()
        for (name in listOf("old", "old (1)")) put("files/$name.sheafenc", byteArrayOf(1))
        file("files/old.sheafenc").setLastModified(System.currentTimeMillis() - 30 * DAY)
        a.pass()
        a.unusedFor(6)
        a.pass()
        assertTrue(file("files/old.sheafenc").exists())
        a.unusedFor(8)
        put("notes-c.sheafenc", byteArrayOf(1))
        a.pass()
        assertTrue(file("files/old.sheafenc").exists())
        file("notes-c.sheafenc").delete()
        put("notes-c.sheafenc.drivecraft", byteArrayOf())
        a.pass()
        assertTrue(file("files/old.sheafenc").exists())
        file("notes-c.sheafenc.drivecraft").delete()
        a.pass()
        assertEquals(setOf("old (1).sheafenc"), file("files").list()!!.toSet())
    }

    @Test fun startsThe7DaysAgainWhenAFileWasUsedInBetween() = runBlocking {
        val a = device("a")
        put("files/img1.sheafenc", byteArrayOf(1))
        a.pass()
        a.unusedFor(8)
        a.add(note("n", time = 1000, blocks = arrayOf(image("img1"))))
        a.pass()
        a.add(note("n", time = 2000))
        a.pass()
        assertTrue(file("files/img1.sheafenc").exists())
    }

    @Test fun readsSameSizeFilesEveryTimeWhenTheStorageGivesNoTimes() = runBlocking {
        val (a, b) = device("a") to device("b")
        b.add(note("n", "first", 1000))
        b.pass()
        file("notes-b.sheafenc").setLastModified(0)
        a.pass()
        val size = file("notes-b.sheafenc").length()
        b.add(note("n", "later", 2000))
        do {
            b.prefs.edit { remove("hash") }
            b.pass()
        } while (file("notes-b.sheafenc").length() != size)
        file("notes-b.sheafenc").setLastModified(0)
        a.pass()
        assertEquals(listOf("later"), a.titles())
    }

    @Test fun repairsAWrongCleanUp() = runBlocking {
        val a = device("a")
        a.add(note("n", blocks = arrayOf(image("img1"))))
        a.attach("images", "img1", "x")
        a.pass()
        file("files/img1.sheafenc").delete()
        a.pass()
        assertTrue(file("files/img1.sheafenc").exists())
    }

    @Test fun settlesWhenTwoDevicesShareOneId() = runBlocking {
        val (a, b, c) = Triple(device("a"), device("b"), device("c"))
        listOf(a, b).forEach { it.prefs.edit { putString("device", "same") } }
        a.add(note("one"))
        b.add(note("two"))
        b.pass()
        val onlyTwo = file("notes-same.sheafenc").readBytes()
        a.pass(); b.pass()
        assertEquals(listOf("one", "two"), a.titles())
        assertEquals(listOf("one", "two"), b.titles())
        put("notes-same.sheafenc", onlyTwo)
        a.pass(); c.pass()
        assertEquals(listOf("one", "two"), c.titles())
        b.pass(); a.pass()
        val before = writes
        repeat(2) { a.pass(); b.pass() }
        assertEquals(before, writes)
    }

    @Test fun writesItsOwnFileAgainWhenDamagedOrRemoved() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("mine"))
        a.pass()
        put("notes-a.sheafenc", "damaged".toByteArray())
        assertEquals(0, a.pass())
        b.pass()
        assertEquals(listOf("mine"), b.titles())
        file("notes-a.sheafenc").delete()
        a.pass()
        assertTrue(file("notes-a.sheafenc").exists())
    }

    @Test fun keepsNamesAndTextOutOfTheFolder() = runBlocking {
        val a = device("a")
        a.add(note("n", "Secret title", blocks = arrayOf(image("img1"))))
        a.attach("images", "img1", "x")
        a.pass()
        for (path in listOf("notes-a.sheafenc", "files/img1.sheafenc")) {
            val text = String(file(path).readBytes(), Charsets.ISO_8859_1)
            assertFalse("Secret title" in text || "holiday-photo" in text)
        }
    }

    @Test fun leavesOutFilesOver200MbAndSaysSo() = runBlocking {
        val a = device("a")
        a.add(note("n", blocks = arrayOf(pdf("big"))))
        a.attach("files", "big", "x")
        RandomAccessFile(File(a.blobs, "big"), "rw").use { it.setLength(MAX_UPLOAD + 1) }
        a.pass()
        assertFalse(file("files/big.sheafenc").exists())
        assertTrue(file("notes-a.sheafenc").exists())
        ShadowLooper.idleMainLooper()
        assertTrue("over 200 MB" in ShadowToast.getTextOfLatestToast())
    }

    @Test fun stopsWhenTheFolderIsGoneOrSuddenlyEmpty() = runBlocking {
        val a = device("a")
        a.add(note("mine"))
        a.pass()
        val before = writes
        dir.deleteRecursively()
        failsWith("gone") { a.pass() }
        dir.mkdirs()
        put(".stfolder", byteArrayOf())
        failsWith("looks empty") { a.pass() }
        assertEquals(before, writes)
        assertEquals(listOf("mine"), a.titles())
    }

    @Test fun forgetsWhatAnUnfinishedRunSawOnceSyncIsTurnedOff() = runBlocking {
        val a = device("a")
        a.add(note("mine"))
        a.prefs.edit { putString("tree", "content://x/tree/one") }
        onWrite = { a.prefs.edit { remove("tree") } }
        a.pass()
        assertNull(a.prefs.getString("seen", null))
        assertNull(a.prefs.getString("hash", null))
    }

    @Test fun keepsFieldsItDoesNotKnow() = runBlocking {
        val (a, b) = device("a") to device("b")
        a.add(note("n").put("fromTheFuture", JSONObject().put("x", 1)))
        a.pass(); b.pass(); a.pass()
        assertEquals(1, JSONObject(b.dao.noteOnce("n")!!.raw).getJSONObject("fromTheFuture").getInt("x"))
    }

    @Test fun openTheWebsFiles() = runBlocking {
        val b = device("b")
        put("notes-web.sheafenc", Crypto.unb64(vectors.getString("notes")))
        put("files/img-1.sheafenc", Crypto.unb64(vectors.getString("image")))
        assertEquals(0, b.folderSync.pass(folder, vectors.getString("words")))
        val row = b.dao.noteOnce("note-web")!!
        assertEquals(listOf("Από τον υπολογιστή", "a / b", "nb-1", "work/clients", 2000L, true), listOf(row.title, row.text, row.notebookId, row.tags, row.updatedAt, row.pinned))
        assertEquals("Work", b.dao.notebookOnce("nb-1")!!.name)
        assertEquals(1500L, b.dao.diedAt("gone"))
        assertEquals("pixels", File(b.blobs, "img-1").readText())
        val image = JSONObject(b.dao.attachments().single().raw)
        assertEquals("image/png", image.getString("type"))
        assertEquals("photo.png", image.getString("name"))
    }
}
