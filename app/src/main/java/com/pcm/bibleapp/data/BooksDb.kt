package com.pcm.bibleapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/** A Christian classic in the app's library. */
data class LibraryBook(val id: String, val title: String, val author: String, val about: String, val sections: Int)

/** A PDF of the reader's own, kept on their phone. [page] is the page they last had on screen (from 0). */
data class MyBook(val uri: String, val title: String, val page: Int)

/** One chapter-sized part of a book, as listed in its contents. [group] is the part it sits in, or "". */
data class BookSection(val seq: Int, val group: String, val title: String)

/**
 * Read-only access to the library of Christian classics. Like the Bible text, the database ships
 * inside the app (assets/books.db, built by tools/build-books.mjs) and is copied to app storage
 * on first use. Bump [DB_VERSION] whenever assets/books.db changes.
 */
class BooksDb(private val context: Context) {

    private val db: SQLiteDatabase by lazy { open() }

    private fun open(): SQLiteDatabase {
        val dir = context.noBackupFilesDir
        val target = File(dir, "books-v$DB_VERSION.db")
        if (!target.exists()) {
            dir.mkdirs()
            dir.listFiles { f -> f.name.startsWith("books-") }?.forEach { it.delete() }
            val partial = File(dir, target.name + ".part")
            context.assets.open("books.db").use { input -> partial.outputStream().use { input.copyTo(it) } }
            if (!partial.renameTo(target)) error("Could not install the library")
        }
        return SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    fun books(): List<LibraryBook> =
        db.rawQuery("SELECT id, title, author, about, sections FROM book ORDER BY ord", null).use { c ->
            buildList {
                while (c.moveToNext()) add(LibraryBook(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4)))
            }
        }

    fun sections(bookId: String): List<BookSection> =
        db.rawQuery("SELECT seq, grp, title FROM section WHERE book = ? ORDER BY seq", arrayOf(bookId)).use { c ->
            buildList { while (c.moveToNext()) add(BookSection(c.getInt(0), c.getString(1), c.getString(2))) }
        }

    /** The paragraphs of one section. */
    fun paragraphs(bookId: String, seq: Int): List<String> =
        db.rawQuery("SELECT text FROM section WHERE book = ? AND seq = ?", arrayOf(bookId, seq.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0).split("\n\n") else emptyList()
        }

    private companion object {
        const val DB_VERSION = 1
    }
}
