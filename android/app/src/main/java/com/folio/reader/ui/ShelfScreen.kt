package com.folio.reader.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.folio.reader.core.Book
import com.folio.reader.core.Origin
import com.folio.reader.core.SyncState
import com.folio.reader.data.ConnectionState
import com.folio.reader.data.CoverImage
import com.folio.reader.net.Notice
import com.folio.reader.ui.model.ShelfModel
import java.util.Locale
import kotlin.math.absoluteValue
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ListPopup
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.icons.basic.ArrowUpDown
import top.yukonga.miuix.kmp.icon.icons.useful.Cancel
import top.yukonga.miuix.kmp.icon.icons.useful.Confirm
import top.yukonga.miuix.kmp.icon.icons.useful.Info
import top.yukonga.miuix.kmp.icon.icons.useful.More
import top.yukonga.miuix.kmp.icon.icons.useful.Refresh
import top.yukonga.miuix.kmp.icon.icons.useful.Search
import top.yukonga.miuix.kmp.icon.icons.useful.SelectAll
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/* ==========================================================================
   书架（HyperOS / Miuix）
   --------------------------------------------------------------------------
   形态照搬澎湃 OS 的「相册 / 文件管理」：
     折叠大标题顶栏 → 灰页面底上的白卡片 → 封面墙

   结构只有三层：
   1. 顶栏：白底 + 折叠大标题「书架」，右侧铃铛 / 搜索 / 导入 / 同步；
   2. 头部卡片区：概览行、搜索框、筛选胶囊、公告与未连接横幅；
   3. 内容：最近在读的一本放成「继续阅读」卡片，其余书按封面墙排开。

   封面仍是主角：12dp 圆角、淡投影、纸色占位；书名 footnote1、进度 footnote2。
   选中 / 长按态用主题蓝描边。长按封面（或点封面右上角 ⋯）出 ListPopup 菜单，
   行为与旧版完全一致。
   ========================================================================== */

@Composable
private fun ShelfDiscover(
    session: com.folio.reader.ui.session.SessionStore,
    onManage: () -> Unit,
    onOpenBook: (Book) -> Unit,
) {
    // 网格自带 PageMargin，卡片这里别再叠一层横向内边距。
    FolioGroupCard(modifier = Modifier) {
        DownloadCatalog(session, compact = true, onExpand = onManage, onOpenBook = onOpenBook)
    }
}

/**
 * 书架。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShelfScreen(
    model: ShelfModel,
    onOpenBook: (Book) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSyncStatus: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenNotices: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
) {
    val vm = model.session
    val state by vm.shelf.collectAsStateWithLifecycle()
    val notices by vm.noticeState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    var searchOpen by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Book?>(null) }
    var pendingRemove by remember { mutableStateOf<Book?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    // 多选：纯页面内局部状态，不进 SessionStore —— 一套「选了哪几本」不值得写盘，
    // 也不该让同步 / 书架状态机跟着它变化。
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    // 批量移出的待确认列表；非空时弹确认面板。
    var pendingBatchRemove by remember { mutableStateOf<List<Book>?>(null) }
    // 排序面板：四档，选中记进 SettingsStore，书架顺序立刻重排。
    var sortOpen by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> vm.importDocuments(uris) }

    LaunchedEffect(state.message) {
        val text = state.message ?: return@LaunchedEffect
        message = text
        vm.dismissMessage()
    }

    // 分区要过滤 + 去重 + 排序（O(n log n)）。搜索框开关、长按菜单这些局部状态
    // 变化不该带动整份书架重算，按真正影响结果的输入做记忆。
    val sections = remember(
        state.books,
        state.progress,
        state.filter,
        state.query,
        state.sort,
        state.hideRemoteWhenOffline,
        state.online,
    ) { state.sections }

    // 封面墙里翻到新导入的书：先按「头部区 + 分区标题 + 每本一格」换算成网格下标。
    // 大标题交给顶栏（折叠大标题），网格里不再单独占一格，所以头部只剩两块。
    val headerItems = 2
    LaunchedEffect(state.highlightId, sections) {
        val id = state.highlightId ?: return@LaunchedEffect
        var index = headerItems + if (sections.any { it.key == "continue" }) 1 else 0
        var target = -1
        for (section in sections) {
            if (section.key == "continue") continue
            index += 1 // 分区标题占一格
            val offset = section.books.indexOfFirst { it.id == id }
            if (offset >= 0) {
                target = index + offset
                break
            }
            index += section.books.size
        }
        if (target >= 0) gridState.animateScrollToItem(target)
        vm.clearHighlight()
    }

    val importAction = { importLauncher.launch(IMPORT_MIME_TYPES) }

    /* ---------------- 多选（页面内局部状态） ---------------- */

    // 可选集合按当前分区里的书算：分区已经做过过滤 + 去重，全选不会选到看不见的书。
    val selectableIds = remember(sections) {
        sections.flatMap { it.books }.map { it.id }.distinct()
    }
    val allSelected = selectableIds.isNotEmpty() && selectableIds.all { it in selectedIds }
    val selectedBooks = remember(state.books, selectedIds) {
        if (selectedIds.isEmpty()) emptyList() else state.books.filter { it.id in selectedIds }
    }
    val exitSelection = {
        selecting = false
        selectedIds = emptySet()
    }
    val toggleSelect: (String) -> Unit = { id ->
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    // 多选时返回键只退出多选，不退出页面。
    BackHandler(enabled = selecting) { exitSelection() }

    val scheme = MiuixTheme.colorScheme
    val scrollBehavior = MiuixScrollBehavior()

    // 下拉刷新的转圈由 PullToRefresh 自己接管，但「结束」要靠 isRefreshing 落回 false。
    // 同步没起来时（没填地址 / 非 Wi-Fi / 连不上）syncNow 只弹一条提示，不会把
    // syncing 置真，转圈就会卡在阈值上、连网格的滚动一起吞掉 —— 这里给它一个兜底。
    var pullRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(pullRefreshing, state.syncing) {
        if (state.syncing) {
            pullRefreshing = false
        } else if (pullRefreshing) {
            kotlinx.coroutines.delay(1500)
            if (!state.syncing) pullRefreshing = false
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = scheme.background,
        topBar = {
            if (selecting) {
                // 多选：收起大标题，顶栏直接变计数（HyperOS 相册就是这么做的）。
                SmallTopAppBar(
                    title = "已选 ${selectedIds.size} 本",
                    color = scheme.surface,
                    navigationIcon = {
                        FolioTextAction(text = "取消", onClick = { exitSelection() })
                    },
                    actions = {
                        FolioTextAction(
                            text = if (allSelected) "反选" else "全选",
                            onClick = {
                                selectedIds = if (allSelected) emptySet() else selectableIds.toSet()
                            },
                        )
                        FolioTextAction(text = "完成", onClick = { exitSelection() })
                    },
                )
            } else {
                TopAppBar(
                    title = "书架",
                    largeTitle = "书架",
                    color = scheme.surface,
                    actions = {
                        ShelfTopBarActions(
                            state = state,
                            searchOpen = searchOpen,
                            hasUnreadNotices = notices.unreadCount > 0,
                            onToggleSearch = { searchOpen = !searchOpen },
                            onImport = importAction,
                            onSync = { vm.syncNow() },
                            onOpenNotices = onOpenNotices,
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
        },
        bottomBar = {
            Column {
                if (selecting) {
                    SelectionActionBar(
                        onSyncSelected = {
                            val uploadable = selectedBooks.count {
                                it.hasLocalFile && !it.isCloud && !it.isSourceBook
                            }
                            if (selectedBooks.isEmpty()) {
                                message = "先选几本再操作"
                            } else {
                                exitSelection()
                                if (uploadable > 0) {
                                    vm.syncNow()
                                    message = "已把所选的 $uploadable 本交给同步"
                                } else {
                                    message = "所选的书还没有本机正文，没有可上传的内容"
                                }
                            }
                        },
                        onRemoveSelected = {
                            if (selectedBooks.isEmpty()) message = "先选几本再操作"
                            else pendingBatchRemove = selectedBooks
                        },
                    )
                }
                bottomBar()
            }
        },
    ) { padding ->
        CompositionLocalProvider(LocalFolioScrollBehavior provides scrollBehavior) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = LibraryContentMaxWidth).fillMaxWidth()) {
                    // 列数跟着可用宽度走：手机 3 列、横屏 4–5 列、平板 6 列。
                    // 固定 3 列在平板上会把封面拉到 200dp 以上，一屏只剩 6 本。
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        PullToRefresh(
                            isRefreshing = state.syncing || pullRefreshing,
                            onRefresh = {
                                pullRefreshing = true
                                vm.syncNow()
                            },
                            modifier = Modifier.fillMaxSize(),
                            // 只借它给转圈定位到状态栏下方：网格自己的内边距还在网格上，
                            // 两处各管一件事，不会叠成双份留白。
                            contentPadding = PaddingValues(top = padding.calculateTopPadding()),
                            topAppBarScrollBehavior = null,
                            color = scheme.primary,
                            refreshTexts = PULL_REFRESH_TEXTS,
                            refreshTextStyle = MiuixTheme.textStyles.footnote2,
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(shelfColumnsFor(maxWidth)),
                                state = gridState,
                                // folioScroll：把滚动接到顶栏的折叠行为上，大标题才会跟着收起。
                                modifier = Modifier.fillMaxSize().folioScroll(),
                                contentPadding = PaddingValues(
                                    start = PageMargin,
                                    end = PageMargin,
                                    top = padding.calculateTopPadding() + 8.dp,
                                    bottom = padding.calculateBottomPadding() + 24.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                item(key = "shelf-header", span = { GridItemSpan(maxLineSpan) }) {
                                    ShelfHeader(
                                        state = state,
                                        searchOpen = searchOpen,
                                        onQueryChange = vm::setQuery,
                                        onSelectFilter = vm::setFilter,
                                        sort = state.sort,
                                        onOpenSort = { sortOpen = true },
                                        onOpenSyncStatus = onOpenSyncStatus,
                                        onConnect = onOpenSettings,
                                        onDismissOfflineBanner = vm::dismissBanner,
                                        notice = notices.bannerNotice,
                                        onDismissNotice = vm::dismissNotice,
                                        importing = state.importing,
                                        importLabel = state.importLabel.ifBlank { "正在导入…" },
                                    )
                                }

                                item(key = "shelf-discover", span = { GridItemSpan(maxLineSpan) }) {
                                    ShelfDiscover(vm, onOpenSources, onOpenBook)
                                }

                                if (sections.isEmpty()) {
                                    item(key = "shelf-empty", span = { GridItemSpan(maxLineSpan) }) {
                                        // 固定高度而不是 heightIn：网格项的最大高度是无穷大，
                                        // heightIn 会让 EmptyShelf 的 fillMaxSize 失效、内容贴顶。
                                        Box(Modifier.fillMaxWidth().height(340.dp)) {
                                            EmptyShelf(
                                                hasBooks = state.books.isNotEmpty(),
                                                onImport = importAction,
                                                onConnect = onOpenSettings,
                                            )
                                        }
                                    }
                                } else {
                                    sections.forEach { section ->
                                        if (section.key == "continue") {
                                            item(
                                                key = "continue-hero",
                                                span = { GridItemSpan(maxLineSpan) },
                                            ) {
                                                val featured = section.books.first()
                                                ContinueCard(
                                                    book = featured,
                                                    state = state,
                                                    selectMode = selecting,
                                                    selected = featured.id in selectedIds,
                                                    onOpen = {
                                                        if (selecting) {
                                                            toggleSelect(featured.id)
                                                        } else {
                                                            onOpenBook(featured)
                                                        }
                                                    },
                                                )
                                            }
                                        } else {
                                            item(
                                                key = "header-${section.key}",
                                                span = { GridItemSpan(maxLineSpan) },
                                            ) {
                                                SectionLabel(
                                                    title = section.title.substringBefore("（"),
                                                    count = section.books.size,
                                                    action = null,
                                                    onAction = onOpenSources,
                                                )
                                            }
                                            itemsIndexed(
                                                items = section.books,
                                                key = { _, book -> "book-${section.key}-${book.id}" },
                                            ) { index, book ->
                                                val rowKey = "${section.key}-${book.id}"
                                                Reveal(index = index) {
                                                    BookCell(
                                                        book = book,
                                                        // 只传单元格自己用得到的值：整份 ShelfUiState 是不稳定类型，
                                                        // 传进来会让同步 / 进度变化时每个可见封面都跟着重组。
                                                        badge = state.badgeOf(book),
                                                        transferPercent = state.transferPercent(book),
                                                        percent = state.progressPercentOf(book),
                                                        summary = state.progressSummaryOf(book),
                                                        readable = state.readable(book),
                                                        highlighted = state.highlightId == book.id,
                                                        selectMode = selecting,
                                                        selected = book.id in selectedIds,
                                                        menuOpen = menuFor == rowKey,
                                                        onToggleSelect = { toggleSelect(book.id) },
                                                        onToggleMenu = {
                                                            menuFor = if (menuFor == rowKey) null else rowKey
                                                        },
                                                        onOpen = {
                                                            menuFor = null
                                                            onOpenBook(book)
                                                        },
                                                        onSelectMode = {
                                                            menuFor = null
                                                            selecting = true
                                                            selectedIds = setOf(book.id)
                                                        },
                                                        onDownload = {
                                                            menuFor = null
                                                            vm.downloadOffline(book)
                                                        },
                                                        onDeleteLocal = {
                                                            menuFor = null
                                                            pendingDelete = book
                                                        },
                                                        onRemoveFromShelf = {
                                                            menuFor = null
                                                            pendingRemove = book
                                                        },
                                                        onSyncStatus = {
                                                            menuFor = null
                                                            onOpenSyncStatus()
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    message?.let { text ->
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(bottom = padding.calculateBottomPadding()),
                        ) {
                            Snack(text = text, onDismiss = { message = null })
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { book ->
        ConfirmSheet(
            title = "删除本机副本？",
            summary = "只会删掉手机上的《${book.title}》，桌面端那份不受影响。",
            confirmText = "删除",
            onCancel = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                vm.deleteLocalCopy(book)
            },
        )
    }

    pendingRemove?.let { book ->
        ConfirmSheet(
            title = "从手机书架移除？",
            summary = "《${book.title}》会从手机书架消失，桌面端那份不受影响；下次同步会重新出现。",
            confirmText = "移除",
            onCancel = { pendingRemove = null },
            onConfirm = {
                pendingRemove = null
                vm.removeFromShelf(book)
            },
        )
    }

    // 批量移出：只有「手机上是唯一副本」的书才不可逆，那几本必须在确认里点名。
    // 走的是同一套 ConfirmSheet + 既有的 deleteLocalCopy / removeFromShelf，不另起协议。
    pendingBatchRemove?.let { books ->
        val uniqueCopies = books.filter { isOnlyCopyOnPhone(it, state) }
        val uniqueNames = uniqueCopies
            .take(3)
            .joinToString("、") { "《${it.title}》" } +
            if (uniqueCopies.size > 3) " 等 ${uniqueCopies.size} 本" else ""
        ConfirmSheet(
            title = "移出所选的 ${books.size} 本？",
            summary = buildString {
                append("这 ${books.size} 本会从手机书架消失，桌面端上的书不受影响。")
                if (uniqueCopies.isNotEmpty()) {
                    append("其中 $uniqueNames 在手机上是唯一副本，移出后两端都没有了。")
                }
            },
            confirmText = "移出",
            onCancel = { pendingBatchRemove = null },
            onConfirm = {
                pendingBatchRemove = null
                books.forEach { book ->
                    if (isOnlyCopyOnPhone(book, state)) vm.deleteLocalCopy(book) else vm.removeFromShelf(book)
                }
                exitSelection()
            },
        )
    }

    if (sortOpen) {
        SortSheet(
            selected = state.sort,
            onSelect = { key ->
                sortOpen = false
                vm.setShelfSort(key)
            },
            onDismiss = { sortOpen = false },
        )
    }
}

/**
 * 这本书是不是「手机上的唯一副本」：正文在手机、来源是本机、还没上传到桌面端。
 *
 * 桌面端的书（[Origin.DESKTOP]）和已经同步过的本机书，删掉手机这份都还有另一份；
 * 只有本机导入、从未上传过的那些，删了就是真的没了。
 */
private fun isOnlyCopyOnPhone(book: Book, state: ShelfUiState): Boolean =
    book.hasLocalFile &&
        !book.isCloud &&
        book.origin == Origin.LOCAL &&
        state.stateOf(book) != SyncState.SYNCED

/* ---------------- 头部区 ---------------- */

/**
 * 封面墙的列数：按可用宽度分档。
 *
 * 原来固定三列，手机上刚好，平板 / 横屏上每本封面会被拉到 200dp 以上，
 * 一屏只剩两行。按「最小封面约 100dp」分档，最多 6 列。
 */
private fun shelfColumnsFor(width: Dp): Int = when {
    width < 340.dp -> 2
    width < 480.dp -> 3
    width < 640.dp -> 4
    width < 840.dp -> 5
    else -> 6
}

/**
 * 头部区：统计 + 搜索 + 筛选 + 横幅 + 导入进度。
 *
 * 合成一整块后间距由内部控制，网格里只占一格，滚动定位也只要数「几格」。
 */
@Composable
private fun ShelfHeader(
    state: ShelfUiState,
    searchOpen: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (String) -> Unit,
    sort: String,
    onOpenSort: () -> Unit,
    onOpenSyncStatus: () -> Unit,
    onConnect: () -> Unit,
    onDismissOfflineBanner: () -> Unit,
    notice: Notice?,
    onDismissNotice: (String) -> Unit,
    importing: Boolean,
    importLabel: String,
) {
    Column(Modifier.fillMaxWidth()) {
        ShelfStats(
            bookCount = state.books.size,
            localBytes = state.localBytes,
            online = state.online,
            connection = state.connection,
            connectionLabel = state.connectionLabel,
            syncing = state.syncing,
            onOpenSyncStatus = onOpenSyncStatus,
        )

        AnimatedVisibility(
            visible = searchOpen,
            enter = fadeIn(tween(FolioMotion.Normal)) + expandVertically(tween(FolioMotion.Normal)),
            exit = fadeOut(tween(FolioMotion.Instant)) + shrinkVertically(tween(FolioMotion.Normal)),
        ) {
            // HyperOS 的搜索框是一块填充灰的圆角输入框，占位文字用 label 顶替。
            TextField(
                value = state.query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                label = "搜书名或作者",
                useLabelAsPlaceholder = true,
                singleLine = true,
                cornerRadius = 16.dp,
                leadingIcon = {
                    Icon(
                        imageVector = MiuixIcons.Useful.Search,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp).size(18.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                },
            )
        }

        FilterChips(
            selected = state.filter,
            onSelect = onSelectFilter,
            sort = sort,
            onOpenSort = onOpenSort,
            modifier = Modifier.padding(top = 12.dp),
        )

        // 公告横幅只挂在书架首屏：第一条未读，关掉即记 id 不再出现。
        AnimatedVisibility(
            visible = notice != null,
            enter = fadeIn(tween(FolioMotion.Normal)) + expandVertically(tween(FolioMotion.Normal)),
            exit = fadeOut(tween(FolioMotion.Instant)) + shrinkVertically(tween(FolioMotion.Normal)),
        ) {
            if (notice != null) {
                NoticeBanner(
                    title = notice.title,
                    body = notice.body,
                    date = notice.date,
                    onDismiss = { onDismissNotice(notice.id) },
                )
            }
        }
        AnimatedVisibility(
            visible = state.showBanner,
            enter = fadeIn(tween(FolioMotion.Normal)) + expandVertically(tween(FolioMotion.Normal)),
            exit = fadeOut(tween(FolioMotion.Instant)) + shrinkVertically(tween(FolioMotion.Normal)),
        ) {
            OfflineBanner(onConnect = onConnect, onDismiss = onDismissOfflineBanner)
        }

        AnimatedVisibility(
            visible = importing,
            enter = fadeIn(tween(FolioMotion.Normal)) + expandVertically(tween(FolioMotion.Normal)),
            exit = fadeOut(tween(FolioMotion.Instant)) + shrinkVertically(tween(FolioMotion.Normal)),
        ) {
            ImportStrip(label = importLabel)
        }
    }
}

/* ---------------- 顶栏 ---------------- */

/**
 * 顶栏动作：铃铛（未读带圆点）/ 搜索 / 导入 / 同步。
 *
 * 全部走 FolioNavIcon——HyperOS 顶栏的图标是主题蓝的无底色图标，
 * 同步中用一枚小转圈替换图标，位置不变，避免点两次点到别的按钮。
 */
@Composable
private fun ShelfTopBarActions(
    state: ShelfUiState,
    searchOpen: Boolean,
    hasUnreadNotices: Boolean,
    onToggleSearch: () -> Unit,
    onImport: () -> Unit,
    onSync: () -> Unit,
    onOpenNotices: () -> Unit,
) {
    FolioNavIcon(
        icon = Icons.Outlined.Notifications,
        description = if (hasUnreadNotices) "公告（有未读）" else "公告",
        onClick = onOpenNotices,
        showDot = hasUnreadNotices,
    )
    FolioNavIcon(
        icon = MiuixIcons.Useful.Search,
        description = if (searchOpen) "关闭搜索" else "搜索",
        onClick = onToggleSearch,
    )
    FolioNavIcon(
        icon = Icons.Outlined.Add,
        description = "导入书籍",
        onClick = onImport,
    )
    if (state.syncing) {
        Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
        }
    } else {
        FolioNavIcon(
            icon = MiuixIcons.Useful.Refresh,
            description = "同步",
            onClick = onSync,
        )
    }
}

/**
 * 书架概览：本数、占用、连接状态。
 *
 * 一行小字放在内容顶部，点一下进同步页；侧边一颗小圆点表示在线 / 离线。
 */
@Composable
private fun ShelfStats(
    bookCount: Int,
    localBytes: Long,
    online: Boolean,
    connection: ConnectionState,
    connectionLabel: String,
    syncing: Boolean,
    onOpenSyncStatus: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    // 只依赖六个值：搜索框每敲一个字、封面滚动时都不必重排这一行。
    val connectionText = when {
        syncing -> "同步中…"
        online -> connectionLabel
        connection == ConnectionState.NEED_RECONNECT -> ConnectionState.NEED_RECONNECT.label
        connection == ConnectionState.UNKNOWN -> "未连接桌面端"
        else -> connectionLabel
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = MinTouchTarget)
            .clip(G2RoundedCornerShape(GroupRadius))
            .clickable(onClick = onOpenSyncStatus)
            .padding(vertical = 2.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (online) scheme.primary else scheme.onSurfaceVariantSummary)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$bookCount 本 · ${mbOf(localBytes)} MB · $connectionText",
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun mbOf(bytes: Long): String =
    String.format(Locale.US, "%.1f", bytes / 1048576.0)

/* ---------------- 未连接横幅 ---------------- */

@Composable
private fun OfflineBanner(onConnect: () -> Unit, onDismiss: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = G2RoundedCornerShape(GroupRadius),
        color = scheme.secondaryContainer,
        contentColor = scheme.onSurface,
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧一颗「云断开」圆标：HyperOS 通知卡的标准形态，纯色圆底 + 白图标。
            BannerIcon(color = BrandNegative) {
                Icon(
                    imageVector = MiuixIcons.Useful.Cancel,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = BrandPaper,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "未连接桌面端",
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "同步与下载暂停；本机书照常可读。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FolioTextAction(text = "去连接", onClick = onConnect)
            Box(
                Modifier
                    .size(MinTouchTarget)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Useful.Cancel,
                    contentDescription = "不再提示",
                    modifier = Modifier.size(16.dp),
                    tint = scheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/* ---------------- 公告横幅 ---------------- */

/**
 * 启动公告横幅：第一条未读公告，右侧 × 关掉后写入已读 id。
 *
 * 与未连接横幅同一种视觉（填充灰底 + 16dp 圆角），不抢封面墙的注意力。
 */
@Composable
private fun NoticeBanner(
    title: String,
    body: String,
    date: String,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = G2RoundedCornerShape(GroupRadius),
        color = scheme.secondaryContainer,
        contentColor = scheme.onSurface,
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 公告用主题蓝圆底 + 「信息」图标，和离线横幅的红圆底区分开。
            BannerIcon(color = scheme.primary) {
                Icon(
                    imageVector = MiuixIcons.Useful.Info,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = BrandPaper,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (date.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = date,
                            style = MiuixTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    }
                }
                if (body.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = body,
                        style = MiuixTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariantSummary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                Modifier
                    .size(MinTouchTarget)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Useful.Cancel,
                    contentDescription = "关闭公告",
                    modifier = Modifier.size(16.dp),
                    tint = scheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/* ---------------- 筛选 ---------------- */

/**
 * 横幅左侧的圆形图标底：HyperOS 通知卡的标准件。
 *
 * 36dp 纯色圆 + 居中白色图标，把「这是一条系统级提示」的语感做出来，
 * 不再是一排裸文字。
 */
@Composable
private fun BannerIcon(color: Color, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * 筛选：横向滚动的胶囊，宽度随文字，不做「等分五格」的分段控件感。
 *
 * 等分在窄屏上每个只有 59dp，「桌面端」这种三字标签几乎贴边；
 * 内容宽度 + 横向滚动在窄屏也不会挤。
 */
@Composable
private fun FilterChips(
    selected: String,
    onSelect: (String) -> Unit,
    sort: String,
    onOpenSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShelfUiState.FILTERS.forEach { (key, label) ->
            FolioFilterChip(
                label = label,
                selected = key == selected,
                onClick = { onSelect(key) },
            )
        }
        // 排序挂在筛选条末尾：与「筛选」同一层级的视图偏好，不占顶栏位置。
        // 胶囊里带当前排序名，点开才看到四档，平时一眼知道现在按什么排。
        SortChip(
            label = ShelfUiState.sortLabelOf(sort),
            onClick = onOpenSort,
        )
    }
}

/** 筛选条末尾的排序胶囊：标题 + 一枚下拉箭头。 */
@Composable
private fun SortChip(label: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Surface(
        modifier = Modifier.heightIn(min = ControlHeight - 6.dp),
        shape = G2RoundedCornerShape(ControlHeight / 2),
        color = scheme.secondaryContainer,
    ) {
        Row(
            Modifier
                .clickable(onClick = onClick)
                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = MiuixIcons.Basic.ArrowUpDown,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = scheme.onSurfaceVariantSummary,
            )
        }
    }
}

/**
 * 排序选择：HyperOS 的底部面板 + 四行单选。
 *
 * 不用下拉菜单：四档文字都不短（「最近阅读」「导入时间」），底部面板每行一整条更好点，
 * 也和项目里其它选择类面板（主题色、底色）保持同一种交互。
 */
@Composable
private fun SortSheet(
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    FolioSheet(onDismiss = onDismiss, contentMaxWidth = DialogContentMaxWidth) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetPadding)) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "排序方式",
                style = MiuixTheme.textStyles.title4,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            ShelfUiState.SORTS.forEach { (key, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .clip(G2RoundedCornerShape(12.dp))
                        .clickable { onSelect(key) }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MiuixTheme.textStyles.body1,
                        color = if (key == selected) scheme.primary else scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (key == selected) {
                        Icon(
                            imageVector = MiuixIcons.Useful.Confirm,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = scheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ImportStrip(label: String) {
    val scheme = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = scheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = null,
            modifier = Modifier.fillMaxWidth(),
            height = 3.dp,
        )
    }
}

/* ---------------- 分区标题 ---------------- */

@Composable
private fun SectionLabel(title: String, count: Int, action: String? = null, onAction: () -> Unit = {}) {
    FolioSectionHeader(
        text = title,
        trailing = "$count 本",
        topGap = 0.dp,
        action = action,
        onAction = onAction,
    )
}

/* ---------------- 空状态 ---------------- */

@Composable
private fun EmptyShelf(hasBooks: Boolean, onImport: () -> Unit, onConnect: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FolioEmptyState(
            title = if (hasBooks) "没有符合条件的书" else "书架是空的",
            message = if (hasBooks) {
                "换个筛选条件，或清掉搜索词再看看。"
            } else {
                "导入 TXT，或点上方的书籍下载下载想读的书。"
            },
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            actionLabel = if (hasBooks) null else "从文件导入 TXT",
            onAction = onImport,
        )
        if (!hasBooks) {
            FolioTextAction(text = "连接桌面端", onClick = onConnect)
        }
    }
}

/* ---------------- 继续阅读 ---------------- */

@Composable
private fun ContinueCard(
    book: Book,
    state: ShelfUiState,
    onOpen: () -> Unit,
    selectMode: Boolean = false,
    selected: Boolean = false,
) {
    val summary = state.progressSummaryOf(book)
    val percent = state.progressPercentOf(book)
    val palette = LocalReadingPalette.current
    // 整张卡片是一颗主题色的深浅渐变胶囊：书架里唯一一块彩色区域，
    // 焦点全在「继续读」这一件事上；白字压底，按下仍按 HyperOS 的「Sink」下沉。
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = GroupRadius,
        insideMargin = PaddingValues(14.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onOpen,
        colors = CardDefaults.defaultColors(color = Color.Transparent),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(G2RoundedCornerShape(GroupRadius))
                .background(
                    Brush.linearGradient(
                        0f to palette.accent,
                        1f to lerp(palette.accent, BrandInk, 0.42f),
                    ),
                )
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    CoverArt(
                        book = book,
                        dimmed = false,
                        modifier = Modifier.width(62.dp).aspectRatio(0.68f),
                        radius = 12.dp,
                        initialSize = 24.sp,
                        highlighted = selected,
                    )
                    // 多选时这张「继续阅读」也能被选中：封面右上角挂同一颗勾选徽标。
                    if (selectMode) {
                        SelectionBadge(
                            selected = selected,
                            modifier = Modifier.align(Alignment.TopEnd).padding(3.dp),
                            size = 18.dp,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "继续阅读",
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = book.title,
                        style = MiuixTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            val chapter = summary.chapterText
                            if (chapter.isNotBlank()) {
                                append(chapter)
                            } else {
                                append(state.sourceLabelOf(book))
                                book.author?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
                            }
                        },
                        style = MiuixTheme.textStyles.footnote2,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HeroProgressRail(
                            progress = (percent / 100.0).toFloat(),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = summary.percentText.ifBlank { "已开始" },
                            style = MiuixTheme.textStyles.footnote2,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = MiuixIcons.Basic.ArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = Color.White.copy(alpha = 0.85f),
                )
            }
        }
    }
}

/** 渐变卡片上的进度条：白轨透明底，白色高亮填充，不复用页面里的主题蓝款。 */
@Composable
private fun HeroProgressRail(progress: Float, modifier: Modifier = Modifier) {
    val filled by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(FolioMotion.Normal, easing = FolioMotion.Easing),
        label = "hero-rail-progress",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.28f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(filled)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/* ---------------- 单本书（封面墙一格） ---------------- */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCell(
    book: Book,
    badge: BookBadge,
    transferPercent: Int,
    percent: Double,
    summary: ProgressSummary,
    readable: Boolean,
    highlighted: Boolean,
    menuOpen: Boolean,
    onToggleMenu: () -> Unit,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onDeleteLocal: () -> Unit,
    onRemoveFromShelf: () -> Unit,
    onSyncStatus: () -> Unit,
    selectMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onSelectMode: () -> Unit = {},
) {
    val scheme = MiuixTheme.colorScheme
    val dimmed = !readable

    val source = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(source, pressedScale = 0.97f)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                // 多选时单击 = 选中 / 取消，长按不再弹菜单（两件事会互相抢手势）。
                onClick = if (selectMode) onToggleSelect else onOpen,
                onLongClick = if (selectMode) null else onToggleMenu,
            ),
    ) {
        Box {
            CoverArt(
                book = book,
                dimmed = dimmed,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.68f),
                highlighted = highlighted || selected,
            )
            // 选中态：主题蓝 12% 遮罩盖住封面，勾选徽标在右上角。
            if (selected) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(G2RoundedCornerShape(12.dp))
                        .background(scheme.primary.copy(alpha = 0.12f))
                )
            }
            if (selectMode) {
                SelectionBadge(
                    selected = selected,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                )
            }
            if (badge != BookBadge.NONE) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(G2RoundedCornerShape(6.dp))
                        .background(scheme.surface.copy(alpha = 0.92f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(badgeColor(badge))
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = badgeLabel(badge, transferPercent),
                        style = MiuixTheme.textStyles.footnote2,
                        color = badgeColor(badge),
                        maxLines = 1,
                    )
                }
            }
            if (summary.read) {
                Text(
                    text = summary.percentText,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(G2RoundedCornerShape(6.dp))
                        .background(scheme.surface.copy(alpha = 0.92f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
            }
            // ⋯：封面右上角常驻，点一下就是旧版列表里的那套菜单。
            // 圆点视觉仍是 24dp，触控区放到 36dp——封面墙一格不到 110dp，手指按 24dp 太挤。
            // 多选时整颗藏起来：那时单击已经变成「选中」，再挂一个菜单入口只会添乱。
            if (!selectMode) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleMenu),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(scheme.surface.copy(alpha = 0.86f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Useful.More,
                            contentDescription = "书籍操作",
                            modifier = Modifier.size(14.dp),
                            tint = scheme.onSurfaceVariantSummary,
                        )
                    }
                    // ListPopup 只在 show 为真时才铺弹出层：折叠状态下几十个封面
                    // 各挂一个弹出层宿主，滚动时纯属白搭构图与测量。
                    val showMenu = remember { mutableStateOf(menuOpen) }
                    LaunchedEffect(menuOpen) { showMenu.value = menuOpen }
                    ListPopup(
                        show = showMenu,
                        onDismissRequest = { if (menuOpen) onToggleMenu() },
                    ) {
                        ListPopupColumn {
                            // 多选的入口：点它进多选，并默认选中当前这本。
                            BasicComponent(
                                title = "选择",
                                leftAction = {
                                    Icon(
                                        imageVector = MiuixIcons.Useful.SelectAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = scheme.primary,
                                    )
                                },
                                onClick = onSelectMode,
                            )
                            if (!book.isCloud && !book.isSourceBook && !book.hasLocalFile) {
                                BasicComponent(title = "下载到手机", onClick = onDownload)
                            }
                            if (book.hasLocalFile) {
                                BasicComponent(title = "删除本机副本", onClick = onDeleteLocal)
                            }
                            if (book.origin == Origin.DESKTOP || book.isSourceBook) {
                                BasicComponent(title = "从手机书架移除", onClick = onRemoveFromShelf)
                            }
                            BasicComponent(title = "查看同步状态", onClick = onSyncStatus)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = book.title,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = when {
                highlighted || selected -> scheme.primary
                dimmed -> scheme.disabledOnSurface
                else -> scheme.onSurface
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRail(
                progress = (percent / 100.0).toFloat(),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    summary.read -> summary.percentText
                    !readable -> if (book.isSourceBook) "已不支持" else "未下载"
                    else -> "未读"
                },
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
    }
}

/* ---------------- 多选 ---------------- */

/**
 * 多选的勾选徽标。
 *
 * 选中 = 主题蓝实心圆 + 对勾；未选中 = 一层薄白底 + 中性色描边的空心圈
 * （白底只为压在封面照片上也看得清，视觉上仍是空的）。
 */
@Composable
private fun SelectionBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val scheme = MiuixTheme.colorScheme
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (selected) scheme.primary else scheme.surface.copy(alpha = 0.55f))
            .border(
                width = 1.2.dp,
                color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary.copy(alpha = 0.7f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = MiuixIcons.Useful.Confirm,
                contentDescription = "已选中",
                modifier = Modifier.size(size * 0.62f),
                tint = scheme.onPrimary,
            )
        }
    }
}

/**
 * 多选时的底部动作条：两颗胶囊。
 *
 * 压在底部导航栏上方 —— HyperOS 的相册多选也是把动作放在底栏，拇指够得着；
 * 顶栏只留「全选 / 反选」与「完成」。
 */
@Composable
private fun SelectionActionBar(
    onSyncSelected: () -> Unit,
    onRemoveSelected: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Surface(color = scheme.background) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = PageMargin, end = PageMargin, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DialogButton(
                text = "同步所选",
                onClick = onSyncSelected,
                modifier = Modifier.weight(1f),
                filled = true,
            )
            DialogButton(
                text = "移出书架",
                onClick = onRemoveSelected,
                modifier = Modifier.weight(1f),
                filled = false,
            )
        }
    }
}

@Composable
private fun ProgressRail(progress: Float, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    val filled by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(FolioMotion.Normal, easing = FolioMotion.Easing),
        label = "rail-progress",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(scheme.dividerLine),
    ) {
        Box(
            Modifier
                .fillMaxWidth(filled)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(
                    // 填充从主色到主色亮端的横向渐变，比单色更「HyperOS 进度条」。
                    Brush.horizontalGradient(
                        listOf(scheme.primary, lerp(scheme.primary, Color.White, 0.28f)),
                    ),
                )
        )
    }
}

private fun badgeLabel(badge: BookBadge, percent: Int): String =
    if (badge == BookBadge.TRANSFERRING && percent in 1..99) {
        "传输中 $percent%"
    } else {
        badge.label
    }

@Composable
private fun badgeColor(badge: BookBadge): Color {
    val scheme = MiuixTheme.colorScheme
    return when (badge) {
        BookBadge.MISMATCH, BookBadge.FAILED -> BrandNegative
        BookBadge.TRANSFERRING -> scheme.primary
        BookBadge.SOURCE -> scheme.primary
        BookBadge.NOT_SYNCED, BookBadge.NEED_CONNECT, BookBadge.LOCAL_ONLY -> scheme.onSurfaceVariantSummary
        BookBadge.NONE -> scheme.onSurfaceVariantSummary
    }
}

/**
 * 封面。
 *
 * 有图就铺满；没图用书名哈希出一组低饱和纸色做竖向渐变，左侧一道书脊，
 * 中间放书名首字——空封面也像一本真书，而不是一块灰方块。
 * 长按 / 选区态用主题蓝描边（HyperOS 的选中态就是一圈蓝）。
 */
@Composable
private fun CoverArt(
    book: Book,
    dimmed: Boolean,
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
    initialSize: TextUnit = 22.sp,
    highlighted: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    // 一组 HSL 换算 + 一个 ImageRequest 对象：都只跟书有关，不该跟着每次重组重算。
    val hue = remember(book.title) { (book.title.hashCode().absoluteValue % 360).toFloat() }
    val paperTop = remember(hue) { Color.hsl(hue, 0.18f, 0.87f) }
    val paperBottom = remember(hue) { Color.hsl(hue, 0.24f, 0.74f) }
    val inkTone = remember(hue) { Color.hsl(hue, 0.34f, 0.24f) }
    val shape = remember(radius) { G2RoundedCornerShape(radius) }
    val context = LocalContext.current
    val request = remember(book.cover, book.id) {
        val remoteCover = book.cover?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
        ImageRequest.Builder(context).data(remoteCover ?: CoverImage.of(book)).build()
    }
    Box(
        modifier
            .shadow(elevation = if (dimmed) 0.dp else CoverElevation, shape = shape, clip = false, ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.55f))
            .clip(shape)
            .background(Brush.verticalGradient(listOf(paperTop, paperBottom)))
            .border(
                width = if (highlighted) 2.dp else 0.5.dp,
                color = if (highlighted) scheme.primary else inkTone.copy(alpha = 0.12f),
                shape = shape,
            )
            .alpha(if (dimmed) 0.55f else 1f),
    ) {
        // 顶部一道 18% 白的高光 + 底部一道渐深的暗角，压出纸面弧度；
        // 只叠两层渐变，封面有无图片都适用，成本可以忽略。
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.62f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.16f),
                    ),
                ),
        )
        Box(
            Modifier
                .fillMaxHeight()
                .width(4.dp)
                .background(inkTone.copy(alpha = 0.12f))
        )
        Text(
            text = book.title.take(1).ifBlank { "书" },
            modifier = Modifier.align(Alignment.Center),
            fontSize = initialSize,
            fontWeight = FontWeight.SemiBold,
            color = inkTone.copy(alpha = 0.78f),
        )
        // 有封面就盖在纸色底上；加载失败时这张图不画，回落到书名首字。
        if (book.cover != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/* ---------------- 提示 / 确认 ---------------- */

@Composable
private fun Snack(text: String, onDismiss: () -> Unit) {
    LaunchedEffect(text) {
        kotlinx.coroutines.delay(2600)
        onDismiss()
    }
    val scheme = MiuixTheme.colorScheme
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Reveal {
            Surface(
                modifier = Modifier.padding(bottom = 24.dp, start = 24.dp, end = 24.dp),
                shape = G2RoundedCornerShape(HudRadius),
                color = scheme.onSurface.copy(alpha = 0.92f),
                contentColor = scheme.surface,
                shadowElevation = HudElevation,
            ) {
                Text(
                    text = text,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.surface,
                )
            }
        }
    }
}

/**
 * 破坏性确认：HyperOS 的底部面板 + 两颗胶囊按钮（灰取消 / 蓝确认）。
 * 面板宿主沿用项目自己的 FolioSheet，形态已经是澎湃的底部弹层。
 */
@Composable
private fun ConfirmSheet(
    title: String,
    summary: String,
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    FolioSheet(onDismiss = onCancel, contentMaxWidth = DialogContentMaxWidth) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SheetPadding)) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MiuixTheme.textStyles.title4,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(LabelGap))
            Text(
                text = summary,
                style = MiuixTheme.textStyles.body2,
                color = scheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton(
                    text = "取消",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    filled = false,
                )
                DialogButton(
                    text = confirmText,
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    filled = true,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** 面板 / 弹窗里的胶囊按钮：filled 用主题蓝，否则用填充灰。 */
@Composable
private fun DialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean,
) {
    val scheme = MiuixTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = G2RoundedCornerShape(MinTouchTarget / 2),
        color = if (filled) scheme.primary else scheme.secondaryContainer,
        contentColor = if (filled) scheme.onPrimary else scheme.onSurface,
    ) {
        Box(
            Modifier.fillMaxWidth().height(MinTouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.button,
                color = if (filled) scheme.onPrimary else scheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/**
 * 下拉刷新的四段提示：下拉可同步 / 松手后同步 / 同步中 / 同步完成。
 *
 * 位置固定（Miuix 按下拉、过阈值、刷新中、完成四个状态各取一条）。
 */
private val PULL_REFRESH_TEXTS = listOf("下拉可同步", "松手后同步", "同步中…", "同步完成")

/** SAF 允许的类型：纯文本、EPUB、CBZ/ZIP 漫画，兜底给一个二进制流。 */
private val IMPORT_MIME_TYPES = arrayOf(
    "text/plain",
    "text/*",
    "application/epub+zip",
    "application/vnd.comicbook+zip",
    "application/x-cbz",
    "application/zip",
    "application/octet-stream",
)
