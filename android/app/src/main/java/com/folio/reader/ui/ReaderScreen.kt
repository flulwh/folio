package com.folio.reader.ui

import com.folio.reader.ui.model.ReaderModel

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Stable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.folio.reader.data.SettingsStore
import com.folio.reader.ui.reader.MarksSheet
import com.folio.reader.ui.reader.ReaderPager
import com.folio.reader.ui.reader.ReaderStyleSheet
import com.folio.reader.ui.reader.SearchSheet
import com.folio.reader.ui.reader.TocSheet
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Tune
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Back
import top.yukonga.miuix.kmp.icon.icons.useful.Pause
import top.yukonga.miuix.kmp.icon.icons.useful.Play
import top.yukonga.miuix.kmp.icon.icons.useful.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape

/**
 * 正文排版样式。
 *
 * 阅读器的正文不跟 HyperOS 字阶走：字号 / 行距 / 字距全部由用户在排版面板里调，
 * 这里只是「量页」用的度量基准与章节标题的字重，换皮肤时一个字都不能动。
 */
private val KickerStyle = TextStyle(fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium)
private val HeadingStyle = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)

/**
 * 小说阅读器（HyperOS / Miuix 皮肤）。
 *
 * - **双阅读模式**：上下滚动（LazyColumn）/ 左右翻页（[ReaderPager]，按章分页）；
 * - **沉浸 HUD**：点正文中央显隐，顶栏与底栏都是**压暗的半透明圆角浮层**
 *   （ScrimBar + 白色前景），浮在正文之上、不挤压排版；正文纸色仍然由用户选的底色决定；
 * - **一套手势**：点按左右 30% 翻页、中间切换 HUD，音量键同一个入口；翻页模式带触感反馈；
 * - **屏幕亮度**：左侧 1/4 上下拖（或排版面板里的滑杆）只调本窗口，不改系统设置；
 * - **零缓存**：云端书正文只进内存，断网翻章提示「连接已断开 · 重试」。
 */
@Composable
fun ReaderScreen(
    model: ReaderModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val vm = model.session
    val reader by vm.reader.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val scrollTarget by vm.scrollTarget.collectAsStateWithLifecycle()
    val pageTurn by vm.pageTurn.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var scrubbing by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableFloatStateOf(0f) }
    // 窗口亮度（只影响本 App）与「正在拖亮度」的浮层开关
    val brightness = rememberReaderBrightness()
    var adjustingBrightness by remember { mutableStateOf(false) }

    val book = reader.book
    val density = LocalDensity.current
    val view = LocalView.current
    // 正文纸色：只用来铺底与画正文，HUD 不吃它（HUD 一律是压暗遮罩 + 白字）
    val palette = readingPalette(settings.themePreset)

    val fontSize = settings.fontSizeSp.sp
    val lineHeight = (settings.fontSizeSp * settings.lineHeight).sp
    val letterSpacing = settings.letterSpacingEm.em
    // 用户选了商店字体就优先它；没选 / 文件丢了才回到系统宋体或黑体
    val fallbackFamily = if (settings.fontFamily == SettingsStore.FONT_SANS) {
        FontFamily.SansSerif
    } else {
        FontFamily.Serif
    }
    val fontFamily = FontFamilies.rememberReaderFamily(settings.userFontId, fallbackFamily)
    val paragraphGap = (settings.fontSizeSp * settings.paragraphSpacing).dp
    val blankGap = (settings.fontSizeSp * 0.5f).dp
    val paged = settings.readingMode == SettingsStore.MODE_PAGED

    // 云端书的痕迹只锚定到「当前这一章」
    val visibleMarks = remember(reader.marks, reader.isStreamed, reader.toc, reader.chapterIndex) {
        if (!reader.isStreamed) {
            reader.marks
        } else {
            val chapterNo = reader.toc.getOrNull(reader.chapterIndex)?.index ?: -1
            reader.marks.filter { it.chapterNo == chapterNo }
        }
    }
    val bookmarkedParas = remember(visibleMarks) {
        visibleMarks.asSequence().filter { it.isBookmark }.map { it.paraIndex }.toSet()
    }
    val highlightedParas = remember(visibleMarks) {
        visibleMarks.asSequence().filterNot { it.isBookmark }.map { it.paraIndex }.toSet()
    }
    val chapterHeads = remember(reader.chapters, reader.isStreamed) {
        if (reader.isStreamed) emptyMap() else reader.chapters
            .mapIndexed { index, chapter -> chapter.paraIndex to (index to chapter.title) }
            .toMap()
    }

    // 滚动会频繁上报位置、触发阅读页重组；样式对象只在排版参数变化时重建，
    // 否则每一帧都给每个可见段落传一个新的 TextStyle（内容相同也要走一次分配）。
    val bodyStyle = remember(fontFamily, fontSize, lineHeight, letterSpacing, settings.firstLineIndent) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            letterSpacing = letterSpacing,
            textIndent = if (settings.firstLineIndent) TextIndent(firstLine = 2.em) else TextIndent.None,
        )
    }

    // 宽屏上把正文收进 680dp 的列，多出来的宽度均分到两侧；
    // 点按翻页的手势区仍是整屏，不跟着正文一起缩水。
    val readerGutter = maxOf(
        0.dp,
        (LocalConfiguration.current.screenWidthDp.dp - ReaderColumn) / 2,
    )

    // ---------- 滚动模式的位置同步 ----------
    LaunchedEffect(book?.id, reader.chapterIndex, reader.paragraphs.size, paged) {
        if (paged) return@LaunchedEffect
        val index = reader.paraIndex
        if (index > 0 && reader.paragraphs.isNotEmpty() && !scrubbing) {
            listState.scrollToItem(index.coerceIn(0, reader.paragraphs.size - 1))
        }
    }
    LaunchedEffect(scrollTarget, paged) {
        if (scrollTarget >= 0 && !paged) {
            listState.scrollToItem(scrollTarget.coerceAtLeast(0))
            // 落地后再解锁，让跳转期间产生的旧位置上报全部作废
            withFrameNanos { }
            vm.clearScrollTarget()
        }
    }
    LaunchedEffect(pageTurn.seq, paged) {
        if (paged || pageTurn.seq == 0L) return@LaunchedEffect
        val info = listState.layoutInfo
        val viewport = info.viewportEndOffset - info.viewportStartOffset
        if (viewport <= 0) return@LaunchedEffect
        val step = viewport * 0.88f
        if (pageTurn.direction > 0) {
            val consumed = listState.scrollBy(step)
            if (consumed < step * 0.1f && reader.hasNextChapter) vm.nextChapter()
        } else {
            val consumed = listState.scrollBy(-step)
            if (consumed > -step * 0.1f && reader.hasPrevChapter) vm.prevChapter()
        }
    }
    LaunchedEffect(listState, book?.id, paged) {
        if (paged) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index -> if (!scrubbing) vm.updatePosition(index) }
    }

    // 自动滚动只在滚动模式有意义
    LaunchedEffect(reader.autoScroll, settings.autoScrollSpeed, paged) {
        if (!reader.autoScroll || paged) return@LaunchedEffect
        val speed = SettingsStore.AUTO_SCROLL_SPEEDS[
            settings.autoScrollSpeed.coerceIn(0, SettingsStore.AUTO_SCROLL_SPEEDS.lastIndex)
        ]
        val pxPerSecond = with(density) { speed.dp.toPx() }
        var lastFrame = 0L
        while (true) {
            val step = withFrameNanos { now ->
                val seconds = if (lastFrame == 0L) 0f else (now - lastFrame) / 1_000_000_000f
                lastFrame = now
                pxPerSecond * seconds
            }
            if (step > 0f) listState.scrollBy(step)
            if (!listState.canScrollForward) {
                vm.stopAutoScroll()
                break
            }
        }
    }

    DisposableEffect(view, settings.keepScreenOn, book?.id) {
        view.keepScreenOn = settings.keepScreenOn && book != null
        onDispose { view.keepScreenOn = false }
    }

    // 进度条：拖动时先改本地值，松手后再真正 seek。
    // Miuix 0.5.2 的 Slider 只有 onProgressChange、没有 onValueChangeFinished，
    // 所以用「值停住 280ms」当作松手：拖的时候不 seek，停下来才落盘。
    LaunchedEffect(reader.percent, scrubbing) {
        if (!scrubbing) sliderValue = reader.percent.toFloat() / 100f
    }
    LaunchedEffect(sliderValue, scrubbing) {
        if (!scrubbing) return@LaunchedEffect
        delay(280)
        vm.seekToPercent((sliderValue * 100f).toDouble())
        scrubbing = false
    }

    val needConnect = reader.error == CLOUD_NEED_CONNECT
    val shownPercent = if (scrubbing) sliderValue * 100f else reader.percent.toFloat()
    val percentLabel = String.format(Locale.US, "%.1f%%", shownPercent)
    val remainingLabel = remainderLabel(reader.minutesLeft(reader.paraIndex))
    val chapterLabel = if (reader.chapterCount > 0) {
        "第 ${reader.chapterIndex + 1} / ${reader.chapterCount} 章"
    } else {
        "—"
    }

    val navigationBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val bottomContentPadding = when {
        reader.error != null && reader.controls ->
            ReaderErrorWithControlsOffset + ReaderErrorBottomInset + navigationBottom

        reader.error != null -> ReaderErrorBottomInset + navigationBottom
        reader.controls -> ReaderControlsBottomInset + navigationBottom
        else -> ReaderBottomInset + navigationBottom
    }

    Box(Modifier.fillMaxSize().background(palette.bg)) {
        when {
            reader.loading -> LoadingState()

            reader.error != null && reader.paragraphs.isEmpty() && !needConnect -> ErrorState(
                message = reader.error.orEmpty(),
                onRetry = vm::retryChapter,
            )

            paged -> Box(
                Modifier
                    .fillMaxSize()
                    // 左边缘纵向拖 = 调亮度；横向拖仍归分页器
                    .readerBrightnessDrag(
                        onStart = { adjustingBrightness = true },
                        onDelta = brightness::nudge,
                        onEnd = { adjustingBrightness = false },
                    ),
            ) {
                ReaderPager(
                    paragraphs = reader.paragraphs,
                    chapters = reader.chapters,
                    chapterIndex = reader.chapterIndex,
                    chapterTitle = reader.chapterTitle,
                    bodyStyle = bodyStyle,
                    kickerStyle = KickerStyle,
                    headingStyle = HeadingStyle,
                    paragraphGap = paragraphGap,
                    blankGap = blankGap,
                    pagePadding = settings.pagePadding,
                    bookmarkedParas = bookmarkedParas,
                    highlightedParas = highlightedParas,
                    startPara = reader.paraIndex,
                    pageTurn = pageTurn,
                    tapToTurn = settings.tapToTurn,
                    jumpPara = scrollTarget,
                    onJumpHandled = vm::clearScrollTarget,
                    onTapCenter = vm::toggleControls,
                    onPosition = vm::updatePosition,
                    onPrevChapter = vm::prevChapter,
                    onNextChapter = vm::nextChapter,
                )
            }

            else -> Column(
                Modifier
                    .fillMaxSize()
                    .pointerInput(book?.id, settings.tapToTurn) {
                        detectTapGestures(onTap = { offset ->
                            if (!settings.tapToTurn) {
                                vm.toggleControls()
                            } else {
                                val edge = size.width * 0.3f
                                when {
                                    offset.x < edge -> vm.requestPageTurn(-1)
                                    offset.x > size.width - edge -> vm.requestPageTurn(1)
                                    else -> vm.toggleControls()
                                }
                            }
                        })
                    }
                    // 加在点击之后：点击（无位移）还是原来的翻页 / 显隐，
                    // 只有左侧 1/4 的纵向拖动越过阈值才被亮度手势接管
                    .readerBrightnessDrag(
                        onStart = { adjustingBrightness = true },
                        onDelta = brightness::nudge,
                        onEnd = { adjustingBrightness = false },
                    ),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = settings.pagePadding.dp + readerGutter,
                        end = settings.pagePadding.dp + readerGutter,
                        top = ReaderTopInset,
                        bottom = bottomContentPadding,
                    ),
                ) {
                    itemsIndexed(reader.paragraphs) { index, paragraph ->
                        val head = chapterHeads[index]
                        when {
                            head != null -> ChapterHeadingBlock(
                                number = head.first + 1,
                                title = head.second,
                                bottomGap = paragraphGap,
                            )

                            paragraph.blank -> Spacer(Modifier.height(blankGap))

                            else -> ParagraphBlock(
                                text = paragraph.text,
                                style = bodyStyle,
                                bookmarked = index in bookmarkedParas,
                                highlighted = index in highlightedParas,
                                bottomGap = paragraphGap,
                            )
                        }
                    }
                }
            }
        }

        // 拖亮度时的圆形指示：左侧居中，松手 900ms 后淡出
        ReaderBrightnessHud(
            active = adjustingBrightness,
            level = brightness.level,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = ReaderHudHorizontalInset),
        )

        // ---------------- 顶栏（压暗浮层，不占正文高度） ----------------
        AnimatedVisibility(
            visible = reader.controls,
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
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.10f)),
                shadowElevation = HudElevation,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ReaderHudHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        minWidth = MinTouchTarget,
                        minHeight = ReaderHudHeight,
                        cornerRadius = HudRadius,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Useful.Back,
                            contentDescription = "返回",
                            modifier = Modifier.size(22.dp),
                            tint = Color.White,
                        )
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = reader.chapterTitle.ifBlank { book?.title.orEmpty() },
                            style = MiuixTheme.textStyles.body2,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (reader.chapterTitle.isNotBlank()) {
                            Text(
                                text = book?.title.orEmpty(),
                                style = MiuixTheme.textStyles.footnote2,
                                color = Color.White.copy(alpha = 0.58f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val bookmarked = reader.paraIndex in bookmarkedParas
                    IconButton(
                        onClick = { vm.toggleBookmark() },
                        minWidth = MinTouchTarget,
                        minHeight = ReaderHudHeight,
                        cornerRadius = HudRadius,
                    ) {
                        Icon(
                            imageVector = if (bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (bookmarked) "取消书签" else "加书签",
                            modifier = Modifier.size(20.dp),
                            tint = if (bookmarked) MiuixTheme.colorScheme.primary else Color.White,
                        )
                    }
                }
            }
        }

        // 翻章失败：正文留着，底部一条提示
        AnimatedVisibility(
            visible = reader.error != null && reader.paragraphs.isNotEmpty(),
            enter = fadeIn(tween(FolioMotion.Normal)) +
                slideInVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 2 },
            exit = fadeOut(tween(FolioMotion.Instant)) +
                slideOutVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = ReaderColumn)
                    .navigationBarsPadding()
                    .padding(bottom = if (reader.controls) ReaderErrorWithControlsOffset else PageMargin)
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
                        text = reader.error.orEmpty(),
                        style = MiuixTheme.textStyles.footnote1,
                        color = BrandNegative,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    HudTextAction(text = "重试", onClick = vm::retryChapter)
                }
            }
        }

        // ---------------- 底栏 ----------------
        AnimatedVisibility(
            visible = reader.controls && reader.paragraphs.isNotEmpty(),
            enter = fadeIn(tween(FolioMotion.Instant)) +
                slideInVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 12 },
            exit = fadeOut(tween(FolioMotion.Instant)) +
                slideOutVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 12 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = ReaderColumn)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ReaderHudHorizontalInset)
                    .padding(bottom = ReaderHudBottomInset),
                shape = G2RoundedCornerShape(HudRadius),
                color = ScrimBar,
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.10f)),
                shadowElevation = HudElevation,
            ) {
                Column(Modifier.padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HudChevron("‹", reader.hasPrevChapter) { vm.prevChapter() }
                        Text(
                            text = percentLabel,
                            style = MiuixTheme.textStyles.footnote1,
                            color = palette.accent,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = chapterLabel,
                            style = MiuixTheme.textStyles.footnote2,
                            color = Color.White.copy(alpha = 0.60f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = remainingLabel,
                            style = MiuixTheme.textStyles.footnote2,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.45f),
                            maxLines = 1,
                        )
                        HudChevron("›", reader.hasNextChapter) { vm.nextChapter() }
                    }
                    Slider(
                        progress = shownPercent.coerceIn(0f, 100f) / 100f,
                        onProgressChange = {
                            scrubbing = true
                            sliderValue = it
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        colors = SliderDefaults.sliderColors(
                            foregroundColor = palette.accent,
                            backgroundColor = Color.White.copy(alpha = 0.20f),
                        ),
                    )
                    Row(
                        Modifier.fillMaxWidth().height(ReaderActionHeight),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ActionCell("目录", reader.showToc, Modifier.weight(1f), icon = Icons.AutoMirrored.Outlined.List) {
                            vm.toggleToc()
                        }
                        ActionCell(
                            label = "痕迹",
                            active = reader.showMarks,
                            modifier = Modifier.weight(1f),
                            icon = if (reader.paraIndex in bookmarkedParas) {
                                Icons.Filled.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                        ) { vm.toggleMarks() }
                        ActionCell("搜索", reader.search.open, Modifier.weight(1f), icon = MiuixIcons.Useful.Search) {
                            vm.toggleSearch()
                        }
                        ActionCell("排版", reader.showStyle, Modifier.weight(1f), icon = Icons.Outlined.Tune) {
                            vm.toggleStyle()
                        }
                        ActionCell(
                            label = "自动",
                            active = reader.autoScroll,
                            modifier = Modifier.weight(1f),
                            icon = if (reader.autoScroll) MiuixIcons.Useful.Pause else MiuixIcons.Useful.Play,
                        ) { vm.toggleAutoScroll() }
                    }
                }
            }
        }

        // 自动滚动时的角落标签
        AnimatedVisibility(
            visible = reader.autoScroll && !reader.controls,
            enter = fadeIn(tween(FolioMotion.Normal)) +
                slideInVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 2 },
            exit = fadeOut(tween(FolioMotion.Instant)) +
                slideOutVertically(tween(FolioMotion.Normal, easing = FolioMotion.Easing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            val speed = SettingsStore.AUTO_SCROLL_SPEEDS[
                settings.autoScrollSpeed.coerceIn(0, SettingsStore.AUTO_SCROLL_SPEEDS.lastIndex)
            ]
            Surface(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 20.dp),
                shape = G2RoundedCornerShape(HudRadius),
                color = ScrimBar,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "自动 $speed",
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(palette.accent))
                }
            }
        }
    }

    if (reader.showToc) {
        val labels = if (reader.isStreamed) reader.toc.map { it.title } else reader.chapters.map { it.title }
        TocSheet(
            labels = labels,
            currentIndex = reader.chapterIndex,
            onSelect = { index -> vm.switchChapter(index) },
            onDismiss = { vm.toggleToc() },
        )
    }

    if (reader.showStyle) {
        ReaderStyleSheet(
            state = settings,
            onFontSize = vm::updateFontSize,
            onLineHeight = vm::updateLineHeight,
            onLetterSpacing = vm::updateLetterSpacing,
            onParagraphSpacing = vm::updateParagraphSpacing,
            onFirstLineIndent = vm::updateFirstLineIndent,
            onFontFamily = vm::updateFontFamily,
            onThemePreset = vm::updateThemePreset,
            onPagePadding = vm::updatePagePadding,
            onAutoScrollSpeed = vm::updateAutoScrollSpeed,
            onKeepScreenOn = vm::updateKeepScreenOn,
            onTapToTurn = vm::updateTapToTurn,
            onVolumeKeysTurn = vm::updateVolumeKeysTurn,
            onReadingMode = vm::updateReadingMode,
            brightness = brightness.level,
            brightnessFollowing = brightness.following,
            onBrightness = brightness::set,
            onDismiss = { vm.toggleStyle() },
        )
    }

    if (reader.showMarks) {
        MarksSheet(
            marks = reader.marks,
            currentPara = reader.paraIndex,
            isBookmarked = reader.paraIndex in bookmarkedParas,
            onToggleBookmark = { vm.toggleBookmark() },
            onJump = { mark -> vm.jumpToMark(mark) },
            onRemove = { id -> vm.removeMark(id) },
            onUpdateNote = { id, note -> vm.updateMarkNote(id, note) },
            onDismiss = { vm.toggleMarks() },
        )
    }

    if (reader.search.open) {
        SearchSheet(
            state = reader.search,
            onQueryChange = vm::updateSearchQuery,
            onJump = vm::jumpToSearchHit,
            onStep = vm::stepSearchHit,
            onDismiss = vm::closeSearch,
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
                    text = "云端书需要连接桌面端才能阅读。",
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

/**
 * 底栏一个「图标 + 小字」的动作位。
 *
 * 用 Miuix 的 [IconButton] 包一层：按下有 HyperOS 的按压反馈（缩小 + 变暗），
 * 不再自己叠 clickable。选中态用主题蓝，未选中是压暗浮层上的白字。
 */
@Composable
private fun ActionCell(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val tint = if (active) MiuixTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f)
    IconButton(
        onClick = onClick,
        modifier = modifier,
        minWidth = 0.dp,
        minHeight = ReaderActionHeight,
        cornerRadius = HudRadius,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = tint,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MiuixTheme.textStyles.footnote2,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

/** 浮层上的一条文字动作（如「重试」）：压暗底上只能用主题蓝，不能用卡片色。 */
@Composable
private fun HudTextAction(text: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        minWidth = MinTouchTarget,
        minHeight = MinTouchTarget,
        cornerRadius = HudRadius,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun LoadingState() {
    val palette = LocalReadingPalette.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                progress = null,
                size = 26.dp,
                strokeWidth = 2.5.dp,
                colors = ProgressIndicatorDefaults.progressIndicatorColors(
                    foregroundColor = palette.accent,
                    backgroundColor = palette.accent.copy(alpha = 0.16f),
                ),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "正在排版…",
                style = MiuixTheme.textStyles.body1,
                color = palette.ink,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "正在切分章节",
                style = MiuixTheme.textStyles.footnote2,
                color = palette.soft,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    val palette = LocalReadingPalette.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 36.dp),
        ) {
            Text(
                text = "读不了这一章",
                style = MiuixTheme.textStyles.title4,
                color = palette.ink,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MiuixTheme.textStyles.footnote1,
                color = palette.soft,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRetry, colors = ButtonDefaults.buttonColorsPrimary()) {
                Text(
                    text = "重试",
                    style = MiuixTheme.textStyles.button,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/** 一章的标题块。 */
@Composable
private fun ChapterHeadingBlock(number: Int, title: String, bottomGap: androidx.compose.ui.unit.Dp) {
    val palette = LocalReadingPalette.current
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.line)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "第 ${number.toString().padStart(2, '0')} 章",
            style = KickerStyle,
            color = palette.accent,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = HeadingStyle,
            color = palette.ink,
        )
        Spacer(Modifier.height(bottomGap))
    }
}

/** 一个正文段：书签是左侧 2dp 朱砂竖条，高亮是 9% 朱砂底。 */
@Composable
private fun ParagraphBlock(
    text: String,
    style: TextStyle,
    bookmarked: Boolean,
    highlighted: Boolean,
    bottomGap: androidx.compose.ui.unit.Dp,
) {
    val palette = LocalReadingPalette.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                .then(
                    if (highlighted) {
                        Modifier.background(palette.accent.copy(alpha = 0.09f))
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (bookmarked) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(palette.accent),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = style,
                color = palette.ink,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(bottomGap))
    }
}

/** 上一章 / 下一章的窄箭头，和进度信息挤在同一行。 */
@Composable
private fun HudChevron(glyph: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        minWidth = 34.dp,
        minHeight = 34.dp,
        cornerRadius = 17.dp,
    ) {
        Text(
            text = glyph,
            style = MiuixTheme.textStyles.title4,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.26f),
            maxLines = 1,
        )
    }
}

/** 剩余阅读时间：`剩 3 小时 12 分`。 */
private fun remainderLabel(minutes: Int): String {
    if (minutes <= 0) return "剩 0 分"
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours <= 0 -> "剩 $mins 分"
        mins == 0 -> "剩 $hours 小时"
        else -> "剩 $hours 小时 $mins 分"
    }
}

/* ------------------------------ 屏幕亮度 ------------------------------ */

/**
 * 亮度手势区：屏幕左侧这一比例内按下并纵向拖动才算调亮度。
 *
 * 只占最左边，是为了让「点左边翻上一页」「点中间显隐」这些原有的点击区全都留着。
 */
private const val BRIGHTNESS_LEFT_FRACTION = 0.25f

/** 纵向位移越过这个阈值才接管：小于它一律当点击，原逻辑照走。 */
private val BrightnessDragThreshold = 12.dp

/** 拖动时浮层里的小牌圆角：和顶 / 底栏同一档，压暗底上不显突兀。 */
private val BrightnessHudRadius = 14.dp

/**
 * 阅读器窗口亮度：**只改当前窗口，不动系统亮度**。
 *
 * 写的是 `WindowManager.LayoutParams.screenBrightness`（0f..1f，-1f 表示跟随系统），
 * 因此桌面、其它 App 的亮度一点不受影响；离开阅读器时把窗口还给
 * `BRIGHTNESS_OVERRIDE_NONE`，读者合上书看到的还是他熟悉的那个亮度。
 *
 * [stored] 是落盘的偏好（`-1` = 跟随系统），[level] 才是滑杆与浮层显示的实际亮度：
 * 跟随系统时它就是系统的当前亮度，所以滑杆的位置合情合理，一拖就变成本 App 的固定值。
 */
@Stable
internal class ReaderBrightnessState(
    private val window: Window?,
    private val store: SettingsStore,
    /** 系统当前亮度（0.1–1），「跟随系统」时拿它当滑杆起点。 */
    private val systemLevel: Float,
) {
    var stored by mutableFloatStateOf(store.readerBrightness)
        private set

    /** 真正生效的亮度：跟随系统时就是系统当前值。 */
    val level: Float get() = if (stored > 0f) stored else systemLevel

    /** 是否还在跟随系统（用户一次都没拖过）。 */
    val following: Boolean get() = stored <= 0f

    /** 滑杆 / 手势的入口：一改就脱离「跟随系统」，只作用于本窗口。 */
    fun set(value: Float) {
        stored = value.coerceIn(SettingsStore.BRIGHTNESS_MIN, 1f)
        applyToWindow(stored)
    }

    /** 按位移比例增减（不是绝对值跳变），向上拖变亮。 */
    fun nudge(delta: Float) = set(level + delta)

    /** 进阅读器：套用上次的亮度；跟随系统就一个属性都不写。 */
    fun enter() {
        if (stored > 0f) applyToWindow(stored)
    }

    /** 离开阅读器：窗口亮度还给系统。 */
    fun exit() {
        applyToWindow(null)
    }

    /** 松手一会儿后才落盘，避免拖动时每帧写一次 SharedPreferences。 */
    fun persist() {
        if (stored > 0f && store.readerBrightness != stored) store.readerBrightness = stored
    }

    private fun applyToWindow(value: Float?) {
        val w = window ?: return
        val lp = w.attributes
        val next = value ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        // 拖动时几乎每帧都会进来，变化不到 0.2% 就不必再惊动窗口管理
        if (next > 0f && abs(lp.screenBrightness - next) < 0.002f) return
        lp.screenBrightness = next
        w.attributes = lp
    }
}

/**
 * 阅读器窗口亮度：进页面套用、离开恢复，改动 320ms 后落盘。
 *
 * 小说与漫画阅读器共用同一份偏好（[SettingsStore.readerBrightness]）——
 * 读者在小说里调暗了，切到漫画不该又亮一下。
 */
@Composable
internal fun rememberReaderBrightness(): ReaderBrightnessState {
    val context = LocalContext.current
    val window = remember(context) { context.findActivity()?.window }
    val store = remember(context) { SettingsStore(context.applicationContext) }
    val systemLevel = remember(context) { systemBrightnessLevel(context) }
    val state = remember(window, store) { ReaderBrightnessState(window, store, systemLevel) }

    DisposableEffect(state) {
        state.enter()
        onDispose { state.exit() }
    }
    LaunchedEffect(state.stored) {
        if (state.stored > 0f) {
            delay(320)
            state.persist()
        }
    }
    return state
}

/**
 * 左边缘纵向拖动调亮度。
 *
 * 手势仲裁（这个功能最容易做坏的地方）：
 *  - 只有**按下点落在左侧 1/4** 且**纵向位移越过 12dp**才接管，接管之前一个事件都不消费，
 *    所以「点左侧翻上一页」、中间点显隐、正常上下滚动全都照原样走；
 *  - 接管之后在 **Initial 阶段**消费，LazyColumn / 横向分页器在这一帧就已经收不到这次拖动，
 *    不会出现「一边调亮度一边翻页」；
 *  - 横向拖动永远不接管，仍归分页器 —— 过阈值时若横向位移压过纵向位移就直接放手。
 */
@Composable
internal fun Modifier.readerBrightnessDrag(
    onStart: () -> Unit,
    onDelta: (Float) -> Unit,
    onEnd: () -> Unit,
): Modifier {
    val start = rememberUpdatedState(onStart)
    val delta = rememberUpdatedState(onDelta)
    val end = rememberUpdatedState(onEnd)
    return pointerInput(BRIGHTNESS_LEFT_FRACTION, BrightnessDragThreshold) {
        val thresholdPx = BrightnessDragThreshold.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.x > size.width * BRIGHTNESS_LEFT_FRACTION) return@awaitEachGesture
            val startY = down.position.y
            var lastY = startY
            var engaged = false
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial)
                    .changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val dy = change.position.y - lastY
                lastY = change.position.y
                if (!engaged) {
                    if (abs(change.position.y - startY) < thresholdPx) continue
                    // 横向为主的滑动交给翻页 / 分页器，亮度手势主动放手
                    if (abs(change.position.x - down.position.x) >= abs(change.position.y - startY)) break
                    engaged = true
                    start.value()
                    // 过阈值的那一小段不叠加，免得一上手亮度就跳一截
                    continue
                }
                // 按位移比例累加：拖满一屏高 ≈ 100% 的亮度行程，不会一上手就跳到底
                delta.value(-dy / size.height)
                change.consume()
            }
            if (engaged) end.value()
        }
    }
}

/**
 * 亮度浮层：压暗小牌 + 亮度图标 + 百分比，松手 900ms 后淡出。
 *
 * 压在正文上不能用卡片白（`MiuixTheme.colorScheme.surface`）—— 一块白牌盖在纸上
 * 看着像排版错了；只能用 [ScrimBar] 底 + 白字，和顶 / 底栏是同一套观感。
 */
@Composable
internal fun ReaderBrightnessHud(
    active: Boolean,
    level: Float,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) {
            visible = true
        } else if (visible) {
            delay(900)
            visible = false
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(FolioMotion.Instant)),
        exit = fadeOut(tween(FolioMotion.Normal)),
        modifier = modifier,
    ) {
        Surface(
            shape = G2RoundedCornerShape(BrightnessHudRadius),
            color = ScrimBar,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.BrightnessMedium,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = Color.White,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${(level * 100).roundToInt()}%",
                    style = MiuixTheme.textStyles.footnote1,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 系统当前亮度（0–1）。读不到（个别 ROM / 省电策略）就当中性值 65%。 */
private fun systemBrightnessLevel(context: Context): Float = runCatching {
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
}.getOrDefault(0.65f).coerceIn(SettingsStore.BRIGHTNESS_MIN, 1f)

/** 从任意 Context 里找 Activity：写窗口属性必须落在 Activity 的 Window 上。 */
private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal const val CLOUD_NEED_CONNECT = "云端书需要连接桌面端才能阅读"
