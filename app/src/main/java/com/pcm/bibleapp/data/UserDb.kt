package com.pcm.bibleapp.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/** The user's own data: bookmarks, highlights and reading-plan progress. Kept separate from the Bible text. */
class UserDb(context: Context) : SQLiteOpenHelper(context, "user.db", null, 8) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE bookmarks (b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL, " +
                "created INTEGER NOT NULL, PRIMARY KEY (b, c, v))"
        )
        db.execSQL(
            "CREATE TABLE highlights (b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL, " +
                "color INTEGER NOT NULL, created INTEGER NOT NULL, PRIMARY KEY (b, c, v))"
        )
        createPlanTables(db)
        createJournalTable(db)
        createMemoryTable(db)
        createQuizTable(db)
        createDevotionTable(db)
        createBookPlaceTable(db)
        createMyBooksTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPlanTables(db)
        if (oldVersion < 3) createJournalTable(db)
        if (oldVersion < 4) createMemoryTable(db)
        if (oldVersion < 5) createQuizTable(db)
        if (oldVersion < 6) createDevotionTable(db)
        if (oldVersion < 7) createBookPlaceTable(db)
        if (oldVersion < 8) createMyBooksTable(db)
    }

    private fun createMyBooksTable(db: SQLiteDatabase) {
        // Only where each file is and what to call it: the files themselves stay where the reader keeps them.
        db.execSQL("CREATE TABLE my_books (uri TEXT PRIMARY KEY, title TEXT NOT NULL, page INTEGER NOT NULL, added INTEGER NOT NULL)")
    }

    // The reader's own books ---------------------------------------------------------------------

    fun myBooks(): List<MyBook> =
        readableDatabase.rawQuery("SELECT uri, title, page FROM my_books ORDER BY added DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(MyBook(c.getString(0), c.getString(1), c.getInt(2))) }
        }

    fun addMyBook(uri: String, title: String) {
        writableDatabase.execSQL(
            "INSERT OR IGNORE INTO my_books (uri, title, page, added) VALUES (?, ?, 0, ?)",
            arrayOf<Any>(uri, title, System.currentTimeMillis()),
        )
    }

    fun saveMyBookPage(uri: String, page: Int) {
        writableDatabase.execSQL("UPDATE my_books SET page = ? WHERE uri = ?", arrayOf<Any>(page, uri))
    }

    fun deleteMyBook(uri: String) {
        writableDatabase.delete("my_books", "uri = ?", arrayOf(uri))
    }

    private fun createBookPlaceTable(db: SQLiteDatabase) {
        // The section of each library book the reader last opened.
        db.execSQL("CREATE TABLE book_place (book TEXT PRIMARY KEY, seq INTEGER NOT NULL, opened INTEGER NOT NULL)")
    }

    // Library books ----------------------------------------------------------------------------

    /** Where the reader is in each book they have opened: book id to section number. */
    fun bookPlaces(): Map<String, Int> =
        readableDatabase.rawQuery("SELECT book, seq FROM book_place", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) }
        }

    fun saveBookPlace(bookId: String, seq: Int) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO book_place (book, seq, opened) VALUES (?, ?, ?)",
            arrayOf<Any>(bookId, seq, System.currentTimeMillis()),
        )
    }

    private fun createDevotionTable(db: SQLiteDatabase) {
        // One row for each devotional reading marked as read. day is an ISO date; part is "am" or "pm".
        db.execSQL(
            "CREATE TABLE devotions (src TEXT NOT NULL, day TEXT NOT NULL, part TEXT NOT NULL, " +
                "read_at INTEGER NOT NULL, PRIMARY KEY (src, day, part))"
        )
    }

    // Devotionals ------------------------------------------------------------------------------

    fun isDevotionRead(source: String, day: String, evening: Boolean): Boolean =
        readableDatabase.rawQuery(
            "SELECT 1 FROM devotions WHERE src = ? AND day = ? AND part = ?", arrayOf(source, day, if (evening) "pm" else "am"),
        ).use { it.moveToFirst() }

    fun setDevotionRead(source: String, day: String, evening: Boolean, read: Boolean) {
        val part = if (evening) "pm" else "am"
        if (read) {
            writableDatabase.execSQL(
                "INSERT OR REPLACE INTO devotions (src, day, part, read_at) VALUES (?, ?, ?, ?)",
                arrayOf<Any>(source, day, part, System.currentTimeMillis()),
            )
        } else {
            writableDatabase.delete("devotions", "src = ? AND day = ? AND part = ?", arrayOf(source, day, part))
        }
    }

    private fun createQuizTable(db: SQLiteDatabase) {
        // best and last are percentages; taken is when the quiz was last finished.
        db.execSQL(
            "CREATE TABLE quiz (b INTEGER NOT NULL, c INTEGER NOT NULL, best INTEGER NOT NULL, " +
                "last INTEGER NOT NULL, attempts INTEGER NOT NULL, taken INTEGER NOT NULL, PRIMARY KEY (b, c))"
        )
    }

    // Chapter quizzes --------------------------------------------------------------------------

    /** The best percentage scored on a chapter's quiz, or null if it has not been taken. */
    fun quizBest(bookId: Int, chapter: Int): Int? =
        readableDatabase.rawQuery(
            "SELECT best FROM quiz WHERE b = ? AND c = ?", arrayOf(bookId.toString(), chapter.toString()),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else null }

    fun saveQuizResult(bookId: Int, chapter: Int, percent: Int) {
        // Two plain statements, because phones before Android 11 have no "insert or update" in one.
        val db = writableDatabase
        val key = arrayOf<Any>(bookId, chapter)
        db.execSQL("INSERT OR IGNORE INTO quiz (b, c, best, last, attempts, taken) VALUES (?, ?, 0, 0, 0, 0)", key)
        db.execSQL(
            "UPDATE quiz SET best = MAX(best, ?), last = ?, attempts = attempts + 1, taken = ? WHERE b = ? AND c = ?",
            arrayOf<Any>(percent, percent, System.currentTimeMillis(), bookId, chapter),
        )
    }

    private fun createMemoryTable(db: SQLiteDatabase) {
        // due is a day number (days since 1 January 1970).
        db.execSQL(
            "CREATE TABLE memory (b INTEGER NOT NULL, c INTEGER NOT NULL, v INTEGER NOT NULL, " +
                "added INTEGER NOT NULL, level INTEGER NOT NULL, due INTEGER NOT NULL, " +
                "reviews INTEGER NOT NULL, PRIMARY KEY (b, c, v))"
        )
    }

    // Memory verses --------------------------------------------------------------------------

    /** Those due soonest first. */
    fun memoryVerses(): List<MemoryVerse> =
        readableDatabase.rawQuery("SELECT b, c, v, added, level, due, reviews FROM memory ORDER BY due, b, c, v", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(MemoryVerse(c.getInt(0), c.getInt(1), c.getInt(2), c.getLong(3), c.getInt(4), c.getLong(5), c.getInt(6)))
                }
            }
        }

    /** Adds the verse, or updates its progress if it is already there. */
    fun saveMemoryVerse(item: MemoryVerse) {
        val values = ContentValues().apply {
            put("b", item.bookId); put("c", item.chapter); put("v", item.verse)
            put("added", item.added); put("level", item.level); put("due", item.due); put("reviews", item.reviews)
        }
        writableDatabase.insertWithOnConflict("memory", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteMemoryVerse(bookId: Int, chapter: Int, verse: Int) {
        writableDatabase.delete("memory", "b = ? AND c = ? AND v = ?", arrayOf(bookId.toString(), chapter.toString(), verse.toString()))
    }

    private fun createJournalTable(db: SQLiteDatabase) {
        // b, c and v are filled in when the entry is about a particular verse.
        db.execSQL(
            "CREATE TABLE journal (id INTEGER PRIMARY KEY AUTOINCREMENT, created INTEGER NOT NULL, " +
                "updated INTEGER NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, b INTEGER, c INTEGER, v INTEGER)"
        )
    }

    // Journal --------------------------------------------------------------------------------

    /** Newest first. With a [query], only entries containing every word of it. */
    fun journalEntries(query: String = ""): List<JournalEntry> {
        val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val where = terms.joinToString(" AND ") { "(title LIKE ? ESCAPE '\\' OR body LIKE ? ESCAPE '\\')" }
        val args = terms.flatMap { term ->
            val escaped = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            listOf(escaped, escaped)
        }
        val sql = "SELECT id, created, updated, title, body, b, c, v FROM journal" +
            (if (where.isEmpty()) "" else " WHERE $where") + " ORDER BY created DESC, id DESC"
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        JournalEntry(
                            id = c.getLong(0), created = c.getLong(1), updated = c.getLong(2),
                            title = c.getString(3), body = c.getString(4),
                            bookId = if (c.isNull(5)) null else c.getInt(5),
                            chapter = if (c.isNull(6)) null else c.getInt(6),
                            verse = if (c.isNull(7)) null else c.getInt(7),
                        )
                    )
                }
            }
        }
    }

    /** Adds the entry, or updates it if it has already been saved. Returns its id. */
    fun saveJournalEntry(entry: JournalEntry): Long {
        val values = ContentValues().apply {
            put("created", entry.created); put("updated", entry.updated)
            put("title", entry.title); put("body", entry.body)
            put("b", entry.bookId); put("c", entry.chapter); put("v", entry.verse)
        }
        if (entry.id == 0L) return writableDatabase.insertOrThrow("journal", null, values)
        writableDatabase.update("journal", values, "id = ?", arrayOf(entry.id.toString()))
        return entry.id
    }

    fun deleteJournalEntry(id: Long) {
        writableDatabase.delete("journal", "id = ?", arrayOf(id.toString()))
    }

    /** Verses in a chapter that have a journal entry written about them. */
    fun journalVersesIn(bookId: Int, chapter: Int): Set<Int> =
        readableDatabase.rawQuery(
            "SELECT DISTINCT v FROM journal WHERE b = ? AND c = ? AND v IS NOT NULL",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getInt(0)) } }

    // Backup and restore -----------------------------------------------------------------------

    /** Everything the user has created, as one JSON document. */
    fun exportBackup(appId: String): JSONObject {
        val backup = JSONObject().put("app", appId).put("format", 1).put("exported", System.currentTimeMillis())
        for (table in BACKUP_TABLES) {
            val rows = JSONArray()
            readableDatabase.rawQuery("SELECT * FROM $table", null).use { c ->
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> Unit
                            Cursor.FIELD_TYPE_INTEGER -> row.put(c.getColumnName(i), c.getLong(i))
                            else -> row.put(c.getColumnName(i), c.getString(i))
                        }
                    }
                    rows.put(row)
                }
            }
            backup.put(table, rows)
        }
        return backup
    }

    /**
     * Replaces everything in this database with the contents of a backup. Either the whole
     * backup is restored or, if anything in it is wrong, nothing is changed.
     */
    fun importBackup(backup: JSONObject, appId: String) {
        require(backup.optString("app") == appId) { "This file is not a Deeproot Bible App backup." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (table in BACKUP_TABLES) {
                val columns = db.rawQuery("PRAGMA table_info($table)", null).use { c ->
                    buildSet { while (c.moveToNext()) add(c.getString(1)) }
                }
                db.delete(table, null, null)
                val rows = backup.optJSONArray(table) ?: continue
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val values = ContentValues()
                    for (name in row.keys()) {
                        if (name !in columns) continue
                        when (val value = row.get(name)) {
                            is Number -> values.put(name, value.toLong())
                            else -> values.put(name, value.toString())
                        }
                    }
                    db.insertOrThrow(table, null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private companion object {
        val BACKUP_TABLES = listOf("bookmarks", "highlights", "plans", "plan_days", "journal", "memory", "quiz", "devotions", "book_place", "my_books")
    }

    private fun createPlanTables(db: SQLiteDatabase) {
        // start is an ISO date (2026-11-20): the calendar day on which Day 1 falls.
        db.execSQL("CREATE TABLE plans (id TEXT PRIMARY KEY, start TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE plan_days (plan TEXT NOT NULL, day INTEGER NOT NULL, done_at INTEGER NOT NULL, " +
                "PRIMARY KEY (plan, day))"
        )
    }

    // Reading plans --------------------------------------------------------------------------

    /** Plan id to its start date (ISO text) for every plan the user has joined. */
    fun planStarts(): Map<String, String> =
        readableDatabase.rawQuery("SELECT id, start FROM plans", null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }

    fun planDoneDays(planId: String): Set<Int> =
        readableDatabase.rawQuery("SELECT day FROM plan_days WHERE plan = ?", arrayOf(planId)).use { c ->
            buildSet { while (c.moveToNext()) add(c.getInt(0)) }
        }

    /** Joins a plan, or moves its schedule if already joined. Progress is kept. */
    fun setPlanStart(planId: String, start: String) {
        val values = ContentValues().apply { put("id", planId); put("start", start) }
        writableDatabase.insertWithOnConflict("plans", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearPlanProgress(planId: String) {
        writableDatabase.delete("plan_days", "plan = ?", arrayOf(planId))
    }

    fun deletePlan(planId: String) {
        clearPlanProgress(planId)
        writableDatabase.delete("plans", "id = ?", arrayOf(planId))
    }

    fun setPlanDayDone(planId: String, day: Int, done: Boolean) {
        if (done) {
            val values = ContentValues().apply {
                put("plan", planId); put("day", day); put("done_at", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("plan_days", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            writableDatabase.delete("plan_days", "plan = ? AND day = ?", arrayOf(planId, day.toString()))
        }
    }

    /** When each completed plan day was ticked, for working out the reading streak. */
    fun planCompletionTimes(): List<Long> =
        readableDatabase.rawQuery("SELECT done_at FROM plan_days", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0)) }
        }

    private fun key(bookId: Int, chapter: Int, verse: Int) =
        arrayOf(bookId.toString(), chapter.toString(), verse.toString())

    fun bookmarksIn(bookId: Int, chapter: Int): Set<Int> =
        readableDatabase.rawQuery(
            "SELECT v FROM bookmarks WHERE b = ? AND c = ?",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { c -> buildSet { while (c.moveToNext()) add(c.getInt(0)) } }

    fun setBookmark(bookId: Int, chapter: Int, verse: Int, on: Boolean) {
        if (on) {
            val values = ContentValues().apply {
                put("b", bookId); put("c", chapter); put("v", verse)
                put("created", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("bookmarks", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            writableDatabase.delete("bookmarks", "b = ? AND c = ? AND v = ?", key(bookId, chapter, verse))
        }
    }

    fun allBookmarks(): List<SavedVerse> =
        readableDatabase.rawQuery("SELECT b, c, v FROM bookmarks ORDER BY created DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(SavedVerse(c.getInt(0), c.getInt(1), c.getInt(2))) }
        }

    /** Verse number to highlight colour index for one chapter. */
    fun highlightsIn(bookId: Int, chapter: Int): Map<Int, Int> =
        readableDatabase.rawQuery(
            "SELECT v, color FROM highlights WHERE b = ? AND c = ?",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getInt(0), c.getInt(1)) } }

    /** Pass a null [color] to remove the highlight. */
    fun setHighlight(bookId: Int, chapter: Int, verse: Int, color: Int?) {
        if (color == null) {
            writableDatabase.delete("highlights", "b = ? AND c = ? AND v = ?", key(bookId, chapter, verse))
        } else {
            val values = ContentValues().apply {
                put("b", bookId); put("c", chapter); put("v", verse)
                put("color", color); put("created", System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict("highlights", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun allHighlights(): List<SavedVerse> =
        readableDatabase.rawQuery("SELECT b, c, v, color FROM highlights ORDER BY b, c, v", null).use { c ->
            buildList {
                while (c.moveToNext()) add(SavedVerse(c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3)))
            }
        }
}
