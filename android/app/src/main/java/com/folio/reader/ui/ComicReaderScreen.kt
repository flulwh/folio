package com.folio.reader.ui

import com.folio.reader.ui.model.ComicModel
import com.folio.reader.ui.session.SessionStore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.folio.reader.core.Book
import com.folio.reader.core.TocChapter
import com.folio.reader.data.ComicPage
import com.folio.reader.data.LocalComicPage
import com.folio.reader.data.SettingsStore
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape

/**
 * 漫画阅读器（HyperOS 版）。
 *
 * 图片区保持深色，顶 / 底栏换成浮动圆角卡片；目录用同一套底部面板。
 * 取页、预取、缩放、换话逻辑与 3.3.0 完全一致。
 */
@Composable
fun ComicReaderScreen(
    model: ComicModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val vm = model.session
    val comic by vm.comic.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    // 图片区是纯黑的：浮层只能用遮罩 + 白色前景，强调色取 HyperOS 主题蓝
    val accent = MiuixTheme.colorScheme.primary

    val book = comic.book
    val vertical = comic.direction != SettingsStore.COMIC_HORIZONTAL
    val needConnect = comic.error == CLOUD_NEED_CONNECT
    // 和小说阅读器共用同一份亮度偏好：这里只改本窗口
    val brightness = rememberReaderBrightness()
    var adjustingBrightness by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(BrandInk)) {
        when {
            comic.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = null,
                    size = 26.dp,
                    strokeWidth = 2.5.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = Color.White,
                        backgroundColor = Color.White.copy(alpha = 0.18f),
                    ),
                )
            }

            comic.error != null && !needConnect && comic.total == 0 -> Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "打不开这一话",
                    style = MiuixTheme.textStyles.title4,
                    color = Color.White.copy(alpha = 0.92f),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = comic.error.orEmpty(),
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White.copy(alpha = 0.60f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { vm.reloadComic() },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        text = "重试",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onPrimary,
                    )
                }
            }

            book != null && comic.total > 0 -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(book.id) {
                        detectTapGestures(onTap = { vm.toggleComicControls() })
                    }
                    // 点按仍是显隐工具栏；只有左侧 1/4 的纵向拖动越过阈值才调亮度
                    .readerBrightnessDrag(
                        onStart = { adjustingBrightness = true },
                        onDelta = brightness::nudge,
                        onEnd = { adjustingBrightness = false },
                    ),
            ) {
                if (vertical) {
                    key(comic.chapterNo) {
                        VerticalPages(vm = vm, comic = comic, book = book)
                    }
                } else {
                    key(comic.chapterNo) {
                        HorizontalPages(vm = vm, comic = comic, book = book)
                    }
                }
            }
        }

        // 拖亮度时的圆形指示：压在图片上，只能用 ScrimBar + 白字
        ReaderBrightnessHud(
            active = adjustingBrightness,
            level = brightness.level,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = ReaderHudHorizontalInset),
        )

        // 顶栏：压暗圆角浮层（和小说阅读器同一套 HUD 形态）
        AnimatedVisibility(
            visible = comic.controls,
            enter = fadeIn(tween(FolioMotion.Instant)) +
                slideInVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { -it / 12 },
            exit = fadeOut(tween(FolioMotion.Instant)) +
                slideOutVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { -it / 12 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = ReaderColumn)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = ReaderHudHorizontalInset)
                    .padding(top = 6.dp),
                shape = G2RoundedCornerShape(HudRadius),
                color = ScrimBar,
                shadowElevation = HudElevation,
            ) {
                Row(
                    Modifier.fillMaxWidth().height(ReaderHudHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DarkIconButton(MiuixIcons.Useful.Back, "返回", onBack)
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = book?.title.orEmpty(),
                            style = MiuixTheme.textStyles.body2,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "第 ${if (comic.chapterNo > 0) comic.chapterNo else comic.chapterIndex + 1} 话 · " +
                                "第 ${comic.page + 1}/${comic.total} 页",
                            style = MiuixTheme.textStyles.footnote2,
                            color = Color.White.copy(alpha = 0.58f),
                            maxLines = 1,
                        )
                    }
                    DarkIconButton(Icons.AutoMirrored.Outlined.List, "选择话", { vm.toggleComicToc() })
                }
            }
        }

        // 翻话失败提示
        if (comic.error != null && comic.total > 0 && !needConnect) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = ReaderColumn)
                    .navigationBarsPadding()
                    .padding(bottom = if (comic.controls) ComicControlsBottomInset else ComicErrorBottomInset)
                    .padding(horizontal = ReaderHudHorizontalInset)
                    .fillMaxWidth(),
                shape = G2RoundedCornerShape(HudRadius),
                color = ScrimBar,
                shadowElevation = HudElevation,
            ) {
                Row(
                    modifier = Modifier.padding(start = RowInset, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = comic.error.orEmpty(),
                        style = MiuixTheme.textStyles.footnote2,
                        color = BrandNegative,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        onClick = { vm.reloadComic() },
                        minWidth = MinTouchTarget,
                        minHeight = MinTouchTarget,
                        cornerRadius = HudRadius,
                    ) {
                        Text(
                            text = "重试",
                            style = MiuixTheme.textStyles.footnote1,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 底栏
        AnimatedVisibility(
            visible = comic.controls && comic.total > 0,
            enter = fadeIn(tween(FolioMotion.Instant)) +
                slideInVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 12 },
            exit = fadeOut(tween(FolioMotion.Instant)) +
                slideOutVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 12 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = ReaderColumn)
                    .navigationBarsPadding()
                    .padding(horizontal = ReaderHudHorizontalInset)
                    .padding(bottom = ReaderHudBottomInset)
                    .fillMaxWidth(),
                shape = G2RoundedCornerShape(HudRadius),
                color = ScrimBar,
                shadowElevation = HudElevation,
            ) {
                Column(Modifier.padding(horizontal = 14.dp).padding(top = 10.dp, bottom = 2.dp)) {
                    // 本话进度：3dp 胶囊，底槽 18% 白
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(comic.chapterProgress.coerceIn(0f, 1f))
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DarkTextAction("上一话", comic.hasPrevChapter) { vm.prevComicChapter() }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${comic.page + 1} / ${comic.total}",
                            style = MiuixTheme.textStyles.footnote1,
                            color = Color.White.copy(alpha = 0.86f),
                        )
                        Spacer(Modifier.weight(1f))
                        DarkTextAction("下一话", comic.hasNextChapter) { vm.nextComicChapter() }
                    }
                    Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color.White.copy(alpha = 0.12f)))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTarget)
                            .clickable { vm.toggleComicToc() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "目录",
                                modifier = Modifier.weight(1f),
                                style = MiuixTheme.textStyles.footnote1,
                                color = Color.White.copy(alpha = 0.90f),
                            )
                            Text(
                                text = "${comic.toc.size} 话",
                                style = MiuixTheme.textStyles.footnote2,
                                color = Color.White.copy(alpha = 0.52f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.List,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.White.copy(alpha = 0.52f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (comic.showToc) {
        ComicTocSheet(
            chapters = comic.toc,
            currentIndex = comic.chapterIndex,
            onSelect = { index ->
                vm.toggleComicToc()
                vm.switchComicChapter(index)
            },
            onDismiss = { vm.toggleComicToc() },
        )
    }

    if (needConnect) {
        FolioSheet(onDismiss = onBack) {
            Column(Modifier.padding(horizontal = PageMargin)) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "需要连接桌面端",
                    style = MiuixTheme.textStyles.title4,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = CLOUD_NEED_CONNECT + "。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onBack, modifier = Modifier.weight(1f)) {
                        Text(
                            text = "返回",
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onSecondaryVariant,
                        )
                    }
                    Button(
                        onClick = {
                            onBack()
                            onOpenSettings()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(
                            text = "去连接",
                            style = MiuixTheme.textStyles.button,
                            color = MiuixTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicTocSheet(
    chapters: List<TocChapter>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        if (currentIndex in chapters.indices) listState.scrollToItem(currentIndex)
    }

    FolioSheet(
        onDismiss = onDismiss,
        title = "目录",
        subtitle = "${chapters.size} 话",
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
        ) {
            itemsIndexed(chapters, key = { _, chapter -> chapter.index }) { index, chapter ->
                val selected = index == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MinTouchTarget)
                        .padding(horizontal = PageMargin, vertical = 2.dp)
                        .clip(G2RoundedCornerShape(GroupRadius))
                        .background(
                            if (selected) scheme.tertiaryContainer
                            else Color.Transparent
                        )
                        .clickable { onSelect(index) }
                        .padding(horizontal = RowInset, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = (index + 1).toString().padStart(3, '0'),
                        style = MiuixTheme.textStyles.footnote2,
                        color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = chapter.title.ifBlank { "第 ${chapter.index} 话" },
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.body1,
                        color = if (selected) scheme.primary else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected) {
                        Text(
                            text = "读到这里",
                            style = MiuixTheme.textStyles.footnote2,
                            color = scheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/** 浮层上的圆形图标动作：Miuix [IconButton] 自带按住态反馈。 */
@Composable
private fun DarkIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        minWidth = MinTouchTarget,
        minHeight = ReaderHudHeight,
        cornerRadius = HudRadius,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = Color.White,
        )
    }
}

@Composable
private fun DarkTextAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        minWidth = MinTouchTarget,
        minHeight = MinTouchTarget,
        cornerRadius = HudRadius,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = if (enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.30f),
            maxLines = 1,
        )
    }
}

/* ---------------- 竖向连续（默认） ---------------- */

@Composable
private fun VerticalPages(
    vm: SessionStore,
    comic: ComicUiState,
    book: Book,
) {
    val listState = rememberLazyListState()
    // 恢复位置期间不要监听滚动：LazyList 的初始 index 是 0，提前上报会把续读页冲成第 1 页
    var restored by remember(comic.chapterNo) { mutableStateOf(false) }

    LaunchedEffect(comic.chapterNo) {
        if (comic.page > 0 && comic.total > comic.page) {
            listState.scrollToItem(comic.page)
        }
        restored = true
    }

    LaunchedEffect(listState, comic.chapterNo, restored) {
        if (!restored) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index -> vm.onComicPageChanged(index) }
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        items(comic.total) { page ->
            ComicPageBox(
                book = book,
                chapterNo = comic.chapterNo,
                page = page,
                total = comic.total,
                sourceImage = comic.images.getOrNull(page),
                zoomable = false,
                onTap = vm::toggleComicControls,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(PAGE_ASPECT_RATIO),
            )
        }
    }
}

/* ---------------- 横向逐页 ---------------- */

@Composable
private fun HorizontalPages(
    vm: SessionStore,
    comic: ComicUiState,
    book: Book,
) {
    val pagerState = rememberPagerState(
        initialPage = comic.page.coerceIn(0, (comic.total - 1).coerceAtLeast(0))
    ) { comic.total }

    LaunchedEffect(pagerState, comic.chapterNo) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { index -> vm.onComicPageChanged(index) }
    }

    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
        ComicPageBox(
            book = book,
            chapterNo = comic.chapterNo,
            page = page,
            total = comic.total,
            sourceImage = comic.images.getOrNull(page),
            onTap = vm::toggleComicControls,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/* ---------------- 单页 ---------------- */

@Composable
private fun ComicPageBox(
    book: Book,
    chapterNo: Int,
    page: Int,
    total: Int,
    sourceImage: String?,
    zoomable: Boolean = true,
    onTap: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    var error by remember(book.id, chapterNo, page) { mutableStateOf<String?>(null) }
    var reload by remember(book.id, chapterNo, page) { mutableIntStateOf(0) }
    val zoomState = rememberZoomableImageState()

    // 请求交给 Coil：本地 CBZ 与云端页各有自己的 Fetcher，上层只换数据键。
    val pageKey = when {
        sourceImage != null -> sourceImage
        book.isCloud -> ComicPage.of(book.id, chapterNo, page)
        else -> LocalComicPage.of(book.id, page)
    }
    val request = remember(book.id, chapterNo, page, sourceImage, book.isCloud, reload) {
        ImageRequest.Builder(context)
            .data(pageKey)
            .listener(
                onSuccess = { _, _ -> error = null },
                onError = { _, result ->
                    error = result.throwable.message?.takeIf { it.isNotBlank() } ?: "这一页没取到"
                },
            )
            .build()
    }

    Box(
        modifier = modifier.background(BrandInk),
        contentAlignment = Alignment.Center,
    ) {
        if (error != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(G2RoundedCornerShape(HudRadius))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(20.dp),
            ) {
                Text(
                    text = error.orEmpty(),
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White.copy(alpha = 0.80f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                IconButton(
                    onClick = {
                        error = null
                        reload += 1
                    },
                    minWidth = MinTouchTarget,
                    minHeight = MinTouchTarget,
                    cornerRadius = GroupRadius,
                    backgroundColor = Color.White.copy(alpha = 0.10f),
                ) {
                    Text(
                        text = "重试",
                        style = MiuixTheme.textStyles.footnote1,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(
                    progress = null,
                    size = 28.dp,
                    strokeWidth = 2.5.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = Color.White,
                        backgroundColor = Color.White.copy(alpha = 0.15f),
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "第 ${page + 1}/$total 页",
                    style = MiuixTheme.textStyles.footnote2,
                    color = Color.White.copy(alpha = 0.45f),
                )
            }
            // 图片画上来就盖住上面的加载提示；缩放 / 双击放大由 Telephoto 负责。
            if (zoomable) {
                ZoomableAsyncImage(
                    model = request,
                    contentDescription = null,
                    state = zoomState,
                    onClick = { onTap() },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** 占位页的宽高比：0.7 ≈ 常见漫画单页，避免加载时列表高度跳变。 */
private const val PAGE_ASPECT_RATIO = 0.7f
