package io.cleannotes.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.impl.WorkManagerImpl
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.Executors

private const val AUTHORITY = "test.documents"

/** Files under [base] as Android's own storage provider shows them. Ids are paths, so they change on a rename. */
class TestDocuments : DocumentsProvider() {
    companion object {
        lateinit var base: File
        var denied = false
        var onList: () -> Unit = {}
    }

    private val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_MIME_TYPE)

    private fun at(id: String): File {
        if (denied) throw SecurityException("No access")
        return File(base, id).also { if (!it.exists()) throw FileNotFoundException(id) }
    }
    private fun id(f: File) = f.relativeTo(base).path
    private fun rows(files: List<File>) = MatrixCursor(columns).apply {
        files.forEach { addRow(arrayOf(id(it), it.name, it.length(), it.lastModified(), if (it.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream")) }
    }
    private fun free(dir: File, name: String): File {
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        return generateSequence(0) { it + 1 }.map { File(dir, if (it == 0) name else "${name.take(dot)} ($it)${name.drop(dot)}") }.first { !it.exists() }
    }

    override fun onCreate() = true
    override fun queryRoots(projection: Array<out String>?) = MatrixCursor(emptyArray())
    override fun queryDocument(documentId: String, projection: Array<out String>?) = rows(listOf(at(documentId)))
    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?) = rows(at(parentDocumentId).listFiles()!!.toList()).also { onList() }
    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(at(documentId), ParcelFileDescriptor.parseMode(mode))
    override fun isChildDocument(parentDocumentId: String, documentId: String) = documentId.startsWith("$parentDocumentId/")
    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String) =
        id(free(at(parentDocumentId), displayName).also { if (mimeType == Document.MIME_TYPE_DIR) it.mkdir() else it.createNewFile() })
    override fun renameDocument(documentId: String, displayName: String): String {
        val from = at(documentId)
        return id(free(from.parentFile!!, displayName).also { check(from.renameTo(it)) })
    }
    override fun deleteDocument(documentId: String) { at(documentId).deleteRecursively() }
}

/** Robolectric calls the old form of query(), which a DocumentsProvider refuses; this passes it on in the new one. */
class Documents : ContentProvider() {
    private val docs = TestDocuments()
    override fun attachInfo(context: Context, info: ProviderInfo) {
        super.attachInfo(context, info)
        docs.attachInfo(context, info)
    }
    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?) = docs.query(uri, projection, null, null)
    override fun call(method: String, arg: String?, extras: Bundle?) = docs.call(method, arg, extras)
    override fun openFile(uri: Uri, mode: String) = docs.openFile(uri, mode)
    override fun getType(uri: Uri) = docs.getType(uri)
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TreeFolderTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val queue = Executors.newSingleThreadExecutor()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDb::class.java).build()
    private val sync = Sync(context, db)
    private val words = "abandon ".repeat(23) + "art"

    private fun tree(name: String): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, name)
    private fun file(path: String) = File(TestDocuments.base, path)
    private fun text(path: String) = file(path).readText()
    private fun TreeFolder.put(path: String, text: String) = write(path) { it.write(text.toByteArray()) }

    @Before fun start() {
        TestDocuments.base = tmp.root
        TestDocuments.denied = false
        TestDocuments.onList = {}
        tmp.newFolder("one")
        tmp.newFolder("two")
        Robolectric.buildContentProvider(Documents::class.java).create(ProviderInfo().apply {
            authority = AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        })
        // Its own one per test, as the shared one outlives the test that made it. Workers are queued but never run.
        WorkManagerImpl.setDelegate(WorkManagerImpl(context, Configuration.Builder().setExecutor { }.setTaskExecutor(queue).build()))
    }

    @After fun close() {
        queue.shutdown()
        WorkManagerImpl.setDelegate(null)
        db.close()
    }

    @Test fun writesReadsAndReplacesFiles() {
        val folder = TreeFolder(context, tree("one"))
        assertEquals("one", folder.name())
        assertEquals(emptyList<FolderEntry>(), folder.list("files"))
        folder.put("files/a.sheafenc", "first")
        folder.put("notes-a.sheafenc", "one")
        val entry = folder.put("notes-a.sheafenc", "longer")
        assertEquals(listOf("notes-a.sheafenc", 6L, file("one/notes-a.sheafenc").lastModified()), listOf(entry.name, entry.size, entry.modified))
        assertEquals(setOf("files", "notes-a.sheafenc"), file("one").list()!!.toSet())

        val again = TreeFolder(context, tree("one"))
        assertEquals(mapOf("files" to true, "notes-a.sheafenc" to false), again.list("").associate { it.name to it.directory })
        assertEquals("longer", again.open("notes-a.sheafenc")!!.reader().readText())
        assertEquals("first", again.open("files/a.sheafenc")!!.reader().readText())
        assertNull(again.open("files/b.sheafenc"))
        again.put("files/b.sheafenc", "second")
        again.remove("files/a.sheafenc")
        again.remove("files/a.sheafenc")
        assertEquals(listOf("b.sheafenc"), again.list("files").map { it.name })
    }

    @Test fun clearsAnUnfinishedWriteAndKeepsTheOldFileWhenOneFails() {
        file("one/notes-a.sheafenc.tmp").writeText("left over")
        val folder = TreeFolder(context, tree("one"))
        folder.put("notes-a.sheafenc", "old")
        assertThrows(IOException::class.java) { folder.write("notes-a.sheafenc") { throw IOException("full") } }
        assertEquals("old", text("one/notes-a.sheafenc"))
        assertEquals(listOf("notes-a.sheafenc"), file("one").list()!!.toList())
    }

    @Test fun neverLeavesACopyWhenTheFileAppearedMeanwhile() {
        val folder = TreeFolder(context, tree("one"))
        folder.list("")
        file("one/notes-a.sheafenc").writeText("arrived")
        assertThrows(IOException::class.java) { folder.put("notes-a.sheafenc", "mine") }
        assertEquals(listOf("notes-a.sheafenc"), file("one").list()!!.toList())
        assertEquals("arrived", text("one/notes-a.sheafenc"))
    }

    @Test fun saysSoWhenTheFolderIsGoneOrClosed() {
        val folder = TreeFolder(context, tree("missing"))
        assertTrue("can't be opened" in assertThrows(SyncError::class.java) { folder.list("") }.message!!)
        assertFalse(file("missing").exists())
        TestDocuments.denied = true
        assertTrue("can't be opened" in assertThrows(SyncError::class.java) { TreeFolder(context, tree("one")).list("") }.message!!)
    }

    // ---- Turning it on, moving and off ----

    private fun failsWith(text: String, block: suspend () -> Unit) {
        val e = assertThrows(SyncError::class.java) { runBlocking { block() } }
        assertTrue(e.message, text in e.message!!)
    }
    private fun held() = context.contentResolver.persistedUriPermissions.map { it.uri }
    private fun networks() = WorkManager.getInstance(context).getWorkInfos(WorkQuery.fromStates(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING)).get().map { it.constraints.requiredNetworkType }.toSet()

    @Test fun syncsMovesAndTurnsOff() = runBlocking {
        db.dao().put(noteRow(JSONObject().put("id", "n").put("title", "t").put("updatedAt", 5).put("tags", JSONArray()).put("content", JSONObject().put("type", "doc"))))
        sync.useFolder(tree("one"), words)
        assertTrue(sync.paired.value)
        assertEquals(listOf("one", words, listOf(tree("one"))), listOf(sync.folder.value, sync.folderWords(), held()))
        assertEquals("no network needed", setOf(NetworkType.NOT_REQUIRED), networks())
        sync.run()
        assertTrue(sync.syncedAt.value > 0)
        val own = file("one").list()!!.single()
        assertTrue(own, Regex("notes-[\\w-]{1,100}\\.sheafenc").matches(own))

        file("one/notes-half.sheafenc").writeText("half")
        sync.run()
        assertEquals(1, sync.unread.value)

        sync.changeFolder(tree("two"))
        assertEquals(listOf("two", words, listOf(tree("two")), 0), listOf(sync.folder.value, sync.folderWords(), held(), sync.unread.value))
        sync.run()
        assertEquals(listOf(own), file("two").list()!!.toList())
        sync.changeFolder(tree("two"))
        assertEquals("choosing it again keeps access", listOf(tree("two")), held())

        sync.unpair()
        assertEquals(setOf("device"), prefs.all.keys)
        assertEquals(listOf(false, 0L, emptyList<Uri>(), null, null), listOf(sync.paired.value, sync.syncedAt.value, held(), sync.folder.value, sync.folderWords()))
        assertTrue(file("two/$own").exists())
        sync.useFolder(tree("two"), words)
        sync.run()
        assertEquals("the same device file", listOf(own), file("two").list()!!.toList())
        assertTrue("on after a restart too", Sync(context, db).paired.value)
    }

    @Test fun leavingDuringTheCheckTurnsNothingOn() = runBlocking {
        val setup = launch(start = CoroutineStart.LAZY) { sync.useFolder(tree("one"), words) }
        TestDocuments.onList = { setup.cancel() }
        setup.join()
        assertTrue(setup.isCancelled)
        assertEquals(emptyMap<String, Any>(), prefs.all)
        assertEquals(listOf(false, null, emptyList<Uri>()), listOf(sync.paired.value, sync.folder.value, held()))
    }

    @Test fun leavingOnceTheFolderIsSavedLeavesSyncFullyOn() = runBlocking {
        val setup = launch(start = CoroutineStart.LAZY) { sync.useFolder(tree("one"), words) }
        launch(Dispatchers.Unconfined) { sync.folder.first { it != null }; setup.cancel() }
        setup.join()
        assertTrue(setup.isCancelled)
        assertTrue(sync.paired.value)
        assertEquals(setOf(NetworkType.NOT_REQUIRED), networks())
    }

    @Test fun refusesFoldersItCannotUse() {
        file("one/photo.jpg").writeText("x")
        failsWith("Choose an empty folder") { sync.useFolder(tree("one"), words) }
        file("one/photo.jpg").delete()
        file("one/notes-x.sheafenc.drivecraft").writeText("")
        failsWith("only online") { sync.useFolder(tree("one"), words) }
        file("one/notes-x.sheafenc.drivecraft").delete()
        file("one/notes-x.sheafenc").writeText("other words")
        failsWith("don't match") { sync.useFolder(tree("one"), words) }
        assertFalse(sync.paired.value)
        assertEquals(emptyMap<String, Any>(), prefs.all)
        assertEquals(emptyList<Uri>(), held())

        runBlocking { sync.useFolder(tree("two"), words) }
        failsWith("don't match") { sync.changeFolder(tree("one")) }
        assertEquals(listOf("two", listOf(tree("two"))), listOf(sync.folder.value, held()))
    }

    @Test fun looksWithoutChangingAnything() = runBlocking {
        assertEquals(listOf("one", false), sync.lookAt(tree("one")).let { listOf(it.name, it.synced) })
        file("one/notes-x.sheafenc").writeText("x")
        assertEquals(true, sync.lookAt(tree("one")).synced)
        file("two/photo.jpg").writeText("x")
        failsWith("Choose an empty folder") { sync.lookAt(tree("two")) }
        assertEquals(emptyMap<String, Any>(), prefs.all)
        assertEquals(emptyList<Uri>(), held())
    }

    @Test fun tellsFolderAndServerCodesApart() {
        assertEquals(words, wordsInCode(JSONObject().put("words", words).toString()))
        failsWith("server code") { wordsInCode("{\"url\":\"https://example.com/\",\"token\":\"t\"}") }
        failsWith("aren't right") { wordsInCode(JSONObject().put("words", words.replace("art", "zoo")).toString()) }
        for (other in listOf("", "https://example.com", "{}")) failsWith("not a code from") { wordsInCode(other) }
        failsWith("folder code") { sync.pair(JSONObject().put("words", words).toString()) }
        assertFalse(sync.paired.value)
    }

    @Test fun usesAServerOrAFolderNeverBoth() {
        sync.pair("https://example.com", "t")
        assertEquals(setOf(NetworkType.CONNECTED), networks())
        failsWith("Turn off server sync first.") { sync.useFolder(tree("one"), words) }
        sync.unpair()
        runBlocking { sync.useFolder(tree("one"), words) }
        failsWith("Turn off folder sync first.") { sync.pair("https://example.com", "t") }
        assertNull(sync.address())
    }
}
