package com.pcm.bibleapp

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.content.Intent
import com.pcm.bibleapp.data.Backup
import com.pcm.bibleapp.data.BackupSettings
import com.pcm.bibleapp.data.BibleDb
import com.pcm.bibleapp.data.BibleOverview
import com.pcm.bibleapp.data.BookSection
import com.pcm.bibleapp.data.RecentPlace
import com.pcm.bibleapp.data.BooksDb
import com.pcm.bibleapp.data.LibraryBook
import com.pcm.bibleapp.data.MyBook
import com.pcm.bibleapp.data.OverviewRepo
import com.pcm.bibleapp.data.Book
import com.pcm.bibleapp.data.BookCompanion
import com.pcm.bibleapp.data.ChapterCompanion
import com.pcm.bibleapp.data.ChapterQuiz
import com.pcm.bibleapp.data.QuizRepo
import com.pcm.bibleapp.data.CompanionRepo
import com.pcm.bibleapp.data.CrossRef
import com.pcm.bibleapp.data.DailyVerse
import com.pcm.bibleapp.data.VerseOfDay
import com.pcm.bibleapp.data.DailyReading
import com.pcm.bibleapp.data.DeeprootDevotional
import com.pcm.bibleapp.data.DevotionalEntry
import com.pcm.bibleapp.data.DevotionalSource
import java.time.LocalTime
import com.pcm.bibleapp.data.JournalEntry
import com.pcm.bibleapp.data.Memory
import com.pcm.bibleapp.data.MemoryVerse
import com.pcm.bibleapp.data.OutlineLine
import com.pcm.bibleapp.data.ParsedRef
import com.pcm.bibleapp.data.PlanBuilder
import com.pcm.bibleapp.data.PlanDay
import com.pcm.bibleapp.data.PlanDef
import com.pcm.bibleapp.data.PlanProgress
import com.pcm.bibleapp.data.Plans
import com.pcm.bibleapp.data.RefParser
import com.pcm.bibleapp.data.SavedVerse
import com.pcm.bibleapp.data.SearchResult
import com.pcm.bibleapp.data.SearchScope
import com.pcm.bibleapp.data.Settings
import com.pcm.bibleapp.data.TopicDetail
import com.pcm.bibleapp.data.TopicSummary
import com.pcm.bibleapp.data.UserDb
import com.pcm.bibleapp.data.Verse
import com.pcm.bibleapp.data.VerseRef
import com.pcm.bibleapp.data.VerseStudy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Tab(val label: String) { Bible("Bible"), Plans("Plans"), Study("Study"), Alarms("Alarms"), More("More") }

/** Full-screen pages that open on top of the tabs. */
enum class Overlay { Picker, Insights, Plan, Search, Saved, JournalEntry, Study, Dictionary, Topics, Memory, Quiz, Overview, Devotional, Settings, Journal, Books, Pdf, Help, BornAgain, AudioDownloads }

/** Where the reader should scroll after a chapter loads; a null verse means the top. */
class ScrollRequest(val verse: Int?)

/** Verses looked up from a written reference, for showing in a pop-up. Empty [text] means a whole chapter. */
class ShownPassage(val label: String, val text: String, val bookId: Int, val chapter: Int, val verse: Int?)

/** The quiz on screen: a chapter's, or (with no [book]) the one on the Bible overview. */
class ActiveQuiz(val title: String, val quiz: ChapterQuiz, val book: Book?, val chapter: Int)

/** A passage to come back to, with its name for the button, such as "John 3:16". */
class ReturnPlace(val bookId: Int, val chapter: Int, val verse: Int?, val label: String)

private val STRONGS_NUMBER = Regex("[HhGg]\\d{1,4}")

class AppViewModel(app: Application) : AndroidViewModel(app) {

    val settings = Settings(app)
    private val bible = BibleDb(app)
    private val deeproot = DeeprootDevotional(app)
    private val user = UserDb(app)
    private val companion = CompanionRepo(app)
    private val quizzes = QuizRepo(app)
    private val overviews = OverviewRepo(app)
    private val booksDb = BooksDb(app)

    // Navigation
    var tab by mutableStateOf(Tab.Bible)
    val overlays = mutableStateListOf<Overlay>()

    // Reader
    var books by mutableStateOf<List<Book>>(emptyList())
        private set
    var book by mutableStateOf<Book?>(null)
        private set
    var chapter by mutableIntStateOf(1)
        private set
    var verses by mutableStateOf<List<Verse>>(emptyList())
        private set
    var highlights by mutableStateOf<Map<Int, Int>>(emptyMap())
        private set
    var bookmarks by mutableStateOf<Set<Int>>(emptySet())
        private set
    /** Verses of the open chapter that have a journal entry. */
    var journalVerses by mutableStateOf<Set<Int>>(emptySet())
        private set
    /** Section titles of the open chapter, by the verse each one comes before. */
    var sectionTitles by mutableStateOf<Map<Int, String>>(emptyMap())
        private set
    var bookCompanion by mutableStateOf<BookCompanion?>(null)
        private set
    var chapterCompanion by mutableStateOf<ChapterCompanion?>(null)
        private set
    /** Set whenever a chapter finishes loading, so the reader knows where to scroll. */
    var scrollRequest by mutableStateOf<ScrollRequest?>(null)
        private set
    /** The passage a cross-reference was followed from, while the reader is away from it. */
    var returnPlace by mutableStateOf<ReturnPlace?>(null)
        private set
    /** The last request the reader acted on. */
    var handledScrollRequest: ScrollRequest? = null
    var error by mutableStateOf<String?>(null)
        private set

    // Chapter quiz
    /** The quiz for the chapter being read, if there is one. */
    var chapterQuiz by mutableStateOf<ChapterQuiz?>(null)
        private set
    /** The best percentage scored on it so far. */
    var quizBest by mutableStateOf<Int?>(null)
        private set

    /** The quiz that is open. */
    var activeQuiz by mutableStateOf<ActiveQuiz?>(null)
        private set

    // Christian books
    var library by mutableStateOf<List<LibraryBook>>(emptyList())
        private set
    /** Where the reader is in each book they have opened: book id to section number. */
    var bookProgress by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** The book whose contents are showing; null shows the list of books. */
    var openBook by mutableStateOf<LibraryBook?>(null)
        private set
    var bookSections by mutableStateOf<List<BookSection>>(emptyList())
        private set
    /** The section being read; null shows the book's contents. */
    var openSection by mutableStateOf<BookSection?>(null)
        private set
    var bookParagraphs by mutableStateOf<List<String>>(emptyList())
        private set

    /** PDFs of the reader's own, added from their phone. */
    var myBooks by mutableStateOf<List<MyBook>>(emptyList())
        private set
    /** The one being read. */
    var openPdf by mutableStateOf<MyBook?>(null)
        private set

    // Daily devotional
    var devotionalDate by mutableStateOf(LocalDate.now())
        private set
    var devotionalEvening by mutableStateOf(false)
        private set
    /** The reading on screen; null while it loads or when [devotionalMissing]. */
    var devotionalEntry by mutableStateOf<DevotionalEntry?>(null)
        private set
    var devotionalMissing by mutableStateOf(false)
        private set
    var devotionalRead by mutableStateOf(false)
        private set
    /** The Deeproot Daily reading on screen, when that is the devotional chosen. */
    var dailyReading by mutableStateOf<DailyReading?>(null)
        private set
    /** Today’s Deeproot Daily reading, for the card shown when the app opens. */
    var todayReading by mutableStateOf<DailyReading?>(null)
        private set

    // Bible overview
    var overview by mutableStateOf<BibleOverview?>(null)
        private set
    /** Which of its sections are open; the first starts open. */
    val overviewOpen = mutableStateListOf(0)

    // Memory verses
    /** Every verse being learned, soonest review first, with its text in the reading translation. */
    var memoryVerses by mutableStateOf<List<Pair<MemoryVerse, VerseRef>>>(emptyList())
        private set

    // Verse of the day
    var verseOfDay by mutableStateOf<DailyVerse?>(null)
        private set
    /** True while the verse of the day should be on screen; it starts that way when the app opens. */
    var showVerseOfDay by mutableStateOf(settings.verseOfDay)

    // Search
    var searchQuery by mutableStateOf("")
    var searchScope by mutableStateOf(SearchScope.All)
    var searchResult by mutableStateOf<SearchResult?>(null)
        private set
    var searching by mutableStateOf(false)
        private set

    // Saved
    var savedBookmarks by mutableStateOf<List<Pair<SavedVerse, VerseRef>>>(emptyList())
        private set
    var savedHighlights by mutableStateOf<List<Pair<SavedVerse, VerseRef>>>(emptyList())
        private set

    // Reading plans
    /** The day-by-day readings of every plan, worked out once at start-up. */
    var schedules by mutableStateOf<Map<String, List<PlanDay>>>(emptyMap())
        private set
    /** Progress in the plans the user has joined, by plan id. */
    var planProgress by mutableStateOf<Map<String, PlanProgress>>(emptyMap())
        private set
    /** Days in a row, up to today, on which at least one plan day was ticked. */
    var streak by mutableIntStateOf(0)
        private set
    var openPlanId by mutableStateOf<String?>(null)
        private set
    /** Set while reading a passage opened from a plan, so the reader can offer a way back. */
    var readingFromPlan by mutableStateOf<String?>(null)
        private set

    // Journal
    var journalEntries by mutableStateOf<List<JournalEntry>>(emptyList())
        private set
    var journalQuery by mutableStateOf("")
    /** The entry open in the editor. */
    var editingEntry by mutableStateOf<JournalEntry?>(null)
        private set
    /** Text of the verse the open entry is about, in the current translation. */
    var editingVerseText by mutableStateOf<String?>(null)
        private set

    // Study tools
    /** What the study page is showing; null while it loads. */
    var study by mutableStateOf<VerseStudy?>(null)
        private set
    /** Which part of the study page is showing: see STUDY_TABS in StudyScreen. */
    var studyTab by mutableIntStateOf(0)
    /** The translation the cross-references are shown in. */
    val crossRefTranslation: String get() = settings.crossRefTranslation ?: settings.translation
    var dictionaryQuery by mutableStateOf("")
        private set
    var dictionaryTerms by mutableStateOf<List<String>>(emptyList())
        private set
    /** The dictionary article being read: its headword and text. */
    var dictionaryArticle by mutableStateOf<Pair<String, String>?>(null)
        private set

    // Topics
    var topicQuery by mutableStateOf("")
        private set
    var topicList by mutableStateOf<List<TopicSummary>>(emptyList())
        private set
    /** The topic being read; null shows the list. */
    var topicDetail by mutableStateOf<TopicDetail?>(null)
        private set
    /** A topic with exactly the name typed into Bible search, offered above the results. */
    var searchTopic by mutableStateOf<TopicSummary?>(null)
        private set

    private var loadJob: Job? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                books = withContext(Dispatchers.IO) { bible.books() }
                val start = books.firstOrNull { it.id == settings.lastBookId } ?: books.first()
                open(start, settings.lastChapter.coerceIn(1, start.chapters), remember = false)
                loadVerseOfDay()
                refreshMemoryVerses()
                warmUpOriginalLanguages()
                startAutomaticBackup()
                val sizes = withContext(Dispatchers.IO) { bible.chapterSizes() }
                verseCounts = sizes.associate { (it.bookId to it.chapter) to it.verses }
                schedules = withContext(Dispatchers.Default) {
                    Plans.all.associate { it.id to PlanBuilder.build(it, sizes) }
                }
                refreshPlans()
            } catch (e: Exception) {
                error = "The Bible text could not be loaded: ${e.message}"
            }
        }
    }

    /**
     * Gets the phone's Hebrew and Greek lettering ready in the background. Pointed Hebrew is the
     * slowest script to lay out, and without this the first Old Testament study page pays for
     * loading its font while the reader waits.
     */
    private fun warmUpOriginalLanguages() {
        viewModelScope.launch(Dispatchers.Default) {
            runCatching {
                val paint = android.graphics.Paint()
                for (size in listOf(40f, 48f, 56f)) {
                    paint.textSize = size
                    paint.measureText("רֵאשִׁית אֱלֹהִים אָב rêʼshîyth")
                    paint.measureText("ἀγάπη λόγος agápē")
                }
            }
        }
    }

    /** Looks up today's verse in the translation being read. */
    private suspend fun loadVerseOfDay() {
        todayReading = withContext(Dispatchers.IO) { runCatching { deeproot.forDate(LocalDate.now()) }.getOrNull() }
        val reference = VerseOfDay.referenceFor(LocalDate.now())
        val start = RefParser.parse(reference, books) ?: return
        val first = start.verse ?: 1
        val last = VerseOfDay.endVerse(reference) ?: first
        val translation = settings.translation
        val text = withContext(Dispatchers.IO) {
            (first..last).mapNotNull { bible.verseText(translation, start.book.id, start.chapter, it) }.joinToString(" ")
        }
        if (text.isNotEmpty()) verseOfDay = DailyVerse(reference, text, start.book.id, start.chapter, first)
    }

    /** Shows the verse of the day on request, from the More page. */
    fun openVerseOfDay() {
        viewModelScope.launch {
            loadVerseOfDay()
            showVerseOfDay = true
        }
    }

    /**
     * Opens a chapter, at [verse] if one is given. [remember] puts it in the recent list: it is
     * false for page turns the reader did not choose as a destination, such as Next chapter.
     */
    fun open(target: Book, targetChapter: Int, verse: Int? = null, remember: Boolean = true) {
        book = target
        chapter = targetChapter
        settings.saveLastPosition(target.id, targetChapter)
        if (remember) settings.addRecent(RecentPlace(target.id, targetChapter, verse))
        loadChapter(verse)
    }

    /** Verses in each chapter (King James numbering), by book id and chapter; empty until loaded. */
    var verseCounts by mutableStateOf<Map<Pair<Int, Int>, Int>>(emptyMap())
        private set

    /** A place written for people: "John 3:16", "John 3", or "Jude 5" for a one-chapter book. */
    fun placeLabel(bookId: Int, chapter: Int, verse: Int?): String {
        val target = books.firstOrNull { it.id == bookId } ?: return ""
        return buildString {
            append(target.name)
            if (target.chapters > 1) append(" ").append(chapter)
            if (verse != null) append(if (target.chapters > 1) ":" else " ").append(verse)
        }
    }

    /** Opens a passage from the recent list. */
    fun openRecent(place: RecentPlace) = openById(place.bookId, place.chapter, place.verse)

    fun open(ref: ParsedRef) = open(ref.book, ref.chapter, ref.verse)

    fun openById(bookId: Int, targetChapter: Int, verse: Int?, remember: Boolean = true) {
        val target = books.firstOrNull { it.id == bookId } ?: return
        open(target, targetChapter, verse, remember)
    }

    /** Opens a place in the reader and brings the reader to the front. */
    fun showInReader(bookId: Int, targetChapter: Int, verse: Int?) {
        openById(bookId, targetChapter, verse)
        overlays.clear()
        tab = Tab.Bible
        readingFromPlan = null
        returnPlace = null
    }

    /**
     * Follows a reference away from the passage being read, remembering that passage so the
     * reader can offer a way back. Following several references in a row keeps the first one.
     */
    fun followReference(fromVerse: Int?, bookId: Int, targetChapter: Int, verse: Int?) {
        val from = book
        if (returnPlace == null && from != null && (from.id != bookId || chapter != targetChapter)) {
            val label = buildString {
                append(from.name)
                if (from.chapters > 1) append(" ").append(chapter)
                if (fromVerse != null) append(if (from.chapters > 1) ":" else " ").append(fromVerse)
            }
            returnPlace = ReturnPlace(from.id, chapter, fromVerse, label)
        }
        openById(bookId, targetChapter, verse)
        overlays.clear()
        tab = Tab.Bible
    }

    /** Goes back to the passage a reference was followed from. */
    fun returnToPlace() {
        val place = returnPlace ?: return
        returnPlace = null
        openById(place.bookId, place.chapter, place.verse, remember = false)
    }

    fun forgetReturnPlace() {
        returnPlace = null
    }

    /** Brings a tab to the front, closing any page that is open on top. */
    fun goToTab(target: Tab) {
        overlays.clear()
        tab = target
    }

    fun parseRef(text: String): ParsedRef? = RefParser.parse(text, books)

    val hasPrevious: Boolean get() = book?.let { it.id > 1 || chapter > 1 } ?: false
    val hasNext: Boolean get() = book?.let { it.id < books.size || chapter < it.chapters } ?: false

    fun previousChapter() {
        val current = book ?: return
        if (chapter > 1) {
            open(current, chapter - 1, remember = false)
        } else {
            val previous = books.firstOrNull { it.id == current.id - 1 } ?: return
            open(previous, previous.chapters, remember = false)
        }
    }

    fun nextChapter() {
        val current = book ?: return
        if (chapter < current.chapters) {
            open(current, chapter + 1, remember = false)
        } else {
            val next = books.firstOrNull { it.id == current.id + 1 } ?: return
            open(next, 1, remember = false)
        }
    }

    fun changeTranslation(code: String) {
        if (code == settings.translation) return
        settings.updateTranslation(code)
        loadChapter(null, keepPosition = true)
        if (searchResult != null) runSearch()
        refreshSaved()
        refreshMemoryVerses()
    }

    private fun loadChapter(verse: Int?, keepPosition: Boolean = false) {
        val target = book ?: return
        val targetChapter = chapter
        val translation = settings.translation
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val bookNotes = companion.book(target.code)
                    LoadedChapter(
                        verses = bible.verses(translation, target.id, targetChapter),
                        sectionTitles = bible.headings(target.id, targetChapter),
                        highlights = user.highlightsIn(target.id, targetChapter),
                        bookmarks = user.bookmarksIn(target.id, targetChapter),
                        journalVerses = user.journalVersesIn(target.id, targetChapter),
                        bookNotes = bookNotes,
                        chapterNotes = bookNotes?.chapters?.get(targetChapter),
                    )
                }
                verses = loaded.verses
                sectionTitles = loaded.sectionTitles
                highlights = loaded.highlights
                bookmarks = loaded.bookmarks
                journalVerses = loaded.journalVerses
                bookCompanion = loaded.bookNotes
                chapterCompanion = loaded.chapterNotes
                error = null
                // Found separately so that reading never waits for the quiz file.
                chapterQuiz = null
                quizBest = null
                val (quiz, best) = withContext(Dispatchers.IO) {
                    quizzes.chapter(target.code, targetChapter) to user.quizBest(target.id, targetChapter)
                }
                chapterQuiz = quiz
                quizBest = best
                if (!keepPosition) {
                    scrollRequest = ScrollRequest(verse)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "This chapter could not be loaded: ${e.message}"
            }
        }
    }

    private class LoadedChapter(
        val verses: List<Verse>,
        val sectionTitles: Map<Int, String>,
        val highlights: Map<Int, Int>,
        val bookmarks: Set<Int>,
        val journalVerses: Set<Int>,
        val bookNotes: BookCompanion?,
        val chapterNotes: ChapterCompanion?,
    )

    // Bookmarks and highlights -------------------------------------------------------------

    fun toggleBookmark(verse: Int) {
        val target = book ?: return
        val on = verse !in bookmarks
        bookmarks = if (on) bookmarks + verse else bookmarks - verse
        val targetChapter = chapter
        viewModelScope.launch(Dispatchers.IO) { user.setBookmark(target.id, targetChapter, verse, on) }
    }

    fun setHighlight(verse: Int, color: Int?) {
        val target = book ?: return
        highlights = if (color == null) highlights - verse else highlights + (verse to color)
        val targetChapter = chapter
        viewModelScope.launch(Dispatchers.IO) { user.setHighlight(target.id, targetChapter, verse, color) }
    }

    fun refreshSaved() {
        val translation = settings.translation
        viewModelScope.launch {
            val (marks, lights) = withContext(Dispatchers.IO) {
                user.allBookmarks().mapNotNull { resolve(it, translation) } to
                    user.allHighlights().mapNotNull { resolve(it, translation) }
            }
            savedBookmarks = marks
            savedHighlights = lights
        }
    }

    private fun resolve(saved: SavedVerse, translation: String): Pair<SavedVerse, VerseRef>? {
        val savedBook = books.firstOrNull { it.id == saved.bookId } ?: return null
        val text = bible.verseText(translation, saved.bookId, saved.chapter, saved.verse) ?: ""
        return saved to VerseRef(saved.bookId, savedBook.name, saved.chapter, saved.verse, text)
    }

    fun removeSaved(saved: SavedVerse, isBookmark: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (isBookmark) {
                    user.setBookmark(saved.bookId, saved.chapter, saved.verse, false)
                } else {
                    user.setHighlight(saved.bookId, saved.chapter, saved.verse, null)
                }
            }
            if (saved.bookId == book?.id && saved.chapter == chapter) {
                if (isBookmark) bookmarks = bookmarks - saved.verse else highlights = highlights - saved.verse
            }
            refreshSaved()
        }
    }

    // Reading plans ------------------------------------------------------------------------

    private suspend fun refreshPlans() {
        val (progress, times) = withContext(Dispatchers.IO) {
            val starts = user.planStarts().mapValues { (id, start) ->
                PlanProgress(LocalDate.parse(start), user.planDoneDays(id))
            }
            starts to user.planCompletionTimes()
        }
        planProgress = progress
        streak = streakFrom(times)
    }

    private fun streakFrom(times: List<Long>): Int {
        val zone = ZoneId.systemDefault()
        val dates = times.mapTo(HashSet()) { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val today = LocalDate.now()
        // A streak is still alive if today's reading has not been done yet.
        var date = if (today in dates) today else today.minusDays(1)
        var count = 0
        while (date in dates) {
            count++
            date = date.minusDays(1)
        }
        return count
    }

    private fun changePlan(change: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { change() }
            refreshPlans()
        }
    }

    /** Joins a plan with Day 1 today. */
    fun startPlan(plan: PlanDef) {
        changePlan { user.setPlanStart(plan.id, LocalDate.now().toString()) }
        showPlan(plan.id)
    }

    fun showPlan(planId: String) {
        openPlanId = planId
        if (Overlay.Plan !in overlays) overlays.add(Overlay.Plan)
    }

    fun setPlanDayDone(planId: String, day: Int, done: Boolean) {
        // Update the screen straight away; the database catches up in the background.
        planProgress[planId]?.let { current ->
            val days = if (done) current.done + day else current.done - day
            planProgress = planProgress + (planId to current.copy(done = days))
        }
        changePlan { user.setPlanDayDone(planId, day, done) }
    }

    /** Moves the schedule so that the first unread day falls on today. Nothing read is lost. */
    fun catchUpPlan(plan: PlanDef) {
        val firstUnread = planProgress[plan.id]?.firstUnread(plan.days) ?: return
        val start = LocalDate.now().minusDays((firstUnread - 1).toLong())
        changePlan { user.setPlanStart(plan.id, start.toString()) }
    }

    fun restartPlan(plan: PlanDef) {
        changePlan {
            user.clearPlanProgress(plan.id)
            user.setPlanStart(plan.id, LocalDate.now().toString())
        }
    }

    fun leavePlan(plan: PlanDef) {
        overlays.remove(Overlay.Plan)
        if (readingFromPlan == plan.id) readingFromPlan = null
        changePlan { user.deletePlan(plan.id) }
    }

    /** Opens a plan reading in the reader, remembering which plan to come back to. */
    fun readFromPlan(planId: String, bookId: Int, targetChapter: Int, verse: Int?) {
        showInReader(bookId, targetChapter, verse)
        readingFromPlan = planId
    }

    fun returnToPlan() {
        readingFromPlan?.let { showPlan(it) }
    }

    // Chapter quiz -------------------------------------------------------------------------

    fun openQuiz() {
        val quiz = chapterQuiz ?: return
        val target = book ?: return
        val title = if (target.chapters == 1) target.name else "${target.name} $chapter"
        activeQuiz = ActiveQuiz(title, quiz, target, chapter)
        if (Overlay.Quiz !in overlays) overlays.add(Overlay.Quiz)
    }

    // Christian books ----------------------------------------------------------------------

    fun openLibrary() {
        if (Overlay.Books !in overlays) overlays.add(Overlay.Books)
        viewModelScope.launch {
            val (books, places) = withContext(Dispatchers.IO) { booksDb.books() to user.bookPlaces() }
            library = books
            bookProgress = places
            myBooks = withContext(Dispatchers.IO) { user.myBooks() }
        }
    }

    fun openLibraryBook(book: LibraryBook) {
        openBook = book
        openSection = null
        bookSections = emptyList()
        viewModelScope.launch { bookSections = withContext(Dispatchers.IO) { booksDb.sections(book.id) } }
    }

    /** Opens a section to read and remembers it as the reader's place in the book. */
    fun openBookSection(seq: Int) {
        val book = openBook ?: return
        val section = bookSections.firstOrNull { it.seq == seq } ?: return
        viewModelScope.launch {
            bookParagraphs = withContext(Dispatchers.IO) {
                user.saveBookPlace(book.id, seq)
                booksDb.paragraphs(book.id, seq)
            }
            openSection = section
            bookProgress = bookProgress + (book.id to seq)
        }
    }

    /** Adds a PDF the reader has just picked from their phone. Only its address and name are kept. */
    fun addMyBook(uri: String, title: String) {
        viewModelScope.launch {
            myBooks = withContext(Dispatchers.IO) {
                user.addMyBook(uri, title)
                user.myBooks()
            }
        }
    }

    fun removeMyBook(book: MyBook) {
        viewModelScope.launch {
            myBooks = withContext(Dispatchers.IO) {
                user.deleteMyBook(book.uri)
                user.myBooks()
            }
        }
    }

    fun openMyBook(book: MyBook) {
        openPdf = book
        if (Overlay.Pdf !in overlays) overlays.add(Overlay.Pdf)
    }

    fun saveMyBookPage(uri: String, page: Int) {
        myBooks = myBooks.map { if (it.uri == uri) it.copy(page = page) else it }
        viewModelScope.launch(Dispatchers.IO) { user.saveMyBookPage(uri, page) }
    }

    fun closeBookSection() {
        openSection = null
    }

    fun closeBook() {
        openBook = null
        openSection = null
    }

    // Daily devotional ---------------------------------------------------------------------

    /** Opens today's reading: the morning one before noon, the evening one after. */
    fun openDevotional() {
        if (Overlay.Devotional !in overlays) overlays.add(Overlay.Devotional)
        showDevotional(LocalDate.now(), LocalTime.now().hour >= 12)
    }

    fun showDevotional(date: LocalDate, evening: Boolean) {
        devotionalDate = date
        devotionalEvening = evening
        devotionalEntry = null
        dailyReading = null
        devotionalMissing = false
        val chosen = settings.devotional
        val source = chosen.code
        viewModelScope.launch {
            if (chosen == DevotionalSource.Deeproot) {
                val (reading, read) = withContext(Dispatchers.IO) {
                    runCatching { deeproot.forDate(date) }.getOrNull() to user.isDevotionRead(source, date.toString(), false)
                }
                dailyReading = reading
                devotionalMissing = reading == null
                devotionalRead = read
                return@launch
            }
            val (entry, read) = withContext(Dispatchers.IO) {
                bible.devotional(source, "%02d.%02d".format(date.monthValue, date.dayOfMonth), evening) to
                    user.isDevotionRead(source, date.toString(), evening)
            }
            devotionalEntry = entry
            devotionalMissing = entry == null
            devotionalRead = read
        }
    }

    fun chooseDevotional(source: DevotionalSource) {
        settings.updateDevotional(source)
        showDevotional(devotionalDate, devotionalEvening)
    }

    /** Opens today’s Deeproot Daily reading, from the card shown when the app opens. */
    fun openTodayReading() {
        settings.updateDevotional(DevotionalSource.Deeproot)
        if (Overlay.Devotional !in overlays) overlays.add(Overlay.Devotional)
        showDevotional(LocalDate.now(), false)
    }

    fun markDevotionalRead(read: Boolean) {
        devotionalRead = read
        val source = settings.devotional.code
        val day = devotionalDate.toString()
        val evening = devotionalEvening && settings.devotional != DevotionalSource.Deeproot
        viewModelScope.launch(Dispatchers.IO) { user.setDevotionRead(source, day, evening, read) }
    }

    /** Starts a journal entry about the devotional's verse, when its reference can be read. */
    fun journalFromDevotional(reference: String) {
        val ref = RefParser.parse(reference, books)
        newJournalEntry(ref?.book?.id, ref?.chapter, ref?.verse)
    }

    // Bible overview -----------------------------------------------------------------------

    fun openOverview() {
        if (Overlay.Overview !in overlays) overlays.add(Overlay.Overview)
        if (overview == null) {
            viewModelScope.launch { overview = withContext(Dispatchers.IO) { overviews.overview } }
        }
    }

    fun openOverviewQuiz() {
        val quiz = overview?.quiz ?: return
        activeQuiz = ActiveQuiz("Bible overview", quiz, null, 0)
        if (Overlay.Quiz !in overlays) overlays.add(Overlay.Quiz)
    }

    /** Opens a book at its first chapter, by its code such as "GEN". */
    fun openBook(code: String) {
        val target = books.firstOrNull { it.code == code } ?: return
        showInReader(target.id, 1, null)
    }

    /**
     * Looks up a written reference such as "2 Timothy 3:16-17" or "John 1:1, 14". A reference to a
     * whole chapter ("Genesis 1-2") comes back with empty text.
     */
    suspend fun passageFor(reference: String): ShownPassage? {
        val start = RefParser.parse(reference, books) ?: return null
        // A whole chapter ("Psalm 13") is shown in full when it is short enough to read in a box.
        val chapterLength = verseCounts[start.book.id to start.chapter]
        if (start.verse == null && (chapterLength == null || chapterLength > 31)) {
            return ShownPassage(reference, "", start.book.id, start.chapter, null)
        }
        val first = start.verse ?: 1
        val firstPart = reference.substringBefore(',').trim().replace('–', '-')
        val last = (if (start.verse == null) chapterLength else VerseOfDay.endVerse(firstPart) ?: first)!!.coerceIn(first, first + 30)
        val translation = settings.translation
        val text = withContext(Dispatchers.IO) {
            (first..last).mapNotNull { v ->
                bible.verseText(translation, start.book.id, start.chapter, v)?.let { if (first == last) it else "$v  $it" }
            }.joinToString("\n\n")
        }
        return if (text.isEmpty()) null else ShownPassage(reference, text, start.book.id, start.chapter, first)
    }

    /** A Deeproot Daily reading ready to send, with its Scripture written out in full. */
    suspend fun devotionalShareText(reading: DailyReading): String {
        val translation = settings.translation
        val start = RefParser.parse(reading.scripture, books) ?: return reading.shareText("", translation)
        val numbers = RefParser.verses(reading.scripture)
            .ifEmpty { (1..(verseCounts[start.book.id to start.chapter] ?: 0)).toList() }
        val verses = withContext(Dispatchers.IO) {
            numbers.mapNotNull { v ->
                bible.verseText(translation, start.book.id, start.chapter, v)?.let { if (numbers.size == 1) it else "$v  $it" }
            }.joinToString("\n")
        }
        return reading.shareText(verses, translation)
    }

    fun saveQuizResult(bookId: Int, targetChapter: Int, score: Int, total: Int) {
        val percent = if (total == 0) 0 else score * 100 / total
        if (book?.id == bookId && chapter == targetChapter) quizBest = maxOf(quizBest ?: 0, percent)
        viewModelScope.launch(Dispatchers.IO) { user.saveQuizResult(bookId, targetChapter, percent) }
    }

    /**
     * The verses a quiz answer points to, for showing beside the question. Takes the first
     * "chapter:verse" or "chapter:verse-verse" in [reference]; returns its label and text.
     */
    suspend fun quizPassage(bookId: Int, fallbackChapter: Int, reference: String): Pair<String, String>? {
        val name = books.firstOrNull { it.id == bookId }?.name ?: return null
        val match = Regex("""(\d+):(\d+)(?:-(\d+))?(?![:\d])""").find(reference)
        val targetChapter = match?.groupValues?.get(1)?.toIntOrNull() ?: fallbackChapter
        val first = match?.groupValues?.get(2)?.toIntOrNull() ?: 1
        val last = (match?.groupValues?.get(3)?.toIntOrNull() ?: first).coerceIn(first, first + 30)
        val translation = settings.translation
        val text = withContext(Dispatchers.IO) {
            (first..last).mapNotNull { v ->
                bible.verseText(translation, bookId, targetChapter, v)?.let { if (first == last) it else "$v  $it" }
            }.joinToString("\n\n")
        }
        if (text.isEmpty()) return null
        return "$name $targetChapter:$first" + (if (last > first) "\u2013$last" else "") to text
    }

    /** Saves a quiz reflection as a journal entry about the verse it springs from. */
    fun saveReflection(bookId: Int, targetChapter: Int, reference: String, title: String, body: String) {
        val verse = Regex("""\d+:(\d+)""").find(reference)?.groupValues?.get(1)?.toIntOrNull()
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                user.saveJournalEntry(JournalEntry(0, now, now, title, body, bookId, targetChapter, verse))
            }
            refreshJournal()
            if (book?.id == bookId && chapter == targetChapter) loadChapter(null, keepPosition = true)
        }
    }

    // Memory verses ------------------------------------------------------------------------

    fun refreshMemoryVerses() {
        val translation = settings.translation
        viewModelScope.launch {
            memoryVerses = withContext(Dispatchers.IO) {
                user.memoryVerses().mapNotNull { item ->
                    val name = books.firstOrNull { it.id == item.bookId }?.name ?: return@mapNotNull null
                    val text = bible.verseText(translation, item.bookId, item.chapter, item.verse) ?: return@mapNotNull null
                    item to VerseRef(item.bookId, name, item.chapter, item.verse, text)
                }
            }
        }
    }

    /** Whether a verse of the chapter being read is one of the memory verses. */
    fun isMemoryVerse(verse: Int): Boolean =
        memoryVerses.any { it.first.bookId == book?.id && it.first.chapter == chapter && it.first.verse == verse }

    /** Adds a verse of the open chapter to the memory verses, or takes it out again. */
    fun toggleMemoryVerse(verse: Int) {
        val target = book ?: return
        val targetChapter = chapter
        val existing = isMemoryVerse(verse)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (existing) {
                    user.deleteMemoryVerse(target.id, targetChapter, verse)
                } else {
                    // Due today, so it shows up for a first practice straight away.
                    val today = LocalDate.now().toEpochDay()
                    user.saveMemoryVerse(MemoryVerse(target.id, targetChapter, verse, System.currentTimeMillis(), 0, today, 0))
                }
            }
            refreshMemoryVerses()
        }
    }

    fun removeMemoryVerse(item: MemoryVerse) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { user.deleteMemoryVerse(item.bookId, item.chapter, item.verse) }
            refreshMemoryVerses()
        }
    }

    /** Records how a practice went and moves the verse's next review accordingly. */
    fun reviewMemoryVerse(item: MemoryVerse, knew: Boolean) {
        val updated = Memory.reviewed(item, knew, LocalDate.now().toEpochDay())
        memoryVerses = memoryVerses.map { if (it.first == item) updated to it.second else it }
        viewModelScope.launch(Dispatchers.IO) { user.saveMemoryVerse(updated) }
    }

    /** Adds a verse given as text, such as "1 John 5:13", to the memory verses. Returns whether it is now one. */
    fun addMemoryVerseRef(reference: String): Boolean {
        val found = parseRef(reference) ?: return false
        val verse = found.verse ?: return false
        if (memoryVerses.any { it.first.bookId == found.book.id && it.first.chapter == found.chapter && it.first.verse == verse }) return true
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val today = LocalDate.now().toEpochDay()
                user.saveMemoryVerse(MemoryVerse(found.book.id, found.chapter, verse, System.currentTimeMillis(), 0, today, 0))
            }
            refreshMemoryVerses()
        }
        return true
    }

    fun openAudioDownloads() {
        if (Overlay.AudioDownloads !in overlays) overlays.add(Overlay.AudioDownloads)
    }

    fun openBornAgain() {
        if (Overlay.BornAgain !in overlays) overlays.add(Overlay.BornAgain)
    }

    /** Opens a plan, starting it first if it has not been joined yet. */
    fun openOrStartPlan(planId: String) {
        val plan = Plans.all.firstOrNull { it.id == planId } ?: return
        if (planProgress.containsKey(planId)) showPlan(planId) else startPlan(plan)
    }

    /** Leaves the open pages and shows the Alarms tab. */
    fun showAlarms() {
        overlays.clear()
        tab = Tab.Alarms
    }

    /** Starts a journal entry with a title already filled in; it is kept only once it is changed. */
    fun newJournalEntryTitled(title: String) {
        val now = System.currentTimeMillis()
        editJournalEntry(JournalEntry(0, now, now, title, "", null, null, null))
    }

    fun openMemoryVerses() {
        refreshMemoryVerses()
        if (Overlay.Memory !in overlays) overlays.add(Overlay.Memory)
    }

    // Journal ------------------------------------------------------------------------------

    /** Opens the journal, which lives under More. */
    fun openJournal() {
        refreshJournal()
        if (Overlay.Journal !in overlays) overlays.add(Overlay.Journal)
    }

    fun refreshJournal() {
        val query = journalQuery
        viewModelScope.launch {
            journalEntries = withContext(Dispatchers.IO) { user.journalEntries(query) }
        }
    }

    fun refLabel(bookId: Int?, chapter: Int?, verse: Int?): String? {
        val name = books.firstOrNull { it.id == bookId }?.name ?: return null
        return if (verse != null) "$name $chapter:$verse" else "$name $chapter"
    }

    /** Starts a new entry, optionally about a verse. Nothing is stored until something is written. */
    fun newJournalEntry(bookId: Int? = null, chapter: Int? = null, verse: Int? = null) {
        val now = System.currentTimeMillis()
        editJournalEntry(JournalEntry(0, now, now, "", "", bookId, chapter, verse))
    }

    fun editJournalEntry(entry: JournalEntry) {
        editingEntry = entry
        editingVerseText = null
        if (entry.bookId != null && entry.chapter != null && entry.verse != null) {
            val translation = settings.translation
            viewModelScope.launch {
                editingVerseText = withContext(Dispatchers.IO) {
                    bible.verseText(translation, entry.bookId, entry.chapter, entry.verse)
                }
            }
        }
        if (Overlay.JournalEntry !in overlays) overlays.add(Overlay.JournalEntry)
    }

    /**
     * Stores what is in the editor. Done at once, not in the background, because it is also
     * called as the app is being closed. An entry that was never written in is not kept.
     */
    fun saveJournalEntry(title: String, body: String) {
        val entry = editingEntry ?: return
        val cleanTitle = title.trim()
        if (entry.id == 0L && cleanTitle.isEmpty() && body.isBlank()) return
        if (entry.title == cleanTitle && entry.body == body) return
        val updated = entry.copy(title = cleanTitle, body = body, updated = System.currentTimeMillis())
        editingEntry = updated.copy(id = user.saveJournalEntry(updated))
        afterJournalChange()
    }

    fun deleteEditingEntry() {
        editingEntry?.let { if (it.id != 0L) user.deleteJournalEntry(it.id) }
        closeJournalEntry()
        afterJournalChange()
    }

    fun closeJournalEntry() {
        overlays.remove(Overlay.JournalEntry)
        editingEntry = null
    }

    private fun afterJournalChange() {
        refreshJournal()
        val current = book ?: return
        val currentChapter = chapter
        viewModelScope.launch {
            journalVerses = withContext(Dispatchers.IO) { user.journalVersesIn(current.id, currentChapter) }
        }
    }

    /** The whole journal as plain text, oldest entry first. */
    suspend fun journalAsText(): String = withContext(Dispatchers.IO) {
        val format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.FULL, java.text.DateFormat.SHORT)
        user.journalEntries().reversed().joinToString("\n\n----------------------------------------\n\n") { entry ->
            buildString {
                appendLine(format.format(java.util.Date(entry.created)))
                refLabel(entry.bookId, entry.chapter, entry.verse)?.let { appendLine(it) }
                if (entry.title.isNotEmpty()) appendLine(entry.title)
                appendLine()
                append(entry.body.trim())
            }
        }
    }

    // Backup and restore ----------------------------------------------------------------------

    val backupSettings = BackupSettings(app)

    suspend fun backupText(): String = withContext(Dispatchers.IO) {
        Backup.export(getApplication(), user)
    }

    /** A backup ready to hand to another app, such as Google Drive, email or WhatsApp. */
    suspend fun shareBackupIntent(): Intent = withContext(Dispatchers.IO) {
        Backup.shareIntent(getApplication(), user)
    }

    /** Keeps the background backup scheduled, and makes one now if the phone has let it fall behind. */
    private fun startAutomaticBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            Backup.applySchedule(context)
            if (Backup.isOverdue(context)) Backup.runNow(context)
            withContext(Dispatchers.Main) { backupSettings.reload() }
        }
    }

    /** Replaces the user's data with a backup, then reloads everything on screen. */
    suspend fun restoreBackup(text: String) {
        withContext(Dispatchers.IO) {
            Backup.restore(getApplication(), user, text)
        }
        settings.reload()
        refreshPlans()
        refreshSaved()
        refreshJournal()
        refreshMemoryVerses()
        loadChapter(null, keepPosition = true)
    }

    // Study tools ----------------------------------------------------------------------------

    /** Opens the study page for a verse of the chapter being read. */
    fun openStudy(verse: Int, tab: Int = 0) {
        studyTab = tab
        study = null
        if (Overlay.Study !in overlays) overlays.add(Overlay.Study)
        loadStudy(verse)
    }

    /** Shows the cross-references in another translation, and remembers the choice. */
    fun chooseCrossRefTranslation(code: String) {
        if (code == crossRefTranslation) return
        settings.updateCrossRefTranslation(code)
        study?.let { loadStudy(it.verse) }
    }

    /**
     * What the study page's Previous (-1) or Next (+1) button would do: "verse" to move within the
     * chapter, "chapter" to cross into the neighbouring chapter, or null at either end of the Bible.
     */
    fun studyStepKind(direction: Int): String? {
        val current = study ?: return null
        val target = book ?: return null
        if (current.bookId != target.id || current.chapter != chapter) return null // still loading
        val index = verses.indexOfFirst { it.number == current.verse }
        if (index < 0) return null
        if (index + direction in verses.indices) return "verse"
        return if (direction > 0) { if (hasNext) "chapter" else null } else { if (hasPrevious) "chapter" else null }
    }

    /** Moves the study page to the next or previous verse, carrying on into the next chapter or book. */
    fun stepStudy(direction: Int) {
        val kind = studyStepKind(direction) ?: return
        val current = study ?: return
        val target = book ?: return
        if (kind == "verse") {
            val index = verses.indexOfFirst { it.number == current.verse }
            val verse = verses[index + direction].number
            scrollRequest = ScrollRequest(verse) // the reader follows, so Back lands on this verse
            loadStudy(verse)
            return
        }
        if (direction > 0) {
            val (nextBook, nextChapter) = if (chapter < target.chapters) target to chapter + 1
                else (books.firstOrNull { it.id == target.id + 1 } ?: return) to 1
            open(nextBook, nextChapter, 1, remember = false)
            loadStudy(1)
        } else {
            val (previousBook, previousChapter) = if (chapter > 1) target to chapter - 1
                else (books.firstOrNull { it.id == target.id - 1 } ?: return).let { it to it.chapters }
            val translation = settings.translation
            viewModelScope.launch {
                val last = withContext(Dispatchers.IO) {
                    bible.verses(translation, previousBook.id, previousChapter).lastOrNull()?.number
                } ?: return@launch
                open(previousBook, previousChapter, last, remember = false)
                loadStudy(last)
            }
        }
    }

    private var studyJob: Job? = null

    private fun loadStudy(verse: Int) {
        val target = book ?: return
        val targetChapter = chapter
        val translation = settings.translation
        val refTranslation = crossRefTranslation
        studyJob?.cancel()
        studyJob = viewModelScope.launch {
            study = withContext(Dispatchers.IO) {
                val words = bible.words(target.id, targetChapter, verse).flatMap { piece ->
                    piece.codes.mapNotNull { code -> bible.strongs(code)?.let { piece.text to it } }
                }
                val refs = bible.crossRefs(target.id, targetChapter, verse).mapNotNull { ref ->
                    val name = books.firstOrNull { it.id == ref.bookId }?.name ?: return@mapNotNull null
                    val label = buildString {
                        append("$name ${ref.chapter}:${ref.verse}")
                        if (ref.endChapter != null && ref.endVerse != null) {
                            append("\u2013")
                            append(if (ref.endChapter == ref.chapter) "${ref.endVerse}" else "${ref.endChapter}:${ref.endVerse}")
                        }
                    }
                    val text = bible.verseText(refTranslation, ref.bookId, ref.chapter, ref.verse) ?: return@mapNotNull null
                    label to VerseRef(ref.bookId, name, ref.chapter, ref.verse, text)
                }
                val comments = BibleDb.COMMENTARIES.mapNotNull { (code, name) ->
                    bible.commentary(code, target.id, targetChapter, verse)?.let { name to it }
                }
                VerseStudy(
                    bookId = target.id, chapter = targetChapter, verse = verse,
                    reference = "${target.name} $targetChapter:$verse",
                    text = bible.verseText(translation, target.id, targetChapter, verse) ?: "",
                    words = words, crossRefs = refs, commentaries = comments,
                    versions = BibleDb.TRANSLATIONS.mapNotNull { (code, name) ->
                        bible.verseText(code, target.id, targetChapter, verse)?.let { Triple(code, name, it) }
                    },
                )
            }
        }
    }

    /** Lists every verse that translates a Hebrew or Greek word, by its Strong's number. */
    fun searchStrongs(id: String) {
        searchQuery = id
        searchScope = SearchScope.All
        runSearch()
        if (Overlay.Search !in overlays) overlays.add(Overlay.Search)
    }

    fun openDictionary(query: String = "") {
        dictionaryArticle = null
        updateDictionaryQuery(query)
        if (Overlay.Dictionary !in overlays) overlays.add(Overlay.Dictionary)
    }

    fun updateDictionaryQuery(query: String) {
        dictionaryQuery = query
        viewModelScope.launch {
            dictionaryTerms = withContext(Dispatchers.IO) {
                val found = bible.dictionaryTerms(query)
                // "Herod the Great" has no article of its own, but "Herod" does.
                if (found.isEmpty() && query.contains(' ')) bible.dictionaryTerms(query.substringBefore(' ')) else found
            }
        }
    }

    fun readDictionaryArticle(term: String?) {
        if (term == null) {
            dictionaryArticle = null
            return
        }
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) { bible.dictionaryEntry(term) } ?: return@launch
            dictionaryArticle = term to text
        }
    }

    // Topics ---------------------------------------------------------------------------------

    private fun label(ref: CrossRef): String? {
        val name = books.firstOrNull { it.id == ref.bookId }?.name ?: return null
        return buildString {
            append("$name ${ref.chapter}:${ref.verse}")
            if (ref.endChapter != null && ref.endVerse != null) {
                append('-')
                append(if (ref.endChapter == ref.chapter) "${ref.endVerse}" else "${ref.endChapter}:${ref.endVerse}")
            }
        }
    }

    fun openTopics(query: String = "") {
        topicDetail = null
        updateTopicQuery(query)
        if (Overlay.Topics !in overlays) overlays.add(Overlay.Topics)
    }

    fun updateTopicQuery(query: String) {
        topicQuery = query
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { bible.topics(query) }
            // Typing is faster than the lookup; drop answers to a question no longer being asked.
            if (topicQuery == query) topicList = found
        }
    }

    fun closeTopic() {
        topicDetail = null
    }

    fun openTopic(topic: TopicSummary) {
        val translation = settings.translation
        if (Overlay.Topics !in overlays) overlays.add(Overlay.Topics)
        viewModelScope.launch {
            topicDetail = withContext(Dispatchers.IO) {
                val items = bible.topicItems(topic.id)
                val keyVerses = items.filter { it.source == "OB" }.flatMap { it.refs }.mapNotNull { ref ->
                    val text = bible.verseText(translation, ref.bookId, ref.chapter, ref.verse) ?: return@mapNotNull null
                    val bookName = books.firstOrNull { it.id == ref.bookId }?.name ?: return@mapNotNull null
                    (label(ref) ?: return@mapNotNull null) to VerseRef(ref.bookId, bookName, ref.chapter, ref.verse, text)
                }
                val outline = items.filter { it.source != "OB" }.map { item ->
                    OutlineLine(
                        heading = if (item.see != null) null else item.heading,
                        refs = item.refs.mapNotNull { ref -> label(ref)?.let { it to ref } },
                        see = item.see?.let { bible.topicNamed(it) },
                    )
                }
                TopicDetail(topic.name, keyVerses, outline)
            }
        }
    }

    // Search -----------------------------------------------------------------------------------

    fun runSearch() {
        val query = searchQuery.trim()
        searchJob?.cancel()
        searchTopic = null
        if (query.length < 2) {
            searchResult = null
            searching = false
            return
        }
        val translation = settings.translation
        val scope = searchScope
        searching = true
        searchJob = viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    if (STRONGS_NUMBER.matches(query)) bible.versesWithStrongs(translation, query) else bible.search(translation, query, scope)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SearchResult(0, emptyList())
            }
            searchResult = result
            searching = false
            searchTopic = withContext(Dispatchers.IO) { bible.topicNamed(query) }
        }
    }
}
