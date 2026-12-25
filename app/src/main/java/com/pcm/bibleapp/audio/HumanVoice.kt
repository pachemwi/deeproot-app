package com.pcm.bibleapp.audio

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Winfred W. Henson's recording of the World English Bible New Testament: a real human voice,
 * used instead of the phone's voice when reading WEB from Matthew to Revelation.
 *
 * Chapters are streamed from the Deeproot site while online, or played from books the reader has
 * downloaded ahead of time for offline listening (about 1 MB a chapter). Sizes come from
 * assets/web_audio.json, written by tools/build-web-audio.mjs.
 */
object HumanVoice {
    const val TRANSLATION = "WEB"
    const val NARRATOR = "Winfred W. Henson"
    private const val BASE = "https://deeproot-bible.deeproot-ios.workers.dev/audio/web/"
    val BOOKS = 40..66

    class BookInfo(val chapters: Int, val bytes: Long)

    /** Per book: how far a download has got, from 0 to 1, while it is running. */
    val progress = mutableStateMapOf<Int, Float>()
    /** Raised whenever a book is downloaded or removed, so screens can refresh. */
    var changes by mutableStateOf(0)
        private set
    /** The last download problem, for showing once. */
    var error by mutableStateOf<String?>(null)

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val cancelled = mutableSetOf<Int>()
    private var info: Map<Int, BookInfo>? = null

    fun books(context: Context): Map<Int, BookInfo> = info ?: run {
        val json = JSONObject(context.assets.open("web_audio.json").bufferedReader().use { it.readText() })
        val list = json.getJSONObject("books")
        BOOKS.associateWith { id -> list.getJSONObject(id.toString()).let { BookInfo(it.getInt("chapters"), it.getLong("bytes")) } }
            .also { info = it }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** The reader's choice; on by default. Stored with the other settings so it is backed up. */
    fun enabled(context: Context) = prefs(context).getBoolean("humanVoice", true)

    fun setEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("humanVoice", value).apply()
        changes++
    }

    fun covers(translation: String, bookId: Int) = translation == TRANSLATION && bookId in BOOKS

    private fun dir(context: Context, bookId: Int) = File(context.filesDir, "audio/web/$bookId")

    fun file(context: Context, bookId: Int, chapter: Int) = File(dir(context, bookId), "%03d.mp3".format(chapter))

    fun url(bookId: Int, chapter: Int) = BASE + "$bookId/%03d.mp3".format(chapter)

    fun isDownloaded(context: Context, bookId: Int): Boolean {
        val chapters = books(context)[bookId]?.chapters ?: return false
        return (1..chapters).all { file(context, bookId, it).exists() }
    }

    fun downloadedBytes(context: Context): Long =
        File(context.filesDir, "audio/web").walkTopDown().filter { it.isFile && it.extension == "mp3" }.sumOf { it.length() }

    @Suppress("DEPRECATION")
    fun online(context: Context): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.activeNetworkInfo?.isConnected == true

    /**
     * Where the recording of a chapter can be played from right now: the downloaded file, the
     * web address while online, or null when the phone's voice must be used instead.
     */
    fun source(context: Context, translation: String, bookId: Int, chapter: Int): String? {
        if (!covers(translation, bookId) || !enabled(context)) return null
        val local = file(context, bookId, chapter)
        if (local.exists()) return local.absolutePath
        return if (online(context)) url(bookId, chapter) else null
    }

    /** Downloads every chapter of a book in the background; chapters already saved are skipped. */
    fun download(context: Context, bookId: Int) {
        val app = context.applicationContext
        val chapters = books(app)[bookId]?.chapters ?: return
        if (bookId in progress) return
        synchronized(cancelled) { cancelled.remove(bookId) }
        progress[bookId] = 0f
        worker.execute {
            try {
                dir(app, bookId).mkdirs()
                for (chapter in 1..chapters) {
                    if (synchronized(cancelled) { bookId in cancelled }) break
                    val target = file(app, bookId, chapter)
                    if (!target.exists()) fetch(url(bookId, chapter), target)
                    val done = chapter / chapters.toFloat()
                    main.post { if (bookId in progress) progress[bookId] = done }
                }
            } catch (e: Exception) {
                main.post { error = "The download stopped. Check the internet connection and try again." }
            }
            main.post { progress.remove(bookId); changes++ }
        }
    }

    fun cancel(bookId: Int) {
        synchronized(cancelled) { cancelled.add(bookId) }
    }

    fun remove(context: Context, bookId: Int) {
        cancel(bookId)
        worker.execute {
            dir(context.applicationContext, bookId).deleteRecursively()
            main.post { changes++ }
        }
    }

    private fun fetch(address: String, target: File) {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode != 200) throw IllegalStateException("HTTP ${connection.responseCode}")
            val part = File(target.path + ".part")
            connection.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            if (!part.renameTo(target)) throw IllegalStateException("could not save")
        } finally {
            connection.disconnect()
        }
    }
}
