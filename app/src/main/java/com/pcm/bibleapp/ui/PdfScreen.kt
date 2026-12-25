package com.pcm.bibleapp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pcm.bibleapp.AppViewModel
import com.pcm.bibleapp.Overlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A PDF on the phone, opened for drawing its pages. Only one page can be drawn at a time. */
private class PdfDocument(context: Context, uri: Uri) {
    private val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: error("The file could not be opened")
    private val renderer = PdfRenderer(descriptor)
    private val lock = Mutex()
    val pages: Int = renderer.pageCount

    suspend fun draw(index: Int, width: Int): Bitmap = withContext(Dispatchers.IO) {
        lock.withLock {
            renderer.openPage(index).use { page ->
                val height = (width.toLong() * page.height / page.width).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }
}

/** Shows one of the reader's own PDF books, page under page, and remembers the page they reached. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfScreen(vm: AppViewModel) {
    val book = vm.openPdf
    val close = { vm.overlays.remove(Overlay.Pdf); Unit }
    if (book == null) {
        close()
        return
    }
    val context = LocalContext.current
    var failure by remember { mutableStateOf<String?>(null) }
    val document = remember(book.uri) {
        try {
            PdfDocument(context, Uri.parse(book.uri))
        } catch (e: Exception) {
            failure = when (e) {
                is SecurityException -> "This PDF is protected with a password or copy protection, so it cannot be opened here."
                else -> "This file could not be opened. It may have been moved or deleted from the phone."
            }
            null
        }
    }
    DisposableEffect(document) { onDispose { document?.close() } }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = book.page.coerceAtLeast(0))
    val page by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    LaunchedEffect(page) { vm.saveMyBookPage(book.uri, page) }
    var zoom by remember { mutableFloatStateOf(1f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (document != null) {
                        Text("${page + 1} of ${document.pages}", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { zoom = if (zoom >= 2f) 1f else zoom + 0.5f }) {
                            Text(if (zoom == 1f) "Zoom" else "Zoom ${zoom}x")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (document == null) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Text(failure ?: "This file could not be opened.", color = MaterialTheme.colorScheme.error)
            }
            return@Scaffold
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val screenWidth = maxWidth
            val pageWidth = screenWidth * zoom
            // Sharp enough to read when zoomed, without holding enormous pictures in memory.
            val pixels = (constraints.maxWidth * zoom).toInt().coerceIn(600, 1800)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).horizontalScroll(rememberScrollState()),
            ) {
                items(document.pages, key = { it }) { index ->
                    val bitmap by produceState<Bitmap?>(null, index, pixels) {
                        value = runCatching { document.draw(index, pixels) }.getOrNull()
                    }
                    val shown = bitmap
                    if (shown == null) {
                        Box(Modifier.width(pageWidth).height(pageWidth * 1.4f).padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = "Page ${index + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.width(pageWidth).padding(bottom = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
