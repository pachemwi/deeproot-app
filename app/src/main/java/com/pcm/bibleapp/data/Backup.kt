package com.pcm.bibleapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.pcm.bibleapp.alarm.AlarmScheduler
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

enum class BackupSchedule(val label: String, val days: Long) {
    Off("Off", 0),
    Daily("Every day", 1),
    Weekly("Every week", 7),
}

/** The automatic-backup choices, observable from Compose. They are not part of a backup themselves. */
class BackupSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(Backup.PREFS, Context.MODE_PRIVATE)

    var schedule by mutableStateOf(BackupSchedule.Off)
        private set
    /** The folder the user chose for automatic backups. */
    var folder by mutableStateOf<Uri?>(null)
        private set
    /** When the last automatic backup succeeded, or 0 for never. */
    var lastTime by mutableLongStateOf(0L)
        private set
    /** Why the last automatic backup failed, or null if it worked. */
    var lastError by mutableStateOf<String?>(null)
        private set

    init {
        reload()
    }

    /** Reads the saved values again; the background backup changes them behind our back. */
    fun reload() {
        schedule = BackupSchedule.entries.firstOrNull { it.name == prefs.getString("schedule", null) } ?: BackupSchedule.Off
        folder = prefs.getString("folder", null)?.let(Uri::parse)
        lastTime = prefs.getLong("lastTime", 0L)
        lastError = prefs.getString("lastError", null)
    }

    fun updateSchedule(value: BackupSchedule) {
        schedule = value
        prefs.edit().putString("schedule", value.name).apply()
    }

    fun updateFolder(value: Uri) {
        folder = value
        prefs.edit().putString("folder", value.toString()).apply()
    }

    /** The folder as a person would say it, such as "Documents/Bible backups". */
    val folderName: String?
        get() = folder?.let { uri ->
            runCatching { DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifEmpty { "Phone storage" } }.getOrNull()
        }
}

/** Backing up and restoring everything the user has made or chosen in the app. */
object Backup {
    const val PREFS = "backup"
    private const val FILE_PREFIX = "bible-app-backup-"
    private const val KEEP = 10
    private const val WORK_NAME = "auto-backup"

    /** Preference files that travel with a backup: reading preferences and alarm times. */
    private val PREFERENCE_FILES = listOf("settings", "alarms")

    fun fileName(): String = "$FILE_PREFIX${LocalDate.now()}.json"

    /** Everything as backup text: the user's records plus their preferences and alarm times. */
    fun export(context: Context, user: UserDb): String {
        val backup = user.exportBackup(context.packageName)
        val preferences = JSONObject()
        for (file in PREFERENCE_FILES) {
            val values = JSONObject()
            for ((key, value) in context.getSharedPreferences(file, Context.MODE_PRIVATE).all) {
                val type = when (value) {
                    is Boolean -> "b"
                    is Int -> "i"
                    is Long -> "l"
                    is Float -> "f"
                    is String -> "s"
                    else -> continue
                }
                values.put(key, JSONObject().put("t", type).put("v", value))
            }
            preferences.put(file, values)
        }
        return backup.put("preferences", preferences).toString(2)
    }

    /**
     * Replaces the user's records, preferences and alarm times with those in a backup, and sets the
     * alarms again. Older backups without preferences restore the records only.
     */
    fun restore(context: Context, user: UserDb, text: String) {
        val backup = JSONObject(text)
        user.importBackup(backup, context.packageName)
        val preferences = backup.optJSONObject("preferences") ?: return
        for (file in PREFERENCE_FILES) {
            val values = preferences.optJSONObject(file) ?: continue
            val editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit().clear()
            for (key in values.keys()) {
                val item = values.getJSONObject(key)
                when (item.optString("t")) {
                    "b" -> editor.putBoolean(key, item.getBoolean("v"))
                    "i" -> editor.putInt(key, item.getInt("v"))
                    "l" -> editor.putLong(key, item.getLong("v"))
                    "f" -> editor.putFloat(key, item.getDouble("v").toFloat())
                    "s" -> editor.putString(key, item.getString("v"))
                }
            }
            editor.commit()
        }
        AlarmScheduler.applyAll(context)
    }

    /** A backup written to a private file that other apps (Drive, email, WhatsApp) may read once. */
    fun shareIntent(context: Context, user: UserDb): Intent {
        val dir = File(context.cacheDir, "backups").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName()).apply { writeText(export(context, user)) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/json")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, "Send backup to")
    }

    // Automatic backups to a folder on the phone -------------------------------------------------

    /** Turns the repeating background backup on or off to match the saved schedule. */
    fun applySchedule(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val schedule = BackupSchedule.entries.firstOrNull { it.name == prefs.getString("schedule", null) } ?: BackupSchedule.Off
        val work = WorkManager.getInstance(context)
        if (schedule == BackupSchedule.Off || prefs.getString("folder", null) == null) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(schedule.days, TimeUnit.DAYS).build()
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** True when a scheduled backup is overdue, for example because the phone held the background job back. */
    fun isOverdue(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val schedule = BackupSchedule.entries.firstOrNull { it.name == prefs.getString("schedule", null) } ?: BackupSchedule.Off
        if (schedule == BackupSchedule.Off || prefs.getString("folder", null) == null) return false
        return System.currentTimeMillis() - prefs.getLong("lastTime", 0L) > TimeUnit.DAYS.toMillis(schedule.days)
    }

    /**
     * Writes today's backup into the chosen folder, replacing an earlier one from today and keeping
     * only the newest [KEEP] files. Records the outcome and returns null on success or the reason
     * it failed.
     */
    @Synchronized
    fun runNow(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val error = try {
            val tree = prefs.getString("folder", null)?.let(Uri::parse) ?: error("No backup folder has been chosen")
            val resolver = context.contentResolver
            val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val text = UserDb(context).use { export(context, it) }

            val name = fileName()
            val existing = backupsIn(context, tree)
            existing.filter { it.first == name }.forEach { DocumentsContract.deleteDocument(resolver, it.second) }
            val file = DocumentsContract.createDocument(resolver, folder, "application/json", name)
                ?: error("The backup folder could not be written to")
            (resolver.openOutputStream(file) ?: error("The backup file could not be opened")).use {
                it.write(text.toByteArray(Charsets.UTF_8))
            }
            // Names carry the date, so sorting them puts the oldest first.
            val older = existing.filter { it.first != name }.sortedBy { it.first }
            older.dropLast(KEEP - 1).forEach { DocumentsContract.deleteDocument(resolver, it.second) }
            null
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
        prefs.edit().apply {
            if (error == null) putLong("lastTime", System.currentTimeMillis()).remove("lastError") else putString("lastError", error)
        }.apply()
        return error
    }

    /** The app's backup files in a folder: name and address. */
    private fun backupsIn(context: Context, tree: Uri): List<Pair<String, Uri>> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return context.contentResolver.query(children, columns, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(FILE_PREFIX) && name.endsWith(".json")) {
                        add(name to DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)))
                    }
                }
            }
        }.orEmpty()
    }
}

/** The background job behind the automatic backup. */
class BackupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = if (Backup.runNow(applicationContext) == null) Result.success() else Result.retry()
}
