package io.cleannotes.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

// Same cases as the "tasks" block in tests/lib.test.ts.
class TasksTest {
    private fun task(id: String, text: String, checked: Boolean = false, due: String? = null, nested: JSONObject? = null): JSONObject {
        val para = JSONObject().put("type", "paragraph").put("content", if (text.isEmpty()) JSONArray() else JSONArray().put(JSONObject().put("type", "text").put("text", text)))
        return JSONObject().put("type", "taskItem")
            .put("attrs", JSONObject().put("id", id).put("checked", checked).put("due", due ?: JSONObject.NULL))
            .put("content", JSONArray().put(para).apply { if (nested != null) put(nested) })
    }
    private fun list(vararg items: JSONObject) = JSONObject().put("type", "taskList").put("content", JSONArray(items.toList()))
    private val doc = JSONObject().put("type", "doc").put("content", JSONArray().put(
        list(task("a", "Parent", false, "2026-01-01", list(task("b", "Child", true))), task("c", "")),
    ))
    private fun tasks(d: JSONObject) = extractTasks("n", "T", d)

    @Test fun extractsNestedTasksWithTheirOwnTextSkippingEmptyOnes() =
        assertEquals(listOf(Triple("a", "Parent", false), Triple("b", "Child", true)), tasks(doc).map { Triple(it.id, it.text, it.done) })

    @Test fun checksEveryTaskIncludingNestedOnes() {
        assertEquals(listOf(true, true), tasks(checkAllTasks(doc, true)).map { it.done })
        assertEquals(listOf(false, false), tasks(checkAllTasks(doc, false)).map { it.done })
        assertEquals(listOf(false, true), tasks(doc).map { it.done })
    }

    @Test fun patchesWithoutTouchingTheOriginal() {
        val next = patchTask(doc, "b", mapOf("checked" to false))
        assertEquals(false, tasks(next)[1].done)
        assertEquals(true, tasks(doc)[1].done)
    }

    @Test fun appendsToATrailingListOrCreatesOneReplacingAnEmptyDocument() {
        val joined = appendTask(doc, "z", "New", null)
        assertEquals(1, joined.getJSONArray("content").length())
        assertEquals("New", tasks(joined).last().text)
        val empty = appendTask(JSONObject("""{"type":"doc","content":[{"type":"paragraph"}]}"""), "z", "New", null)
        assertEquals("taskList", empty.getJSONArray("content").getJSONObject(0).getString("type"))
        val trailing = appendTask(JSONObject("""{"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"Hi"}]}]}"""), "z", "New", null)
        val types = trailing.getJSONArray("content").let { a -> List(a.length()) { a.getJSONObject(it).getString("type") } }
        assertEquals(listOf("paragraph", "taskList"), types)
    }

    @Test fun groupsByDueDate() {
        fun t(id: String, done: Boolean, due: String?) = TaskRef(id, "n", "", "x", done, due)
        val g = groupTasks(listOf(t("1", false, "2026-01-01"), t("2", false, "2026-01-02"), t("3", false, "2026-01-03"), t("4", false, null), t("5", true, "2026-01-01")), "2026-01-02")
        assertEquals(listOf(listOf("1"), listOf("2"), listOf("3"), listOf("4"), listOf("5")), listOf(g.overdue, g.today, g.upcoming, g.someday, g.done).map { l -> l.map { it.id } })
    }

    @Test fun docTextSeparatesBlocks() = assertEquals(
        "a\nx.pdf",
        docText(JSONObject("""{"type":"doc","content":[{"type":"paragraph","content":[{"type":"text","text":"a"}]},{"type":"pdfAttachment","attrs":{"name":"x.pdf"}}]}""")),
    )

    @Test fun duplicateGetsNewTaskIdsAndResets() {
        val src = JSONObject().put("title", "A").put("content", doc).put("notebookId", "nb").put("tags", JSONArray().put("x")).put("pinned", true).put("parentId", JSONObject.NULL).put("color", "soft-rose")
        var n = 0
        val copy = duplicated(src, "new", 5L) { "t${n++}" }
        assertEquals("A copy", copy.getString("title"))
        assertEquals(listOf("t0", "t1"), tasksOf(copy).map { it.id })
        assertEquals(3, n)
        assertEquals("a", tasks(doc)[0].id)
        assertEquals(false, copy.getBoolean("pinned"))
        assertEquals("soft-rose", copy.getString("color"))
        assertEquals(false, copy.has("parentId"))
    }
    private fun tasksOf(n: JSONObject) = tasks(n.getJSONObject("content"))

    @Test fun readsAndWritesReminders() {
        val added = appendTask(doc, "z", "Call", "2026-11-12", "09:30")
        assertEquals("09:30", tasks(added).last().remind)
        assertEquals(null, tasks(doc).first().remind)
    }

    @Test fun nextReminderIsTheEarliestOpenOneAfterTheGivenTime() {
        val utc = java.time.ZoneOffset.UTC
        val at = { d: String, t: String -> java.time.LocalDateTime.parse("${d}T$t").toInstant(utc).toEpochMilli() }
        var content = doc
        content = appendTask(content, "late", "Late", "2026-11-12", "10:00")
        content = appendTask(content, "soon", "Soon", "2026-11-12", "09:00")
        content = appendTask(content, "past", "Past", "2026-11-11", "09:00")
        content = appendTask(content, "notime", "No time", "2026-11-12")
        content = patchTask(appendTask(content, "done", "Done", "2026-11-12", "08:00"), "done", mapOf("checked" to true))
        val note = JSONObject().put("id", "n").put("title", "").put("content", content)
        val due = reminders(note, utc)
        assertEquals(listOf("late", "soon", "past"), due.map { it.key })
        assertEquals("Untitled", due.first().text)
        assertEquals(at("2026-11-12", "09:00"), nextReminder(due, at("2026-11-12", "07:00")))
        assertEquals(null, nextReminder(due, at("2026-11-12", "10:00")))
    }

    @Test fun aNoteHasItsOwnReminder() {
        val utc = java.time.ZoneOffset.UTC
        val note = JSONObject().put("id", "n").put("title", "Rent").put("content", doc).put("remindAt", "2026-11-20T18:30")
        val own = reminders(note, utc).single()
        assertEquals(Due("n", "n", "Rent", "Reminder", java.time.LocalDateTime.parse("2026-11-20T18:30").toInstant(utc).toEpochMilli()), own)
        assertEquals(emptyList<Due>(), reminders(note.put("remindAt", JSONObject.NULL), utc))
        assertEquals(null, noteRemindAt(JSONObject()))
    }

    private fun dt(s: String) = java.time.LocalDateTime.parse(s)

    @Test fun repeatsCountFromTheFirstTimeAndCatchUp() {
        assertEquals(dt("2026-02-28T09:00"), nextRepeat(dt("2026-01-31T09:00"), "monthly", dt("2026-02-01T00:00")))
        assertEquals(dt("2026-03-31T09:00"), nextRepeat(dt("2026-01-31T09:00"), "monthly", dt("2026-03-01T00:00")))
        assertEquals(dt("2026-02-28T08:00"), nextRepeat(dt("2024-02-29T08:00"), "yearly", dt("2026-01-01T00:00")))
        assertEquals(dt("2028-02-29T08:00"), nextRepeat(dt("2024-02-29T08:00"), "yearly", dt("2027-03-01T00:00")))
        assertEquals(dt("2026-11-20T18:30"), nextRepeat(dt("2026-11-10T18:30"), "daily", dt("2026-11-20T10:00")))
        assertEquals(dt("2026-11-24T18:30"), nextRepeat(dt("2026-11-10T18:30"), "weekly", dt("2026-11-17T18:30")))
    }

    @Test fun onlyAnOpenRepeatingReminderThatHasPassedMovesOn() {
        val now = dt("2026-11-20T10:00")
        fun note(at: String) = JSONObject().put("remindAt", at).put("repeat", "daily")
        assertEquals("2026-11-20T18:30", advancedRemindAt(note("2026-11-10T18:30"), now))
        assertEquals(null, advancedRemindAt(note("2026-11-20T18:30"), now))
        assertEquals(null, advancedRemindAt(note("2026-11-10T18:30").put("doneAt", 1), now))
        assertEquals(null, advancedRemindAt(note("2026-11-10T18:30").put("repeat", JSONObject.NULL), now))
    }

    @Test fun readsLengthsOfRemindersAndTodos() {
        val todo = JSONObject().put("type", "taskItem").put("attrs", JSONObject().put("id", "t").put("checked", false).put("due", "2026-11-30").put("remind", "09:00").put("minutes", 90))
            .put("content", JSONArray().put(JSONObject().put("type", "paragraph").put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "Gym")))))
        val content = JSONObject().put("type", "doc").put("content", JSONArray().put(JSONObject().put("type", "taskList").put("content", JSONArray().put(todo))))
        val note = noteRow(JSONObject().put("id", "n").put("title", "N").put("content", content).put("kind", "note").put("remindAt", "2026-11-30T10:00").put("minutes", 45)
            .put("pinned", false).put("updatedAt", 1).put("trashedAt", JSONObject.NULL).put("notebookId", JSONObject.NULL).put("tags", JSONArray()))
        assertEquals(mapOf("n" to 45, "nt" to 90), reminderItems(listOf(note)).associate { it.key to it.minutes })
    }

    @Test fun findsStandaloneRemindersCompletedBeforeTheCutoff() {
        val day = 86_400_000L
        val now = 100 * day
        fun row(id: String, kind: String, raw: JSONObject) = noteRow(raw.put("id", id).put("title", id).put("content", JSONObject().put("type", "doc")).put("kind", kind)
            .put("pinned", false).put("updatedAt", 1).put("trashedAt", raw.opt("trashedAt") ?: JSONObject.NULL).put("notebookId", JSONObject.NULL).put("tags", JSONArray()))
        val notes = listOf(
            row("old", "reminder", JSONObject().put("doneAt", now - 8 * day)),
            row("fresh", "reminder", JSONObject().put("doneAt", now - 6 * day)),
            row("open", "reminder", JSONObject().put("doneAt", JSONObject.NULL)),
            row("trashed", "reminder", JSONObject().put("doneAt", 1).put("trashedAt", 2)),
            row("plain", "note", JSONObject().put("doneAt", 1)),
        )
        assertEquals(listOf("old"), staleDone(notes, 7, now))
        assertEquals(emptyList<String>(), staleDone(notes, 30, now))
    }

    @Test fun groupsRemindersByDayAndDoneWithFavoritesFirst() {
        fun row(id: String, raw: JSONObject) = noteRow(raw.put("id", id).put("title", id).put("content", JSONObject().put("type", "doc")).put("kind", "reminder")
            .put("pinned", false).put("updatedAt", 1).put("trashedAt", JSONObject.NULL).put("notebookId", JSONObject.NULL).put("tags", JSONArray()))
        val notes = listOf(
            row("late", JSONObject().put("remindAt", "2026-11-15T09:00")),
            row("fav", JSONObject().put("remindAt", "2026-11-16T20:00").put("favorite", true)),
            row("later", JSONObject().put("remindAt", "2026-11-18T09:00")),
            row("done", JSONObject().put("remindAt", "2026-11-16T07:00").put("doneAt", 5)),
            row("none", JSONObject()),
        )
        val g = groupReminders(reminderItems(notes), java.time.LocalDate.parse("2026-11-16"))
        assertEquals(listOf("fav", "late"), g.today.map { it.noteId })
        assertEquals(listOf("later"), g.scheduled.map { it.noteId })
        assertEquals(listOf("done"), g.completed.map { it.noteId })
    }

    @Test fun aDoneNoteReminderNoLongerFires() {
        val note = JSONObject().put("id", "n").put("title", "Rent").put("content", doc).put("remindAt", "2026-11-20T18:30").put("doneAt", 1)
        assertEquals(emptyList<Due>(), reminders(note, java.time.ZoneOffset.UTC).filter { it.key == "n" })
    }

    @Test fun renamesOnlyThatTaskKeepingItsChildren() {
        val next = renameTask(doc, "a", "Renamed")
        assertEquals(listOf("Renamed", "Child"), tasks(next).map { it.text })
        assertEquals("Parent", tasks(doc)[0].text)
    }

    @Test fun convertsANotesOwnReminderToOneAttachedToIt() {
        val note = JSONObject().put("id", "n").put("title", "Rent").put("kind", "note").put("remindAt", "2026-11-20T18:30").put("repeat", "monthly").put("favorite", true).put("doneAt", JSONObject.NULL)
        val r = migratedReminder(note, 7)!!
        assertEquals(listOf("reminder", "Rent", "n", "2026-11-20T18:30", "monthly", true), listOf(r.getString("kind"), r.getString("title"), noteRef(r), noteRemindAt(r), noteRepeat(r), r.getBoolean("favorite")))
        assertEquals(false, noteDone(r))
        assertEquals(r.getString("id"), migratedReminder(note, 9)!!.getString("id"))
        assertEquals(null, migratedReminder(JSONObject(note.toString()).put("remindAt", JSONObject.NULL), 7))
        assertEquals(null, migratedReminder(JSONObject(note.toString()).put("kind", "reminder"), 7))
    }

    @Test fun showsTheAttachedNoteUnlessItIsInTheTrash() {
        fun row(id: String, raw: JSONObject) = noteRow(raw.put("id", id).put("title", id).put("content", JSONObject().put("type", "doc")).put("kind", raw.optString("kind", "note"))
            .put("pinned", false).put("updatedAt", 1).put("trashedAt", raw.opt("trashedAt") ?: JSONObject.NULL).put("notebookId", JSONObject.NULL).put("tags", JSONArray()))
        val reminder = JSONObject().put("kind", "reminder").put("remindAt", "2026-11-20T09:00").put("noteRef", "n")
        val live = listOf(row("r", JSONObject(reminder.toString())), row("n", JSONObject()))
        assertEquals("n", reminderItems(live).single().ref?.id)
        assertEquals("r", linkedReminder(live, "n")?.id)
        assertEquals(null, reminderItems(listOf(row("r", JSONObject(reminder.toString())), row("n", JSONObject().put("trashedAt", 3)))).single().ref)
        assertEquals(null, linkedReminder(listOf(row("r", JSONObject(reminder.toString()).put("doneAt", 1))), "n"))
    }

    @Test fun aReminderCardCarriesItsUntimedTodosAndImages() {
        val timed = task("t", "Call", due = "2026-11-20").apply { getJSONObject("attrs").put("remind", "10:00") }
        val image = JSONObject().put("type", "noteImage").put("attrs", JSONObject().put("imageId", "img"))
        val content = JSONObject().put("type", "doc").put("content", JSONArray().put(list(task("u", "Milk"), timed)).put(image))
        fun row(kind: String) = noteRow(JSONObject().put("id", kind).put("title", kind).put("content", content).put("kind", kind).put("remindAt", "2026-11-20T09:00")
            .put("pinned", false).put("updatedAt", 1).put("trashedAt", JSONObject.NULL).put("notebookId", JSONObject.NULL).put("tags", JSONArray()))
        val own = reminderItems(listOf(row("reminder"))).single { it.taskId == null }
        assertEquals(listOf("Milk"), own.todos.map { it.text })
        assertEquals(listOf("img"), own.images)
        // A plain note's reminder card shows the note itself instead.
        val note = reminderItems(listOf(row("note"))).single { it.taskId == null }
        assertEquals(emptyList<TaskRef>() to emptyList<String>(), note.todos to note.images)
    }

    @Test fun todayCountsTodosWithOnlyADate() {
        val timed = task("timed", "Call", due = "2026-11-20").apply { getJSONObject("attrs").put("remind", "10:00") }
        val content = JSONObject().put("type", "doc").put("content", JSONArray().put(list(
            timed, task("today", "Milk", due = "2026-11-20"), task("late", "Rent", due = "2026-11-19"), task("later", "Trip", due = "2026-11-25"), task("undated", "Someday"),
        )))
        fun row(id: String, archived: Any) = noteRow(JSONObject().put("id", id).put("title", id).put("content", content).put("kind", "note").put("archivedAt", archived)
            .put("pinned", false).put("updatedAt", 1).put("trashedAt", JSONObject.NULL).put("notebookId", JSONObject.NULL).put("tags", JSONArray()))
        val g = groupReminders(todayItems(listOf(row("n", JSONObject.NULL), row("shelved", 1))), java.time.LocalDate.parse("2026-11-20"))
        assertEquals(listOf("late" to true, "today" to true, "timed" to false), g.today.map { it.taskId to it.allDay })
        assertEquals(listOf("later"), g.scheduled.map { it.taskId })
    }

    @Test fun factsFollowTheNotesLatestVersion() {
        fun row(color: String) = noteRow(JSONObject().put("id", "facts").put("title", "").put("updatedAt", 1).put("content", JSONObject().put("type", "doc")).put("color", color))
        assertEquals("red", row("red").facts.color)
        assertEquals("blue", row("blue").facts.color)
    }

    @Test fun aStoredTimeReadsInThePhonesLanguage() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("14:30", timeText("14:30"))
            java.util.Locale.setDefault(java.util.Locale.US)
            assertEquals("2:30 PM", timeText("14:30").replace('\u202f', ' '))
            assertEquals("soon", timeText("soon"))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }
}
