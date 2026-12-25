package com.pcm.bibleapp.data

import android.content.Context
import org.json.JSONObject

enum class QuizKind { Choice, ShortAnswer, Reflection }

/**
 * One quiz question. Multiple-choice and true-or-false questions are both [QuizKind.Choice] and
 * are marked by the app; a short answer is compared with [modelAnswer] by the reader; a reflection
 * is not marked.
 */
data class QuizQuestion(
    val id: String,
    val kind: QuizKind,
    val prompt: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String,
    val modelAnswer: String,
    val keyPoints: List<String>,
    /** Where the answer is found, as written in the quiz file, such as "1:17" or "4:4, 7, 10". */
    val reference: String,
)

data class ChapterQuiz(
    val title: String,
    val passMarkPercent: Int,
    val draft: Boolean,
    val questions: List<QuizQuestion>,
)

/**
 * Chapter quizzes, read from the JSON files in assets/quiz. Any file placed there in the same
 * format (for example an Old Testament file) is picked up automatically.
 */
class QuizRepo(private val context: Context) {

    private val byChapter: Map<String, ChapterQuiz> by lazy { load() }

    fun chapter(bookCode: String, chapter: Int): ChapterQuiz? = byChapter["$bookCode.$chapter"]

    private fun load(): Map<String, ChapterQuiz> {
        val result = mutableMapOf<String, ChapterQuiz>()
        for (file in context.assets.list(FOLDER).orEmpty().filter { it.endsWith(".json") }) {
            val text = context.assets.open("$FOLDER/$file").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val books = JSONObject(text).optJSONArray("books") ?: continue
            for (i in 0 until books.length()) {
                val book = books.getJSONObject(i)
                val chapters = book.optJSONArray("chapters") ?: continue
                for (j in 0 until chapters.length()) {
                    val c = chapters.getJSONObject(j)
                    val questions = c.optJSONArray("questions") ?: continue
                    result["${book.getString("book_code")}.${c.getInt("chapter")}"] = ChapterQuiz(
                        title = c.optString("title"),
                        passMarkPercent = c.optInt("pass_mark_percent", 70),
                        draft = c.optString("review_status").startsWith("draft", ignoreCase = true),
                        questions = List(questions.length()) { parse(questions.getJSONObject(it)) },
                    )
                }
            }
        }
        return result
    }

    private fun parse(q: JSONObject): QuizQuestion {
        val type = q.optString("type")
        val options = when (type) {
            "true_false" -> listOf("True", "False")
            else -> q.optJSONArray("options")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
        }
        return QuizQuestion(
            id = q.optString("id"),
            kind = when (type) {
                "short_answer" -> QuizKind.ShortAnswer
                "reflection" -> QuizKind.Reflection
                else -> QuizKind.Choice
            },
            prompt = q.optString("prompt"),
            options = options,
            answerIndex = if (type == "true_false") (if (q.optBoolean("answer")) 0 else 1) else q.optInt("answer_index", -1),
            explanation = q.optString("explanation"),
            modelAnswer = q.optString("model_answer"),
            keyPoints = q.optJSONArray("key_points")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(),
            reference = q.optString("reference"),
        )
    }

    private companion object {
        const val FOLDER = "quiz"
    }
}
