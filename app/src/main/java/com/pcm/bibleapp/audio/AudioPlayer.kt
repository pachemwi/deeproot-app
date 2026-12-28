package com.pcm.bibleapp.audio

import android.content.Context
import android.os.Build
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pcm.bibleapp.data.BibleDb
import com.pcm.bibleapp.data.Book
import com.pcm.bibleapp.data.Verse
import java.util.Locale
import java.util.concurrent.Executors

enum class SleepTimer(val label: String, val minutes: Int) {
    Off("No timer", 0),
    Quarter("15 minutes", 15),
    Half("30 minutes", 30),
    Hour("1 hour", 60),
    EndOfChapter("End of this chapter", 0),
}

/**
 * Reads the Bible aloud, carrying on from chapter to chapter. The WEB New Testament plays a human
 * recording ([HumanVoice]) where one can be reached; everything else uses the phone's own
 * text-to-speech voice, one verse at a time. There is one player for the whole app; its state can be watched
 * from Compose. [AudioService] keeps it alive and shows its controls while the screen is off.
 */
object AudioPlayer {
    val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

    /** True from Listen until Stop, whether reading or paused. */
    var active by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var bookId by mutableIntStateOf(0)
        private set
    var bookName by mutableStateOf("")
        private set
    var chapter by mutableIntStateOf(0)
        private set
    /** The verse being read; 0 while the chapter is being announced. */
    var verse by mutableIntStateOf(0)
        private set
    var translation by mutableStateOf("")
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var sleep by mutableStateOf(SleepTimer.Off)
        private set
    /** True while the current chapter is the human recording rather than the phone's voice. */
    var human by mutableStateOf(false)
        private set
    /** Set when reading could not start, for example because the phone has no voice installed. */
    var error by mutableStateOf<String?>(null)

    /** Called on the main thread whenever what the notification shows may have changed. */
    var onChange: (() -> Unit)? = null

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private val loader = Executors.newSingleThreadExecutor()
    private var db: BibleDb? = null
    private var books: List<Book> = emptyList()
    private var verses: List<Verse> = emptyList()
    private var tts: TextToSpeech? = null
    private var ready = false
    /** Work waiting for the phone's voice to finish starting up. */
    private var whenReady: (() -> Unit)? = null
    private var media: MediaPlayer? = null
    private var mediaReady = false
    /** Set while paused for a short interruption (a call, a voice note), so reading carries on after it. */
    private var interrupted = false
    /** Raised each time the queue is rebuilt, so callbacks from an abandoned queue are ignored. */
    private var generation = 0
    private var focusRequest: AudioFocusRequest? = null
    private val sleepNow = Runnable { pause() }

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Starts reading a chapter aloud from [fromVerse] (or its beginning). */
    fun play(context: Context, targetBook: Int, targetChapter: Int, fromVerse: Int?, inTranslation: String) {
        app = context.applicationContext
        if (speed == 1f) speed = app.getSharedPreferences("audio", Context.MODE_PRIVATE).getFloat("speed", 1f)
        error = null
        translation = inTranslation
        active = true
        playing = true
        AudioService.start(app)
        load(targetBook, targetChapter, fromVerse)
    }

    /** Runs [then] once the phone's voice is ready, starting it the first time it is needed. */
    private fun withVoice(then: () -> Unit) {
        if (ready) return then()
        whenReady = then
        if (tts != null) return
        tts = TextToSpeech(app) { status ->
            main.post {
                if (status != TextToSpeech.SUCCESS) {
                    tts = null
                    fail("This phone has no text-to-speech voice. Install one under Settings, General management, Text-to-speech.")
                    return@post
                }
                prepareVoice()
                ready = true
                whenReady?.let { whenReady = null; if (active) it() }
            }
        }
    }

    /** Starts the current chapter with the human recording if there is one, otherwise the phone's voice. */
    private fun startReading() {
        val source = HumanVoice.source(app, translation, bookId, chapter)
        if (source != null) startHuman(source) else {
            human = false
            withVoice { if (playing) speakFromCurrent() }
        }
    }

    private fun startHuman(source: String) {
        if (!requestFocus()) {
            pause()
            return
        }
        releaseMedia()
        tts?.stop()
        human = true
        verse = 0
        val queue = ++generation
        val player = MediaPlayer()
        media = player
        try {
            player.setAudioAttributes(attributes)
            player.setDataSource(source)
            player.setOnPreparedListener {
                if (queue != generation) return@setOnPreparedListener
                mediaReady = true
                if (playing) playMedia()
            }
            player.setOnCompletionListener { if (queue == generation) chapterFinished() }
            player.setOnErrorListener { _, _, _ ->
                if (queue == generation) useVoiceInstead()
                true
            }
            player.prepareAsync()
            // A connection that is on but not working can leave a recording loading for minutes.
            main.postDelayed({ if (queue == generation && human && !mediaReady) useVoiceInstead() }, 15_000)
        } catch (e: Exception) {
            releaseMedia()
            human = false
            withVoice { if (playing) speakFromCurrent() }
        }
        onChange?.invoke()
    }

    /** The recording could not be reached, so the phone's voice reads the chapter instead. */
    private fun useVoiceInstead() {
        releaseMedia()
        human = false
        generation++
        error = "The recorded voice could not be loaded, so the phone's voice is reading."
        withVoice { if (playing) speakFromCurrent() }
    }

    private fun playMedia() {
        val player = media ?: return
        player.start()
        // Changing the speed of a paused player would start it, so it is only set once playing.
        try {
            player.playbackParams = player.playbackParams.setSpeed(speed)
        } catch (e: Exception) {
            // Some phones cannot change the speed of a recording; it plays at normal speed.
        }
        onChange?.invoke()
    }

    private fun releaseMedia() {
        media?.let {
            it.setOnCompletionListener(null)
            it.setOnErrorListener(null)
            it.release()
        }
        media = null
        mediaReady = false
    }

    private fun prepareVoice() {
        val engine = tts ?: return
        val wanted = if (Locale.getDefault().language == "en") Locale.getDefault() else Locale.UK
        if (engine.setLanguage(wanted) < TextToSpeech.LANG_AVAILABLE) engine.setLanguage(Locale.US)
        engine.setAudioAttributes(attributes)
        engine.setSpeechRate(speed)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {
                val (queue, number) = parse(id) ?: return
                main.post { if (queue == generation) { verse = number; onChange?.invoke() } }
            }

            override fun onDone(id: String) {
                val (queue, number) = parse(id) ?: return
                main.post { if (queue == generation && number == verses.lastOrNull()?.number) chapterFinished() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String) {
                main.post { if (parse(id)?.first == generation) fail("The phone's voice stopped unexpectedly.") }
            }
        })
    }

    private fun parse(id: String): Pair<Int, Int>? {
        val parts = id.split(':')
        return (parts.getOrNull(0)?.toIntOrNull() ?: return null) to (parts.getOrNull(1)?.toIntOrNull() ?: return null)
    }

    /** Fetches a chapter off the main thread, then reads it if still playing. */
    private fun load(targetBook: Int, targetChapter: Int, fromVerse: Int?) {
        val wanted = translation
        loader.execute {
            val source = db ?: BibleDb(app).also { db = it }
            if (books.isEmpty()) books = source.books()
            val loaded = source.verses(wanted, targetBook, targetChapter)
            main.post {
                if (!active) return@post
                val book = books.firstOrNull { it.id == targetBook }
                if (book == null || loaded.isEmpty()) {
                    fail("This chapter could not be read aloud.")
                    return@post
                }
                bookId = targetBook
                bookName = book.name
                chapter = targetChapter
                verses = loaded
                verse = fromVerse?.takeIf { v -> loaded.any { it.number == v } } ?: 0
                human = HumanVoice.source(app, translation, targetBook, targetChapter) != null
                if (playing) startReading() else onChange?.invoke()
            }
        }
    }

    /** Rebuilds the speech queue from the current verse to the end of the chapter. */
    private fun speakFromCurrent() {
        val engine = tts ?: return
        if (!requestFocus()) {
            pause()
            return
        }
        generation++
        engine.stop()
        engine.setSpeechRate(speed)
        val params = Bundle()
        if (verse == 0) {
            val book = books.firstOrNull { it.id == bookId }
            val title = if (book?.chapters == 1) bookName else "$bookName, chapter $chapter"
            engine.speak(title, TextToSpeech.QUEUE_ADD, params, "$generation:0")
            engine.playSilentUtterance(500, TextToSpeech.QUEUE_ADD, "$generation:-1")
        }
        for (item in verses) {
            if (item.number < verse) continue
            engine.speak(item.text, TextToSpeech.QUEUE_ADD, params, "$generation:${item.number}")
        }
        onChange?.invoke()
    }

    private fun chapterFinished() {
        if (sleep == SleepTimer.EndOfChapter) {
            sleep = SleepTimer.Off
            playing = false
            abandonFocus()
            step(1, autoPlay = false)
            return
        }
        step(1, autoPlay = true)
    }

    /** Moves to the next (+1) or previous (-1) chapter; stops at either end of the Bible. */
    private fun step(direction: Int, autoPlay: Boolean) {
        val book = books.firstOrNull { it.id == bookId } ?: return
        val (nextBook, nextChapter) = when {
            direction > 0 && chapter < book.chapters -> book.id to chapter + 1
            direction > 0 -> (books.firstOrNull { it.id == book.id + 1 } ?: run { stop(); return }).id to 1
            chapter > 1 -> book.id to chapter - 1
            else -> (books.firstOrNull { it.id == book.id - 1 } ?: return).let { it.id to it.chapters }
        }
        if (autoPlay) playing = true
        generation++
        tts?.stop()
        releaseMedia()
        load(nextBook, nextChapter, null)
    }

    fun nextChapter() = step(1, autoPlay = playing)

    fun previousChapter() = step(-1, autoPlay = playing)

    fun pause() {
        if (!active) return
        interrupted = false
        playing = false
        if (human && media != null) {
            // A recording keeps its place, so Play carries on from where it stopped.
            if (mediaReady && media?.isPlaying == true) media?.pause()
        } else {
            generation++
            tts?.stop()
        }
        abandonFocus()
        main.removeCallbacks(sleepNow)
        if (sleep != SleepTimer.EndOfChapter) sleep = SleepTimer.Off
        onChange?.invoke()
    }

    fun resume() {
        if (!active) return
        playing = true
        when {
            human && media != null && mediaReady -> if (requestFocus()) playMedia() else pause()
            human && media != null -> Unit // still loading; it starts when ready
            else -> startReading()
        }
    }

    fun toggle() = if (playing) pause() else resume()

    fun stop() {
        active = false
        interrupted = false
        playing = false
        generation++
        tts?.stop()
        releaseMedia()
        human = false
        abandonFocus()
        main.removeCallbacks(sleepNow)
        sleep = SleepTimer.Off
        onChange?.invoke()
        if (::app.isInitialized) AudioService.stop(app)
    }

    fun changeSpeed(value: Float) {
        speed = value
        if (::app.isInitialized) app.getSharedPreferences("audio", Context.MODE_PRIVATE).edit().putFloat("speed", value).apply()
        if (human) {
            if (playing && mediaReady) playMedia()
            return
        }
        // The new speed takes effect from the start of the verse being read.
        if (playing && ready) speakFromCurrent()
    }

    fun changeSleep(value: SleepTimer) {
        sleep = value
        main.removeCallbacks(sleepNow)
        if (value.minutes > 0) main.postDelayed(sleepNow, value.minutes * 60_000L)
    }

    private fun fail(message: String) {
        error = message
        stop()
    }

    // Other sounds: stop reading for a phone call or another player, and do not talk over them.

    /**
     * What to do when another sound starts. A notification tone only asks for a moment of quiet
     * (CAN_DUCK): the recording dips its volume and the phone's voice carries on. A call or voice
     * note takes the sound for a while (TRANSIENT): reading pauses and carries on by itself after.
     * Another music or video app takes it for good (LOSS): reading pauses until Play is pressed.
     */
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        main.post {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> media?.setVolume(0.2f, 0.2f)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> holdForInterruption()
                AudioManager.AUDIOFOCUS_LOSS -> { interrupted = false; pause() }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    media?.setVolume(1f, 1f)
                    if (interrupted && active && !playing) {
                        interrupted = false
                        resume()
                    }
                }
            }
        }
    }

    /** Pauses for a short interruption, keeping the sleep timer and the claim on the sound. */
    private fun holdForInterruption() {
        if (!active || !playing) return
        interrupted = true
        playing = false
        if (human && media != null) {
            if (mediaReady && media?.isPlaying == true) media?.pause()
        } else {
            generation++
            tts?.stop()
        }
        onChange?.invoke()
    }

    private fun requestFocus(): Boolean {
        val manager = app.getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            return manager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) ==
                AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener, main)
            .build()
            .also { focusRequest = it }
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            app.getSystemService(AudioManager::class.java).abandonAudioFocus(focusListener)
            return
        }
        val request = focusRequest ?: return
        app.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(request)
    }
}
