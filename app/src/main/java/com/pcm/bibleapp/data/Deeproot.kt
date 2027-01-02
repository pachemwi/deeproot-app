package com.pcm.bibleapp.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One day of the Deeproot Daily devotional for new believers. */
data class DailyReading(
    val day: Int,
    val unit: String,
    val title: String,
    val scripture: String,
    val bigIdea: String,
    val story: List<String>,
    val reflection: List<String>,
    val think: String,
    val declarations: List<String>,
    val prayer: String,
) {
    /**
     * The reading laid out for WhatsApp, where *stars* make bold and _lines_ make italics.
     * [verses] is the Scripture written out, from the Bible named by [translation].
     */
    fun shareText(verses: String, translation: String): String = buildString {
        append("*").append(title).append("*\n")
        if (verses.isEmpty()) {
            append("_").append(scripture).append("_\n\n")
        } else {
            append("_").append(scripture).append(" (").append(translation).append(")_\n\n")
            append(verses).append("\n\n")
        }
        append("*Big idea:* ").append(bigIdea).append("\n\n")
        story.forEach { append(it).append("\n\n") }
        reflection.forEach { append(it).append("\n\n") }
        append("*Think about it:* ").append(think).append("\n\n")
        append("*Declarations*\n")
        declarations.forEach { append("• ").append(it).append("\n") }
        append("\n*Prayer*\n").append(prayer).append("\n\n")
        append("Deeproot Daily, day ").append(day).append(" · Deeproot Bible App")
    }
}

/** The 365 readings, kept in the app's assets as JSON. */
class DeeprootDevotional(private val context: Context) {
    private val readings: Map<Int, DailyReading> by lazy { load() }

    fun forDay(day: Int): DailyReading? = readings[day]

    fun forDate(date: LocalDate): DailyReading? = forDay(DeeprootCalendar.dayFor(date))

    private fun load(): Map<Int, DailyReading> {
        val text = context.assets.open("deeproot-devotional.json").bufferedReader().use { it.readText() }
        val list = JSONArray(text)
        return (0 until list.length()).associate { i ->
            val o = list.getJSONObject(i)
            val reading = DailyReading(
                day = o.getInt("day"),
                unit = o.getString("unit"),
                title = o.getString("title"),
                scripture = o.getString("scripture"),
                bigIdea = o.getString("bigIdea"),
                story = o.strings("story"),
                reflection = o.strings("reflection"),
                think = o.getString("think"),
                declarations = o.strings("declarations"),
                prayer = o.getString("prayer"),
            )
            reading.day to reading
        }
    }

    private fun JSONObject.strings(key: String): List<String> {
        val array = optJSONArray(key) ?: return emptyList()
        return (0 until array.length()).map { array.getString(it) }
    }
}

/**
 * Which reading falls on which date. The readings run in order through the year, except the
 * fourteen Easter readings (days 91 to 104), which move each year so that day 101, the cross,
 * falls on Good Friday and day 103, the empty tomb, on Easter Sunday. The last reading lands
 * on 31 December; in a leap year 29 February repeats the reading of 28 February.
 */
object DeeprootCalendar {
    private const val EASTER_FIRST = 91
    private const val EASTER_DAYS = 14
    /** How many days before Easter Sunday the Easter readings begin. */
    private const val EASTER_LEAD = 12

    fun dayFor(date: LocalDate): Int {
        val easter = easterSunday(date.year)
        val easterStart = easter.minusDays(EASTER_LEAD.toLong())
        val easterEnd = easterStart.plusDays((EASTER_DAYS - 1).toLong())
        if (!date.isBefore(easterStart) && !date.isAfter(easterEnd)) {
            return EASTER_FIRST + ChronoUnit.DAYS.between(easterStart, date).toInt()
        }
        var slot = date.dayOfYear - 1
        if (date.isLeapYear && date.monthValue > 2) slot -= 1
        if (date.isLeapYear && date.monthValue == 2 && date.dayOfMonth == 29) slot -= 1
        if (date.isAfter(easterEnd)) slot -= EASTER_DAYS
        // The other readings, in order: 1 to 90, then 105 to 365.
        val day = slot + 1
        return if (day < EASTER_FIRST) day else day + EASTER_DAYS
    }

    /** Easter Sunday in the Western calendar (the anonymous Gregorian method). */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }
}

/** Sends text straight to WhatsApp (or WhatsApp Business); falls back to the share sheet. */
fun shareToWhatsApp(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    for (app in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        try {
            context.startActivity(Intent(send).setPackage(app))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    context.startActivity(Intent.createChooser(send, "Share devotional"))
}
