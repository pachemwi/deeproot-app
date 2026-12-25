package com.pcm.bibleapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Chapter summaries, themes and historical background, read from the companion JSON files
 * in assets/companion. Any file placed there in the same format (for example an Old
 * Testament file) is picked up automatically.
 */
class CompanionRepo(private val context: Context) {

    private val byCode: Map<String, BookCompanion> by lazy { load() }

    fun book(code: String): BookCompanion? = byCode[code]

    private fun load(): Map<String, BookCompanion> {
        val result = mutableMapOf<String, BookCompanion>()
        val files = context.assets.list(FOLDER).orEmpty().filter { it.endsWith(".json") }
        for (file in files) {
            val text = context.assets.open("$FOLDER/$file").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val books = JSONObject(text).optJSONArray("books") ?: continue
            for (i in 0 until books.length()) {
                val book = parseBook(books.getJSONObject(i))
                result[book.code] = book
            }
        }
        return result
    }

    private fun parseBook(o: JSONObject): BookCompanion {
        val intro = o.optJSONObject("intro") ?: JSONObject()
        val chapters = o.optJSONArray("chapters") ?: JSONArray()
        return BookCompanion(
            code = o.getString("book_code"),
            reviewStatus = o.optString("review_status"),
            intro = BookIntro(
                author = intro.optString("author"),
                date = intro.optString("date"),
                audience = intro.optString("audience"),
                purpose = intro.optString("purpose"),
                structure = intro.optString("structure"),
                keyThemes = intro.strings("key_themes"),
                interpretationNote = intro.optString("interpretation_note").ifBlank { null },
            ),
            chapters = (0 until chapters.length()).associate { i ->
                val c = chapters.getJSONObject(i)
                c.getInt("chapter") to ChapterCompanion(
                    chapter = c.getInt("chapter"),
                    title = c.optString("title"),
                    summary = c.optString("summary"),
                    themes = c.strings("themes"),
                    background = c.optString("background"),
                    keyVerses = c.strings("key_verses"),
                    peoplePlaces = c.strings("people_places"),
                    otLinks = c.strings("ot_links"),
                    ntLinks = c.strings("nt_links"),
                    otCrossRefs = c.strings("ot_cross_refs"),
                )
            },
        )
    }

    private fun JSONObject.strings(name: String): List<String> {
        val array = optJSONArray(name) ?: return emptyList()
        return List(array.length()) { array.getString(it) }
    }

    private companion object {
        const val FOLDER = "companion"
    }
}
