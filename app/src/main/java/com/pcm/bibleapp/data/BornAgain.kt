package com.pcm.bibleapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Now that you are born again": first steps for a new believer, from assets/born_again.json
 * (shared with the iOS version). Bible references are kept as text and opened from the app's
 * own Bible, so no Scripture wording is stored here.
 */
data class BornAgainPoint(val label: String, val text: String)
data class BornAgainMethod(val name: String, val points: List<BornAgainPoint>)

/** What a step's button does: [type] is memory, plan, alarm, journal, read or share. */
data class BornAgainAction(val type: String, val label: String, val ref: String?, val id: String?, val title: String?)

data class BornAgainStep(
    val title: String,
    val paras: List<String>,
    val methods: List<BornAgainMethod>,
    val points: List<BornAgainPoint>,
    val after: List<String>,
    val refs: List<String>,
    val action: BornAgainAction?,
)

data class BornAgainGuide(
    val title: String,
    val subtitle: String,
    val intro: List<String>,
    val steps: List<BornAgainStep>,
    val routineTitle: String,
    val routineIntro: String,
    val routine: List<BornAgainPoint>,
    val closing: String,
    val share: String,
)

object BornAgain {
    @Volatile private var cached: BornAgainGuide? = null

    fun load(context: Context): BornAgainGuide = cached ?: synchronized(this) {
        cached ?: parse(context.assets.open("born_again.json").bufferedReader().use { it.readText() }).also { cached = it }
    }

    private fun parse(text: String): BornAgainGuide {
        val o = JSONObject(text)
        val routine = o.getJSONObject("routine")
        return BornAgainGuide(
            title = o.getString("title"),
            subtitle = o.getString("subtitle"),
            intro = o.strings("intro"),
            steps = o.getJSONArray("steps").objects().map { s ->
                BornAgainStep(
                    title = s.getString("title"),
                    paras = s.strings("paras"),
                    methods = s.optJSONArray("methods")?.objects()?.map { m -> BornAgainMethod(m.getString("name"), m.points()) } ?: emptyList(),
                    points = s.points(),
                    after = s.strings("after"),
                    refs = s.strings("refs"),
                    action = s.optJSONObject("action")?.let { a ->
                        BornAgainAction(a.getString("type"), a.getString("label"), a.optString("ref").ifEmpty { null }, a.optString("id").ifEmpty { null }, a.optString("title").ifEmpty { null })
                    },
                )
            },
            routineTitle = routine.getString("title"),
            routineIntro = routine.getString("intro"),
            routine = routine.points(),
            closing = o.getString("closing"),
            share = o.getString("share"),
        )
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.strings(key: String) = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
    private fun JSONObject.points() = optJSONArray("points")?.objects()?.map { BornAgainPoint(it.getString("label"), it.getString("text")) } ?: emptyList()
}
