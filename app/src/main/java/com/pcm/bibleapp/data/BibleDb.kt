package com.pcm.bibleapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * Read-only access to the Bible text. The database ships inside the APK (assets/bible.db,
 * built by tools/build-bible-db.mjs) and is copied to app storage on first use.
 *
 * Bump [DB_VERSION] whenever assets/bible.db changes so installed copies are replaced.
 */
class BibleDb(private val context: Context) {

    private val db: SQLiteDatabase by lazy { open() }

    private fun open(): SQLiteDatabase {
        // Kept where Android's cloud backup does not look: it can always be copied from the app again.
        val dir = context.noBackupFilesDir
        val target = File(dir, "bible-v$DB_VERSION.db")
        if (!target.exists()) {
            dir.mkdirs()
            dir.listFiles { f -> f.name.startsWith("bible-") }?.forEach { it.delete() }
            // Earlier versions kept their copy beside the user's database.
            context.getDatabasePath("user.db").parentFile
                ?.listFiles { f -> f.name.startsWith("bible-") }?.forEach { it.delete() }
            val partial = File(dir, target.name + ".part")
            context.assets.open(ASSET_NAME).use { input ->
                partial.outputStream().use { output -> input.copyTo(output) }
            }
            if (!partial.renameTo(target)) error("Could not install the Bible database")
        }
        return SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    fun books(): List<Book> =
        db.rawQuery("SELECT id, code, name, testament, chapters FROM books ORDER BY id", null).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Book(c.getInt(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)))
                }
            }
        }

    fun verses(translation: String, bookId: Int, chapter: Int): List<Verse> =
        db.rawQuery(
            "SELECT v.v, v.text, r.spans FROM verses v " +
                "LEFT JOIN red r ON r.t = v.t AND r.b = v.b AND r.c = v.c AND r.v = v.v " +
                "WHERE v.t = ? AND v.b = ? AND v.c = ? ORDER BY v.v",
            arrayOf(translation, bookId.toString(), chapter.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val text = c.getString(1)
                    add(Verse(c.getInt(0), text, unpackSpans(c.getString(2), text.length)))
                }
            }
        }

    /** Reads "start-end,start-end" (end excluded), keeping only ranges that fit the text. */
    private fun unpackSpans(packed: String?, length: Int): List<IntRange> {
        if (packed.isNullOrEmpty()) return emptyList()
        return packed.split(',').mapNotNull { item ->
            val start = item.substringBefore('-').toIntOrNull() ?: return@mapNotNull null
            val end = item.substringAfter('-').toIntOrNull() ?: return@mapNotNull null
            if (start < 0 || end > length || start >= end) null else start until end
        }
    }

    /** Section titles of a chapter, by the verse each one comes before. */
    fun headings(bookId: Int, chapter: Int): Map<Int, String> =
        db.rawQuery(
            "SELECT v, title FROM headings WHERE b = ? AND c = ?",
            arrayOf(bookId.toString(), chapter.toString()),
        ).use { c ->
            buildMap {
                while (c.moveToNext()) put(c.getInt(0), c.getString(1))
            }
        }

    fun verseText(translation: String, bookId: Int, chapter: Int, verse: Int): String? =
        db.rawQuery(
            "SELECT text FROM verses WHERE t = ? AND b = ? AND c = ? AND v = ?",
            arrayOf(translation, bookId.toString(), chapter.toString(), verse.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    /** Number of verses in every chapter, in Bible order. Reading plans are built from this. */
    fun chapterSizes(): List<ChapterSize> =
        db.rawQuery("SELECT b, c, COUNT(*) FROM verses WHERE t = 'KJV' GROUP BY b, c ORDER BY b, c", null).use { c ->
            buildList { while (c.moveToNext()) add(ChapterSize(c.getInt(0), c.getInt(1), c.getInt(2))) }
        }

    // Study tools ------------------------------------------------------------------------------

    /** The King James wording of a verse, cut into pieces that carry their Strong's numbers. */
    fun words(bookId: Int, chapter: Int, verse: Int): List<WordPiece> {
        val packed = db.rawQuery(
            "SELECT words FROM kjv_words WHERE b = ? AND c = ? AND v = ?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else return emptyList() }
        return packed.split('|').map { piece ->
            val text = piece.substringBefore('^')
            val codes = piece.substringAfter('^', "").split('.').filter { it.isNotEmpty() }
            WordPiece(text, codes)
        }
    }

    fun strongs(id: String): StrongsEntry? =
        db.rawQuery("SELECT id, lemma, translit, pron, def, deriv, kjv FROM strongs WHERE id = ?", arrayOf(id)).use { c ->
            if (!c.moveToFirst()) return null
            StrongsEntry(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), c.getString(6))
        }

    /** Verses whose King James wording translates the given Hebrew or Greek word. */
    fun versesWithStrongs(translation: String, id: String, limit: Int = 300): SearchResult {
        val pattern = arrayOf("%${id.uppercase()}.%")
        val total = db.rawQuery("SELECT COUNT(*) FROM kjv_words WHERE words LIKE ?", pattern).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val hits = db.rawQuery(
            "SELECT w.b, b.name, w.c, w.v, COALESCE(v.text, '') FROM kjv_words w JOIN books b ON b.id = w.b " +
                "LEFT JOIN verses v ON v.t = ? AND v.b = w.b AND v.c = w.c AND v.v = w.v " +
                "WHERE w.words LIKE ? ORDER BY w.b, w.c, w.v LIMIT $limit",
            arrayOf(translation, pattern[0]),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(VerseRef(c.getInt(0), c.getString(1), c.getInt(2), c.getInt(3), c.getString(4)))
            }
        }
        return SearchResult(total, hits)
    }

    /** Related passages for a verse, strongest link first. */
    fun crossRefs(bookId: Int, chapter: Int, verse: Int): List<CrossRef> {
        val packed = db.rawQuery(
            "SELECT refs FROM xref WHERE b = ? AND c = ? AND v = ?",
            arrayOf(bookId.toString(), chapter.toString(), verse.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else return emptyList() }
        return unpackRefs(packed)
    }

    /** Reads "book.chapter.verse" or "book.chapter.verse-chapter.verse" items joined by ";". */
    private fun unpackRefs(packed: String): List<CrossRef> =
        packed.split(';').mapNotNull { item ->
            val start = item.substringBefore('-').split('.').mapNotNull { it.toIntOrNull() }
            val end = item.substringAfter('-', "").split('.').mapNotNull { it.toIntOrNull() }
            if (start.size != 3) return@mapNotNull null
            CrossRef(start[0], start[1], start[2], end.getOrNull(0), end.getOrNull(1))
        }

    /** A devotional reading. [monthDay] is written "MM.DD" and [evening] picks the second reading of the day. */
    fun devotional(source: String, monthDay: String, evening: Boolean): DevotionalEntry? =
        db.rawQuery(
            "SELECT verse, refs, body FROM devotional WHERE src = ? AND md = ? AND part = ?",
            arrayOf(source, monthDay, if (evening) "pm" else "am"),
        ).use { c -> if (c.moveToFirst()) DevotionalEntry(c.getString(0), c.getString(1), c.getString(2)) else null }

    // Topics ------------------------------------------------------------------------------------

    /** Topics whose name starts with [query], followed by those that merely contain it. */
    fun topics(query: String, limit: Int = 200): List<TopicSummary> {
        val escaped = query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        fun find(pattern: String, exclude: String?) = db.rawQuery(
            "SELECT id, name, verses FROM topics WHERE name LIKE ?1 ESCAPE '\\' " +
                (if (exclude != null) "AND name NOT LIKE ?2 ESCAPE '\\' " else "") + "ORDER BY name LIMIT $limit",
            listOfNotNull(pattern, exclude).toTypedArray(),
        ).use { c -> buildList { while (c.moveToNext()) add(TopicSummary(c.getInt(0), c.getString(1), c.getInt(2))) } }
        val starting = find("$escaped%", null)
        if (escaped.isEmpty() || starting.size >= limit) return starting
        return starting + find("%$escaped%", "$escaped%").take(limit - starting.size)
    }

    fun topicNamed(name: String): TopicSummary? =
        db.rawQuery("SELECT id, name, verses FROM topics WHERE name = ?", arrayOf(name.trim())).use { c ->
            if (c.moveToFirst()) TopicSummary(c.getInt(0), c.getString(1), c.getInt(2)) else null
        }

    fun topicItems(topicId: Int): List<TopicItem> =
        db.rawQuery(
            "SELECT src, heading, refs, see FROM topic_items WHERE topic = ? ORDER BY pos",
            arrayOf(topicId.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(TopicItem(c.getString(0), c.getString(1), unpackRefs(c.getString(2)), c.getString(3)))
                }
            }
        }

    /**
     * The comment covering a verse. Some comments are filed under the first verses of a longer
     * passage, so when none names the verse the nearest one before it in the chapter is used.
     */
    fun commentary(source: String, bookId: Int, chapter: Int, verse: Int): CommentaryEntry? {
        val key = arrayOf(source, bookId.toString(), chapter.toString(), verse.toString())
        fun query(where: String) = db.rawQuery(
            "SELECT v1, v2, text FROM commentary WHERE src = ? AND b = ? AND c = ? AND v1 > 0 AND $where " +
                "ORDER BY v1 DESC LIMIT 1",
            key,
        ).use { c -> if (c.moveToFirst()) CommentaryEntry(source, c.getInt(0), c.getInt(1), c.getString(2)) else null }
        return query("v1 <= ?4 AND v2 >= ?4") ?: query("v1 <= ?4")
    }

    fun dictionaryTerms(prefix: String, limit: Int = 200): List<String> {
        val escaped = prefix.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return db.rawQuery(
            "SELECT term FROM dictionary WHERE term LIKE ? ESCAPE '\\' ORDER BY term LIMIT $limit",
            arrayOf("$escaped%"),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
    }

    fun dictionaryEntry(term: String): String? =
        db.rawQuery("SELECT def FROM dictionary WHERE term = ?", arrayOf(term)).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }

    /** Finds verses containing every word of [query] (case-insensitive). */
    fun search(translation: String, query: String, scope: SearchScope, limit: Int = 300): SearchResult {
        val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return SearchResult(0, emptyList())

        val where = StringBuilder("v.t = ?")
        val args = mutableListOf(translation)
        when (scope) {
            SearchScope.Old -> where.append(" AND v.b <= 39")
            SearchScope.New -> where.append(" AND v.b >= 40")
            SearchScope.All -> Unit
        }
        for (term in terms) {
            where.append(" AND v.text LIKE ? ESCAPE '\\'")
            val escaped = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            args.add("%$escaped%")
        }
        val argArray = args.toTypedArray()

        val total = db.rawQuery("SELECT COUNT(*) FROM verses v WHERE $where", argArray).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val hits = db.rawQuery(
            "SELECT v.b, b.name, v.c, v.v, v.text FROM verses v JOIN books b ON b.id = v.b " +
                "WHERE $where ORDER BY v.b, v.c, v.v LIMIT $limit",
            argArray,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(VerseRef(c.getInt(0), c.getString(1), c.getInt(2), c.getInt(3), c.getString(4)))
                }
            }
        }
        return SearchResult(total, hits)
    }

    companion object {
        const val DB_VERSION = 11

        /** Commentaries in the database: source code to the name shown to the reader. */
        val COMMENTARIES = listOf(
            "BARNES" to "Barnes' Notes on the New Testament",
            "JFB" to "Jamieson, Fausset and Brown",
        )
        private const val ASSET_NAME = "bible.db"
        val TRANSLATIONS = listOf(
            "KJV" to "King James Version",
            "BSB" to "Berean Standard Bible",
            "WEB" to "World English Bible",
            "BBE" to "Bible in Basic English",
        )
    }
}
