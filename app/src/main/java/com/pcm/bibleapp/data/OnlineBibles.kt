package com.pcm.bibleapp.data

import android.net.Uri

/**
 * Translations the app does not hold but can open on the web, at the chapter or verse being read.
 * They are copyrighted, so the app only links to them: nothing of theirs is stored or shown inside
 * the app. [youVersionId] is set for those read on bible.com; the rest open on biblegateway.com.
 */
class OnlineBible(val code: String, val name: String, private val youVersionId: Int? = null) {

    val site: String get() = if (youVersionId == null) "BibleGateway" else "YouVersion"

    fun urlFor(book: Book, chapter: Int, verse: Int? = null): String =
        if (youVersionId == null) {
            val passage = "${book.name} $chapter" + (verse?.let { ":$it" } ?: "")
            "https://www.biblegateway.com/passage/?search=${Uri.encode(passage)}&version=$code"
        } else {
            "https://www.bible.com/bible/$youVersionId/${book.code}.$chapter" + (verse?.let { ".$it" } ?: "") + ".$code"
        }

    companion object {
        val ALL = listOf(
            OnlineBible("NIV", "New International Version"),
            OnlineBible("NLT", "New Living Translation"),
            OnlineBible("MSG", "The Message"),
            // BibleGateway does not carry these two, so they open on YouVersion (bible.com).
            OnlineBible("TPT", "The Passion Translation", youVersionId = 1849),
            OnlineBible("ILL15", "Ishiwi Lyakwa Lesa 2015 (Bemba)", youVersionId = 1097),
            OnlineBible("NRSVUE", "New Revised Standard Version, Updated Edition"),
            OnlineBible("AMPC", "Amplified Bible, Classic Edition"),
            OnlineBible("NKJV", "New King James Version"),
        )
    }
}
