package com.pcm.bibleapp.alarm

import android.content.Context

enum class AlarmKind(
    val id: String,
    val title: String,
    val message: String,
    val verse: String,
    val verseRef: String,
    val defaultHour: Int,
) {
    Prayer(
        "prayer", "Prayer", "Time to pray",
        "Pray without ceasing.", "1 Thessalonians 5:17", 5,
    ),
    Study(
        "study", "Bible study", "Time for Bible study",
        "Thy word is a lamp unto my feet, and a light unto my path.", "Psalm 119:105", 20,
    ),
    Devotional(
        "devotional", "Devotional", "Time for your devotional",
        "My voice shalt thou hear in the morning, O LORD.", "Psalm 5:3", 6,
    );

    companion object {
        fun byId(id: String?): AlarmKind? = entries.firstOrNull { it.id == id }
    }
}

data class AlarmSetting(val enabled: Boolean, val hour: Int, val minute: Int)

/** The user's chosen alarm times. */
class AlarmStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    fun get(kind: AlarmKind) = AlarmSetting(
        enabled = prefs.getBoolean("${kind.id}.enabled", false),
        hour = prefs.getInt("${kind.id}.hour", kind.defaultHour),
        minute = prefs.getInt("${kind.id}.minute", 0),
    )

    fun set(kind: AlarmKind, setting: AlarmSetting) {
        prefs.edit()
            .putBoolean("${kind.id}.enabled", setting.enabled)
            .putInt("${kind.id}.hour", setting.hour)
            .putInt("${kind.id}.minute", setting.minute)
            .apply()
    }
}
