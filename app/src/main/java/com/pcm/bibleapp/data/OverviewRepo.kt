package com.pcm.bibleapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One piece of an overview section, in the order it is shown. */
sealed interface OverviewBlock {
    data class Paragraph(val text: String) : OverviewBlock
    data class Subheading(val text: String) : OverviewBlock

    /** A point with an optional title and the Bible references that support it. */
    data class Item(val title: String?, val text: String, val references: List<String> = emptyList()) : OverviewBlock

    /** A short label with its value, such as "Longest chapter" and "Psalm 119". */
    data class Fact(val label: String, val value: String, val detail: String? = null) : OverviewBlock

    /** A book of the Bible that can be opened, by its code such as "GEN". */
    data class BookLink(val code: String, val title: String, val detail: String) : OverviewBlock
}

data class OverviewSection(val title: String, val blocks: List<OverviewBlock>)

data class BibleOverview(
    val title: String,
    val sections: List<OverviewSection>,
    /** Small print about how the figures and authors were arrived at. */
    val notes: List<String>,
    /** A short quiz on the overview itself. */
    val quiz: ChapterQuiz?,
)

/**
 * The beginner's overview of the whole Bible, read from assets/overview/bible_overview.json and
 * arranged into sections for the screen.
 */
class OverviewRepo(private val context: Context) {

    val overview: BibleOverview? by lazy { runCatching { load() }.getOrNull() }

    private fun load(): BibleOverview {
        val text = context.assets.open("overview/bible_overview.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val books = root.objects("books")
        val bookById = books.associateBy { it.optString("id") }
        fun names(ids: List<String>) = ids.mapNotNull { bookById[it]?.optString("name") }.joinToString(", ")
        fun count(n: Int) = "%,d".format(n)

        val sections = mutableListOf<OverviewSection>()
        fun section(title: String, build: MutableList<OverviewBlock>.() -> Unit) {
            val blocks = mutableListOf<OverviewBlock>().apply(build)
            if (blocks.isNotEmpty()) sections += OverviewSection(title, blocks)
        }
        fun MutableList<OverviewBlock>.para(text: String?) { if (!text.isNullOrBlank()) add(OverviewBlock.Paragraph(text)) }
        fun MutableList<OverviewBlock>.sub(text: String) { add(OverviewBlock.Subheading(text)) }

        root.optJSONObject("overview")?.let { o ->
            section("What the Bible is") {
                para(o.optString("summary"))
                para(o.optString("nameMeaning"))
                para(o.optString("testamentMeaning"))
                o.optString("centralMessage").takeIf { it.isNotBlank() }?.let { sub("Its central message"); para(it) }
                o.objects("genres").takeIf { it.isNotEmpty() }?.let { genres ->
                    sub("Kinds of writing")
                    for (g in genres) add(OverviewBlock.Fact(g.optString("name"), g.optString("description")))
                }
                o.objects("storyStages").takeIf { it.isNotEmpty() }?.let { stages ->
                    sub("The story in ${stages.size} stages")
                    for (s in stages) {
                        add(OverviewBlock.Item("${s.optInt("order")}. ${s.optString("name")}", s.optString("summary"), listOfNotNull(s.text("reference"))))
                    }
                }
            }
        }

        root.optJSONObject("authorship")?.let { a ->
            section("Who wrote it") {
                para(a.optString("summary"))
                a.strings("writerBackgrounds").takeIf { it.isNotEmpty() }?.let { sub("The writers' backgrounds"); for (w in it) add(OverviewBlock.Item(null, w)) }
                a.objects("languages").takeIf { it.isNotEmpty() }?.let { sub("Languages"); for (l in it) add(OverviewBlock.Fact(l.optString("name"), l.optString("where"))) }
                a.strings("continents").takeIf { it.isNotEmpty() }?.let { sub("Where it was written"); para(it.joinToString(", ")) }
                a.objects("authors").takeIf { it.isNotEmpty() }?.let { authors ->
                    sub("The authors")
                    for (author in authors) {
                        val wrote = listOfNotNull(names(author.strings("books")).takeIf { it.isNotEmpty() }, author.text("also")).joinToString("; also ")
                        add(OverviewBlock.Item(author.optString("name"), listOfNotNull(author.text("role"), wrote.takeIf { it.isNotEmpty() }).joinToString(". ")))
                    }
                }
            }
        }

        root.optJSONObject("inspiration")?.let { i ->
            section("Why Christians call it God's Word") {
                para(i.optString("summary"))
                i.optJSONObject("keyVerse")?.let { add(OverviewBlock.Item("Key verse", it.optString("point"), listOfNotNull(it.text("reference")))) }
                i.objects("truths").takeIf { it.isNotEmpty() }?.let { truths ->
                    sub("${truths.size} truths about the Bible")
                    for (t in truths) add(OverviewBlock.Item(t.optString("title"), t.optString("text"), listOfNotNull(t.text("reference"))))
                }
                i.objects("reasons").takeIf { it.isNotEmpty() }?.let { reasons ->
                    sub("Reasons Christians give")
                    for (r in reasons) add(OverviewBlock.Item(r.optString("title"), r.optString("text"), r.strings("references")))
                }
                i.objects("scripturesAboutTheWord").takeIf { it.isNotEmpty() }?.let { list ->
                    sub("What Scripture says about itself")
                    for (s in list) add(OverviewBlock.Item(null, s.optString("teaches"), listOfNotNull(s.text("reference"))))
                }
                i.text("livingVsWrittenWord")?.let { sub("The living Word and the written Word"); para(it) }
                para(i.text("faithNote"))
            }
        }

        root.optJSONObject("stats")?.let { s ->
            section("The Bible in numbers") {
                for (t in s.objects("testaments")) {
                    add(
                        OverviewBlock.Item(
                            t.optString("name"),
                            "${t.optInt("books")} books, ${count(t.optInt("chapters"))} chapters, ${count(t.optInt("verses"))} verses, " +
                                "about ${count(t.optInt("wordsApprox"))} words. Written ${t.optString("written")} in ${t.optString("language")}. " +
                                t.optString("summary"),
                        )
                    )
                }
                s.optJSONObject("total")?.let { t ->
                    sub("In total")
                    add(OverviewBlock.Fact("Books", count(t.optInt("books"))))
                    add(OverviewBlock.Fact("Chapters", count(t.optInt("chapters"))))
                    add(OverviewBlock.Fact("Verses", count(t.optInt("verses"))))
                    add(OverviewBlock.Fact("Words", "about ${count(t.optInt("wordsApprox"))}"))
                    add(OverviewBlock.Fact("Authors", "about ${t.optInt("authorsApprox")}"))
                    add(OverviewBlock.Fact("Written over", "about ${count(t.optInt("yearsApprox"))} years"))
                }
                s.objects("records").takeIf { it.isNotEmpty() }?.let { records ->
                    sub("Records")
                    for (r in records) add(OverviewBlock.Fact(r.optString("label"), r.optString("answer"), r.text("detail")))
                }
            }
        }

        root.objects("sections").takeIf { it.isNotEmpty() }?.let { groups ->
            section("The ${books.size} books") {
                for (g in groups.sortedBy { (if (it.optString("testament") == "OT") 0 else 100) + it.optInt("order") }) {
                    sub(g.optString("name"))
                    para("${g.optString("summary")} ${g.optInt("bookCount")} books, ${count(g.optInt("chapters"))} chapters, ${count(g.optInt("verses"))} verses.")
                    for (id in g.strings("bookIds")) {
                        val b = bookById[id] ?: continue
                        val author = listOfNotNull(b.text("author"), b.text("authorNote")?.let { "($it)" }).joinToString(" ")
                        add(
                            OverviewBlock.BookLink(
                                b.optString("usfm"), b.optString("name"),
                                listOf(author, "${b.optInt("chapters")} chapters", "${count(b.optInt("verses"))} verses").filter { it.isNotBlank() }.joinToString("  ·  "),
                            )
                        )
                    }
                }
            }
        }

        section("How it came to us") {
            root.objects("datingMilestones").takeIf { it.isNotEmpty() }?.let { list ->
                sub("When the books were written")
                for (m in list) {
                    val which = names(m.strings("bookIds"))
                    add(OverviewBlock.Item(m.optString("label"), listOf(which, m.optString("approxDate"), m.optString("why")).filter { it.isNotBlank() }.joinToString(". ")))
                }
            }
            root.objects("chapterVerseHistory").takeIf { it.isNotEmpty() }?.let { list ->
                sub("Chapters and verses")
                for (e in list) add(OverviewBlock.Fact(e.optString("year"), e.optString("event")))
            }
            root.objects("canons").takeIf { it.isNotEmpty() }?.let { list ->
                sub("How many books?")
                for (c in list) add(OverviewBlock.Fact(c.optString("tradition"), "${c.optString("books")} books", c.text("note")))
            }
        }

        section("Where to start reading") {
            root.objects("beginnerReadingPlan").takeIf { it.isNotEmpty() }?.let { plan ->
                sub("A reading order for beginners")
                for (step in plan.sortedBy { it.optInt("order") }) {
                    val b = bookById[step.optString("bookId")] ?: continue
                    add(OverviewBlock.BookLink(b.optString("usfm"), "${step.optInt("order")}. ${b.optString("name")}", step.optString("why")))
                }
            }
            root.optJSONArray("readingTips")?.let { tips ->
                sub("Reading tips")
                for (k in 0 until tips.length()) add(OverviewBlock.Item(null, tips.getString(k)))
            }
            for (method in root.objects("studyMethods")) {
                sub("A way to study: ${method.optString("name")}")
                for (step in method.objects("steps")) {
                    add(OverviewBlock.Fact("${step.optString("letter")}  ${step.optString("name")}", step.optString("prompt")))
                }
                method.optJSONObject("example")?.let { e ->
                    val parts = listOf("Observation" to "observation", "Application" to "application", "Prayer" to "prayer")
                        .mapNotNull { (label, key) -> e.text(key)?.let { "$label: $it" } }
                    add(OverviewBlock.Item("An example", parts.joinToString("\n\n"), listOfNotNull(e.text("reference"))))
                }
            }
        }

        val questions = root.objects("quiz").map { q ->
            QuizQuestion(
                id = q.optString("id"), kind = QuizKind.Choice, prompt = q.optString("question"),
                options = q.strings("options"), answerIndex = q.optInt("answerIndex", -1),
                explanation = q.optString("explanation"), modelAnswer = "", keyPoints = emptyList(), reference = "",
            )
        }
        val meta = root.optJSONObject("meta") ?: JSONObject()
        return BibleOverview(
            title = meta.optString("title", "Bible overview"),
            sections = sections,
            notes = listOfNotNull(meta.text("countsBasis"), meta.text("authorshipBasis")),
            quiz = if (questions.isEmpty()) null else ChapterQuiz("", 70, draft = false, questions = questions),
        )
    }

    private fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

    private fun JSONObject.strings(name: String): List<String> = optJSONArray(name).strings()

    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else List(length()) { getString(it) }

    private fun JSONObject.objects(name: String): List<JSONObject> {
        val array = optJSONArray(name) ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }
}
