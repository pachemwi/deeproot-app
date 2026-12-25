package com.pcm.bibleapp.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import com.pcm.bibleapp.data.QuizKind
import com.pcm.bibleapp.data.QuizQuestion
import kotlinx.coroutines.launch

private fun rightColor(dark: Boolean) = if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)

/** The quiz for the chapter being read: one question at a time, then a score. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizScreen(vm: AppViewModel, dark: Boolean) {
    // Fixed when the quiz opens, so it stays on its chapter whatever happens behind it.
    val active = remember { vm.activeQuiz }
    val close = { vm.overlays.remove(Overlay.Quiz); Unit }
    if (active == null) {
        close()
        return
    }
    val quiz = active.quiz
    // A chapter quiz has a book; the Bible overview quiz does not.
    val book = active.book
    val chapter = active.chapter
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val heading = active.title
    val subject = if (book == null) "overview" else "chapter"

    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    var passage by remember { mutableStateOf<Pair<String, String>?>(null) }
    val marked = quiz.questions.count { it.kind != QuizKind.Reflection }

    fun next() {
        if (index + 1 < quiz.questions.size) {
            index++
        } else {
            if (book != null) vm.saveQuizResult(book.id, chapter, score, marked)
            done = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("$heading quiz") },
                navigationIcon = {
                    IconButton(onClick = close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            if (done) {
                val percent = if (marked == 0) 0 else score * 100 / marked
                val passed = percent >= quiz.passMarkPercent
                Text("You scored $score of $marked", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "$percent%  ·  " + if (passed) "Passed" else "Pass mark is ${quiz.passMarkPercent}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (passed) rightColor(dark) else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                Text(
                    when {
                        !passed -> "Read the $subject again and have another go."
                        book != null -> "Well done. Your best score for this chapter is kept."
                        else -> "Well done."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(onClick = close, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) { Text("Back to the $subject") }
                OutlinedButton(
                    onClick = { index = 0; score = 0; done = false },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text("Try again") }
                if (book != null && vm.hasNext) {
                    OutlinedButton(
                        onClick = { close(); vm.nextChapter() },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) { Text("Next chapter") }
                }
                return@Column
            }

            val question = quiz.questions[index]
            LinearProgressIndicator(
                progress = { (index + 1f) / quiz.questions.size },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Question ${index + 1} of ${quiz.questions.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                text = question.prompt,
                fontFamily = LocalReadingFont.current,
                fontSize = 20.sp,
                lineHeight = 30.sp,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )

            val showPassage: () -> Unit = {
                if (book != null) scope.launch { passage = vm.quizPassage(book.id, chapter, question.reference) }
            }
            // Each question starts fresh: nothing chosen, nothing typed.
            when (question.kind) {
                QuizKind.Choice -> ChoiceQuestion(question, dark, heading, showPassage) { right ->
                    if (right) score++
                    next()
                }
                QuizKind.ShortAnswer -> ShortAnswerQuestion(question, heading, showPassage) { right ->
                    if (right) score++
                    next()
                }
                QuizKind.Reflection -> ReflectionQuestion(
                    question = question,
                    onSave = { text ->
                        if (book != null) vm.saveReflection(book.id, chapter, question.reference, "Reflection on $heading", question.prompt + "\n\n" + text)
                        Toast.makeText(context, "Saved to your journal", Toast.LENGTH_SHORT).show()
                        next()
                    },
                    onSkip = { next() },
                )
            }

        }
    }

    passage?.let { (label, text) ->
        AlertDialog(
            onDismissRequest = { passage = null },
            title = { Text(label) },
            text = {
                Text(text, fontFamily = LocalReadingFont.current, fontSize = 18.sp, lineHeight = 28.sp, modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = { TextButton(onClick = { passage = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun ChoiceQuestion(question: QuizQuestion, dark: Boolean, heading: String, onPassage: () -> Unit, onNext: (Boolean) -> Unit) {
    var chosen by remember(question.id) { mutableStateOf<Int?>(null) }
    val right = rightColor(dark)
    val wrong = MaterialTheme.colorScheme.error

    question.options.forEachIndexed { i, option ->
        val isAnswer = i == question.answerIndex
        val border = when {
            chosen == null -> MaterialTheme.colorScheme.outlineVariant
            isAnswer -> right
            i == chosen -> wrong
            else -> MaterialTheme.colorScheme.outlineVariant
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(if (chosen != null && (isAnswer || i == chosen)) 2.dp else 1.dp, border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clickable(enabled = chosen == null) { chosen = i },
        ) {
            Row(Modifier.padding(16.dp)) {
                Text(option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (chosen != null && isAnswer) Text("Correct answer", color = right, style = MaterialTheme.typography.labelLarge)
                if (chosen != null && i == chosen && !isAnswer) Text("Your answer", color = wrong, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    val picked = chosen ?: return
    val correct = picked == question.answerIndex
    Text(
        text = if (correct) "Correct" else "Not quite",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = if (correct) right else wrong,
        modifier = Modifier.padding(top = 12.dp),
    )
    Explanation(question.explanation, question.reference, heading, onPassage)
    Button(onClick = { onNext(correct) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Next") }
}

@Composable
private fun ShortAnswerQuestion(question: QuizQuestion, heading: String, onPassage: () -> Unit, onNext: (Boolean) -> Unit) {
    var answer by remember(question.id) { mutableStateOf("") }
    var shown by remember(question.id) { mutableStateOf(false) }

    OutlinedTextField(
        value = answer,
        onValueChange = { answer = it },
        label = { Text("Your answer (optional)") },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!shown) {
        Button(onClick = { shown = true }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) { Text("Show a model answer") }
        return
    }
    Text("A model answer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
    Text(question.modelAnswer, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
    if (question.keyPoints.isNotEmpty()) {
        Text("Points to look for", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
        for (point in question.keyPoints) Text("•  $point", style = MaterialTheme.typography.bodyLarge)
    }
    Explanation("", question.reference, heading, onPassage)
    Text("Did your answer cover these?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { onNext(false) }, modifier = Modifier.weight(1f)) { Text("Not really") }
        Button(onClick = { onNext(true) }, modifier = Modifier.weight(1f)) { Text("Yes, mostly") }
    }
}

@Composable
private fun ReflectionQuestion(question: QuizQuestion, onSave: (String) -> Unit, onSkip: () -> Unit) {
    var answer by remember(question.id) { mutableStateOf("") }
    Text(
        "For reflection. This one is not marked.",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    OutlinedTextField(
        value = answer,
        onValueChange = { answer = it },
        label = { Text("Your thoughts") },
        minLines = 4,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) { Text("Skip") }
        Button(onClick = { onSave(answer.trim()) }, enabled = answer.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Save to journal") }
    }
}

/** Why the answer is what it is, and a button that shows the verses it comes from. */
@Composable
private fun Explanation(text: String, reference: String, heading: String, onPassage: () -> Unit) {
    if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
    if (reference.isNotBlank()) {
        TextButton(onClick = onPassage, modifier = Modifier.padding(top = 4.dp)) {
            Text("See ${heading.substringBeforeLast(' ', heading)} $reference".replace("  ", " "))
        }
    }
}
