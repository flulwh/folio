package com.folio.reader.ui.book

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.ui.MinTouchTarget
import com.folio.reader.ui.model.PdfModel
import com.folio.reader.ui.readingPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * PDF 阅读页：系统 PdfRenderer，只保留当前页和左右各一页的位图。
 */
@Composable
fun PdfReaderScreen(model: PdfModel, onBack: () -> Unit) {
    val vm = model.session
    val state by vm.pdf.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val palette = readingPalette(settings.themePreset)
    val book = state.book

    Column(Modifier.fillMaxSize().background(palette.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(MinTouchTarget).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, minWidth = MinTouchTarget, minHeight = MinTouchTarget) {
                Icon(
                    imageVector = MiuixIcons.Useful.Back,
                    contentDescription = "返回",
                    modifier = Modifier.size(22.dp),
                    tint = palette.accent,
                )
            }
            Text(
                text = book?.title ?: "PDF",
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.pageCount > 0) {
                Text(
                    text = "${state.page + 1} / ${state.pageCount}",
                    color = palette.soft,
                )
            }
        }

        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                state.loading -> CircularProgressIndicator()
                state.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = state.error ?: "", color = palette.ink, modifier = Modifier.padding(24.dp))
                    Button(onClick = onBack) { Text("返回", color = palette.accentInk) }
                }
                state.filePath != null && state.pageCount > 0 && book != null -> PdfPager(
                    path = state.filePath!!,
                    pageCount = state.pageCount,
                    initialPage = state.page,
                    onPage = { page -> vm.savePdfPage(book.id, page, state.pageCount) },
                )
            }
        }
    }
}

@Composable
private fun PdfPager(
    path: String,
    pageCount: Int,
    initialPage: Int,
    onPage: (Int) -> Unit,
) {
    val pager = rememberPagerState(
        initialPage = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
        pageCount = { pageCount },
    )
    val renderer = remember(path) { PdfPageCache(path) }
    DisposableEffect(path) {
        onDispose { renderer.close() }
    }
    LaunchedEffect(pager.currentPage) {
        onPage(pager.currentPage)
        renderer.prefetch(pager.currentPage, pageCount)
    }
    LaunchedEffect(initialPage) {
        if (pager.currentPage != initialPage && initialPage in 0 until pageCount) {
            pager.scrollToPage(initialPage)
        }
    }
    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
        var bitmap by remember(page) { mutableStateOf<Bitmap?>(null) }
        val density = LocalDensity.current
        LaunchedEffect(page, density.density) {
            bitmap = withContext(Dispatchers.Default) {
                renderer.render(page, density.density)
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(pageCount) {
                    detectTapGestures { offset ->
                        val next = offset.x > size.width / 2f
                        // 点按翻页交给 pager 动画，由外层 currentPage 回写进度
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null && !image.isRecycled) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = "第 ${page + 1} 页",
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                CircularProgressIndicator()
            }
        }
    }
}

/** 同时只握着相邻三页，离开窗口的位图立刻回收。 */
private class PdfPageCache(path: String) {
    private val file = ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(file)
    private val pages = LinkedHashMap<Int, Bitmap>()

    val pageCount: Int get() = renderer.pageCount

    @Synchronized
    fun render(index: Int, density: Float): Bitmap? {
        pages[index]?.let { if (!it.isRecycled) return it }
        if (index !in 0 until renderer.pageCount) return null
        renderer.openPage(index).use { page ->
            val scale = density.coerceIn(1f, 2.5f)
            var width = (page.width * scale).roundToInt().coerceAtLeast(1)
            var height = (page.height * scale).roundToInt().coerceAtLeast(1)
            val longEdge = max(width, height)
            if (longEdge > 2048) {
                val shrink = 2048f / longEdge
                width = (width * shrink).roundToInt().coerceAtLeast(1)
                height = (height * shrink).roundToInt().coerceAtLeast(1)
            }
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            pages[index] = bitmap
            trim(index)
            return bitmap
        }
    }

    fun prefetch(center: Int, count: Int) {
        // 预取在组合阶段的 LaunchedEffect 里按需 render，这里只收窗口。
        trim(center)
        if (center - 1 >= 0) { /* keep slot */ }
        if (center + 1 < count) { /* keep slot */ }
    }

    @Synchronized
    private fun trim(center: Int) {
        val keep = setOf(center - 1, center, center + 1)
        val stale = pages.keys.filter { it !in keep }
        stale.forEach { key ->
            pages.remove(key)?.recycle()
        }
    }

    @Synchronized
    fun close() {
        pages.values.forEach { runCatching { it.recycle() } }
        pages.clear()
        runCatching { renderer.close() }
        runCatching { file.close() }
    }
}
