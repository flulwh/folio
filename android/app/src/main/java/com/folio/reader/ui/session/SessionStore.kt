package com.folio.reader.ui.session

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.folio.reader.FolioApp
import com.folio.reader.BuildConfig
import com.folio.reader.core.Book
import com.folio.reader.core.BookImporter
import com.folio.reader.core.JsonIo
import com.folio.reader.core.ProgressEntry
import com.folio.reader.core.ProgressMerger
import com.folio.reader.core.ReaderMark
import com.folio.reader.core.SearchHit
import com.folio.reader.core.SyncState
import com.folio.reader.core.TextParser
import com.folio.reader.core.TextSearch
import com.folio.reader.core.TocChapter
import com.folio.reader.core.comicPageFromPercent
import com.folio.reader.core.comicPercent
import com.folio.reader.core.epubFraction
import com.folio.reader.core.epubPercent
import com.folio.reader.data.ComicPage
import com.folio.reader.data.ConnectionManager
import com.folio.reader.data.ConnectionState
import com.folio.reader.data.DeleteConfirmer
import com.folio.reader.data.SettingsStore
import com.folio.reader.net.LanDiscovery
import com.folio.reader.net.UpdateCenter
import com.folio.reader.ui.ComicUiState
import com.folio.reader.ui.DeleteConfirmQueue
import com.folio.reader.ui.DeleteConfirmState
import com.folio.reader.ui.EpubUiState
import com.folio.reader.ui.PdfUiState
import com.folio.reader.ui.FontStoreUiState
import com.folio.reader.ui.NoticeUiState
import com.folio.reader.ui.PageTurn
import com.folio.reader.ui.ReaderUiState
import com.folio.reader.ui.SearchUiState
import com.folio.reader.ui.SettingsUiState
import com.folio.reader.ui.ShelfUiState
import com.folio.reader.ui.UpdateUiState
import android.view.KeyEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import org.readium.r2.shared.publication.Locator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用级会话状态（Application 作用域，不随页面销毁）。
 *
 * 分工（与架构文档 §1.5 一致）：
 *  - **书架真相**在 `books.json`，桌面端清单只用来算差集；
 *  - **连接状态**只由 [ConnectionManager] 判定，UI 不各写一套文案；
 *  - **云端正文零缓存**：小说经 `CloudChapterSource`（3 章内存），
 *    漫画经 `ImageLoader`（按字节内存 LRU），两者都不碰磁盘；
 *  - 进度：本地 0.6 秒防抖落盘，1.5 秒后回写桌面端，失败挂 `pending.json`。
 *
 * 页面各自的临时状态由 Voyager ScreenModel 持有；跨页共享的部分都在这里。
 */
class SessionStore(private val app: Application) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val container = (app as FolioApp).container
    private val settings = container.settings
    private val books = container.books
    private val progressStore = container.progress
    private val syncState = container.syncState
    private val files = container.files
    private val localComics = com.folio.reader.data.LocalComicStore(container.files)
    private val importer = container.importer
    private val cloud = container.cloud
    private val connection = container.connection
    private val progressSync = container.progressSync
    private val sync = container.sync
    /** 漫画页与封面统一走 Coil（见 FolioApp 的 SingletonImageLoader 配置）。 */
    private val coil: ImageLoader = SingletonImageLoader.get(app)
    /** 书签 / 划线：与进度分开一份文件，见 [MarkStore]。 */
    private val marks = container.marks
    private val marksSync = container.marksSync
    private val fonts = container.fonts
    private val fontRepository = container.fontRepository
    private var searchJob: Job? = null
    private var marksSyncJob: Job? = null
    private var fontCatalogJob: Job? = null
    private var updateJob: Job? = null
    private var noticeJob: Job? = null
    private var storageStatsJob: Job? = null

    private val _shelf = MutableStateFlow(ShelfUiState())
    val shelf: StateFlow<ShelfUiState> = _shelf.asStateFlow()

    private val _reader = MutableStateFlow(ReaderUiState())
    val reader: StateFlow<ReaderUiState> = _reader.asStateFlow()

    private val _comic = MutableStateFlow(ComicUiState())
    val comic: StateFlow<ComicUiState> = _comic.asStateFlow()

    /** EPUB 阅读页：本机专用，位置也只落本机。 */
    private val _epub = MutableStateFlow(EpubUiState())
    val epub: StateFlow<EpubUiState> = _epub.asStateFlow()

    private val _pdf = MutableStateFlow(PdfUiState())
    val pdf: StateFlow<PdfUiState> = _pdf.asStateFlow()

    private val _settings = MutableStateFlow(SettingsUiState())
    val settingsState: StateFlow<SettingsUiState> = _settings.asStateFlow()

    /** 字体商店：目录 + 已安装 + 当前下载进度。 */
    private val _fontStore = MutableStateFlow(FontStoreUiState())
    val fontStore: StateFlow<FontStoreUiState> = _fontStore.asStateFlow()

    /** 检查更新：只在用户点「检查更新」时走网络。 */
    private val _update = MutableStateFlow(UpdateUiState())
    val updateState: StateFlow<UpdateUiState> = _update.asStateFlow()

    /** 公告：启动时拉一次，设置页可回看，首屏横幅只显示第一条未读。 */
    private val _notices = MutableStateFlow(NoticeUiState())
    val noticeState: StateFlow<NoticeUiState> = _notices.asStateFlow()

    /** T11：桌面端要求删「唯一副本」时，等用户点确认的弹层状态。 */
    private val deleteConfirms = DeleteConfirmQueue()
    val deleteConfirm: StateFlow<DeleteConfirmState?> = deleteConfirms.request

    /** 当前页面路由：音量键只在小说阅读页消费，其余页面保持系统音量行为。 */
    private val _route = MutableStateFlow("")
    val route: StateFlow<String> = _route.asStateFlow()

    fun reportRoute(value: String) {
        _route.value = value
    }

    /** 目录跳章用的目标段落，由列表状态消费后清空。 */
    private val _scrollTarget = MutableStateFlow(-1)
    val scrollTarget: StateFlow<Int> = _scrollTarget.asStateFlow()

    /**
     * 跳转锁：跳章/跳痕迹/跳搜索命中落地之前，不接受列表与分页器上报的位置。
     *
     * 跳转瞬间列表还停在旧布局上，会把旧位置（常常是 0）上报回来，[updatePosition]
     * 照单全收就会把 chapterIndex / paraIndex 改写回旧值，看起来像「跳章跳回书首」。
     */
    private var jumpLocked = false
    private var jumpUnlockJob: Job? = null

    private fun lockJump() {
        jumpLocked = true
        jumpUnlockJob?.cancel()
        // 兜底：UI 万一个别分支没回调，600ms 后自动解锁，不会永久冻住进度上报
        jumpUnlockJob = scope.launch {
            delay(600)
            jumpLocked = false
        }
    }

    private fun unlockJump() {
        jumpUnlockJob?.cancel()
        jumpLocked = false
    }

    /**
     * 翻页请求：`seq` 自增代表「新的一次」，`direction` 1 下一页 / -1 上一页。
     *
     * 阅读页是自由滚动的 LazyColumn，翻页需要知道视口高度，所以由 ReaderScreen
     * 消费后自己 scrollBy；ViewModel 只负责收手势与音量键，不替 UI 决定像素。
     * `seq = 0` 是初始值，打开一本书时重置，避免把上次的请求补执行一次。
     */
    private val _pageTurn = MutableStateFlow(PageTurn())
    val pageTurn: StateFlow<PageTurn> = _pageTurn.asStateFlow()

    private var progressMap: MutableMap<String, ProgressEntry> = mutableMapOf()
    private var persistJob: Job? = null
    private var pushJob: Job? = null
    private var comicProgressJob: Job? = null
    private var readerLoadJob: Job? = null
    private var readerPrefetchJob: Job? = null
    private var readerGeneration = 0L
    private var comicLoadJob: Job? = null
    private var comicGeneration = 0L

    /** 发现请求的序号：自增即取消上一次（一次性广播 + 5 秒窗口）。 */
    private var discoverSeq = 0

    /** 已预取过下一话的（书 + 话），避免翻页时重复预取。 */
    private val prefetchedChapters = HashSet<String>()

    init {
        reloadLocal()
        loadSettingsState()
        if (settings.hasServer) {
            scope.launch { bootstrap() }
        }
    }

    /* ---------------- 启动 ---------------- */

    private suspend fun bootstrap() {
        val health = withContext(Dispatchers.IO) { connection.check(force = false) }
        applyHealth(health)
        if (!health.ok) return
        if (settings.autoSync && dueForAutoSync()) syncNow(silent = true)
    }

    /* ---------------- 本地数据 ---------------- */

    fun reloadLocal() {
        progressMap = progressStore.read()
        // 按 id 去重：迁移或并发写若在 books.json 里留下同一个 id 的两条，
        // 后面所有以 id 为 key 的地方（LazyColumn key、进度索引、同步状态）都会打架。
        val list = books.read().distinctBy { it.id }
        val states = syncState.read()
        _shelf.update {
            it.copy(
                books = list,
                progress = progressMap.toMap(),
                syncStates = states,
                offlineIds = list.filter { book -> book.hasLocalFile }.map { book -> book.id }.toSet(),
                localBytes = list.filter { book -> book.hasLocalFile }.sumOf { book -> book.size },
                lastSyncAt = syncState.lastSyncAt(),
                hideRemoteWhenOffline = settings.hideRemoteWhenOffline,
                sort = settings.shelfSort,
            )
        }
        _settings.update { it.copy(conflictCount = _shelf.value.conflictCount) }
    }

    /* ---------------- 连接 ---------------- */

    private fun applyHealth(health: ConnectionManager.Health) {
        _shelf.update {
            it.copy(
                connection = health.state,
                connectionLabel = if (health.ok) health.detail else health.message,
                serverVersion = health.serverVersion,
            )
        }
        _settings.update {
            it.copy(
                connection = health.state,
                connectionDetail = health.detail,
                serverVersion = health.serverVersion,
            )
        }
    }

    fun testConnection() {
        scope.launch {
            val health = withContext(Dispatchers.IO) { connection.check(force = true) }
            applyHealth(health)
            _shelf.update {
                it.copy(
                    message = when {
                        health.ok -> "连上了桌面端"
                        health.state == ConnectionState.NEED_RECONNECT ->
                            "地址或访问码改过了，再连一次"
                        else -> health.message
                    },
                )
            }
            // 刚连上：立刻把在线通道搭起来，不用等下一次前后台切换
            if (health.ok) startDeviceChannel()
        }
    }

    /** 断开连接：只清状态，不删书（本机的书照样能读）。 */
    fun disconnect() {
        stopDeviceChannel()
        connection.reset()
        applyHealth(ConnectionManager.Health(ConnectionState.UNKNOWN, ConnectionState.UNKNOWN.label))
        _shelf.update { it.copy(message = "已断开桌面端") }
    }

    /** 回前台：最多查一次健康检查，连着就顺手同步。 */
    fun onForeground() {
        if (!settings.hasServer) return
        scope.launch {
            val health = withContext(Dispatchers.IO) { connection.onForeground() }
            applyHealth(health)
            if (health.ok && settings.autoSync && !_shelf.value.syncing && dueForAutoSync()) {
                syncNow(silent = true)
            }
        }
    }

    /**
     * 回前台的自动同步限频。
     *
     * 桌面端连着时，每次切回 App 都跑一遍全量同步（清单 + 进度 + 痕迹 + 指令）
     * 是白耗流量和电；刚同步过就先跳过，手动同步不受影响。
     */
    private fun dueForAutoSync(): Boolean {
        val last = syncState.lastSyncAt()
        return last <= 0L || System.currentTimeMillis() - last >= AUTO_SYNC_MIN_GAP_MS
    }

    /* ---------------- T09：前台在线通道 ---------------- */

    /**
     * 开 SSE 长连接（ON_START 调）。
     *
     * 只在「有地址 + 是 Wi-Fi（若开了仅 Wi-Fi）」时连接；桌面端没有设备接口时
     * 通道会自己静默退出，这里不做任何状态展示。
     */
    fun startDeviceChannel() {
        if (!settings.hasServer) return
        if (settings.wifiOnly && !onWifi()) return
        connection.channel.start {
            val outcomes = sync.runPendingCommands(confirmer = deleteConfirmer)
            if (outcomes.isNotEmpty()) reloadLocal()
        }
    }

    /** 关 SSE（ON_STOP 调）。App 一退到后台连接就断，离线态自然出现。 */
    fun stopDeviceChannel() {
        connection.channel.stop()
    }

    /* ---------------- T11：删除唯一副本的确认 ---------------- */

    /**
     * 真实的「删唯一副本」确认器：挂起等用户点弹层。
     *
     * 默认实现 `DeleteConfirmer.REJECT` 会一律拒绝 —— 功能上是安全的，但等于
     * 「唯一副本永远删不掉」。这里把决定权交给用户，并且**只在用户点确认后**才
     * 放行删除；弹层被取消/替换时按拒绝处理（见 [DeleteConfirmQueue]）。
     */
    private val deleteConfirmer: DeleteConfirmer = deleteConfirms

    /** 用户点了确认 / 取消。 */
    fun answerDeleteConfirm(allow: Boolean) {
        deleteConfirms.answer(allow)
    }

    /** 当前是不是 Wi-Fi（「仅在 Wi-Fi 下同步」开关用）。 */
    private fun onWifi(): Boolean {
        val manager = app.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return true
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
    }

    /* ---------------- 同步 ---------------- */

    fun syncNow(silent: Boolean = false) {
        if (_shelf.value.syncing) return
        if (!settings.hasServer) {
            _shelf.update { it.copy(message = "先填地址和访问码") }
            return
        }
        if (settings.wifiOnly && !onWifi()) {
            _shelf.update { it.copy(message = "设置了只在 Wi-Fi 下同步，现在不是 Wi-Fi") }
            return
        }
        _shelf.update { it.copy(syncing = true) }
        scope.launch {
            val health = withContext(Dispatchers.IO) { connection.check(force = !silent) }
            applyHealth(health)
            if (!health.ok) {
                _shelf.update { it.copy(syncing = false, message = health.message) }
                return@launch
            }

            val outcome = sync.sync(
                downloadOnly = false,
                autoTransferUnder20MB = settings.autoTransferUnder20MB,
            )
            // 清单搬完之后再对齐进度：书 id 可能刚被归并过，晚一步更不容易丢。
            // 这一步是双向的 —— 桌面端更新的取回来，本机更新的推回去（新者赢）。
            val progressReport = withContext(Dispatchers.IO) { progressSync.sync() }
            // 兜底：本轮没拉到的历史 pending 条目再补一次
            withContext(Dispatchers.IO) { progressSync.flushPending() }
            // 痕迹同样等书 id 稳定后再合并；老桌面端没有 /api/marks 时静默跳过
            val marksOutcome = withContext(Dispatchers.IO) { marksSync.sync() }
            if (marksOutcome.changed) refreshOpenMarks()

            // T08：同步收尾顺手拉一次排队指令（桌面端没有设备接口时是空列表，不报错）。
            // 逐条串行 + 每条独立回执，执行完不单独提示：书架在下面统一 reload 一次就够了。
            withContext(Dispatchers.IO) { runCatching { sync.runPendingCommands(deleteConfirmer) } }

            val marksNote = when {
                !marksOutcome.supported -> null
                marksOutcome.failed > 0 -> marksOutcome.message
                marksOutcome.changed -> "痕迹已对齐"
                else -> null
            }
            val progressNote = progressReport.message.takeIf { it.isNotBlank() }
            val message = when {
                !outcome.ok -> outcome.message
                silent && outcome.ok -> null
                else -> listOfNotNull(outcome.message, progressNote, marksNote)
                    .joinToString(" · ")
            }
            _shelf.update { it.copy(syncing = false, message = message) }
            reloadLocal()
            applySyncedProgress(progressReport.adoptedIds)
            loadSettingsState()
        }
    }

    /** 同步状态页的单条「重试」。 */
    fun retrySync(book: Book) {
        scope.launch {
            if (book.hasLocalFile) {
                // 本机书：走一次整体同步，把上传补上
                syncNow(silent = false)
                return@launch
            }
            _shelf.update { it.copy(message = "正在重试《${book.title}》…") }
            val outcome = sync.pullBook(book.remoteId ?: book.id)
            _shelf.update { it.copy(message = outcome.message) }
            reloadLocal()
        }
    }

    fun dismissMessage() {
        _shelf.update { it.copy(message = null) }
        _settings.update { it.copy(message = null) }
    }

    /** 书架轻提示：用于「这台设备做不了」这类即时反馈。 */
    fun showMessage(text: String) {
        _shelf.update { it.copy(message = text) }
    }

    /** 关掉「未连接桌面端」横幅（本次进程内不再弹）。 */
    fun dismissBanner() {
        _shelf.update { it.copy(bannerDismissed = true) }
    }

    /** 列表已经滚到要高亮的那本之后调用。 */
    fun clearHighlight() {
        _shelf.update { it.copy(highlightId = null) }
    }

    /* ---------------- 检查更新 / 公告 ---------------- */

    /**
     * 检查最新版本：只查一次，进行中重复点按直接忽略。
     *
     * 网络与 JSON 解析都在 [Dispatchers.IO]，`UpdateCenter` 保证不抛异常，
     * 这里只负责把结果搬回主线程。
     */
    fun checkUpdate() {
        if (_update.value.checking) return
        _update.update { it.copy(checking = true, error = "") }
        updateJob?.cancel()
        updateJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                UpdateCenter.check(BuildConfig.VERSION_NAME)
            }
            _update.update {
                it.copy(
                    checking = false,
                    checked = true,
                    hasUpdate = result.hasUpdate,
                    latestVersion = result.latestVersion,
                    releaseUrl = result.releaseUrl,
                    apkUrl = result.apkUrl,
                    notes = result.notes,
                    error = result.error,
                )
            }
        }
    }

    /** 启动时拉一次公告；设置页的「刷新」也走这里。 */
    fun refreshNotices() {
        if (_notices.value.loading) return
        _notices.update { it.copy(loading = true, error = "") }
        noticeJob?.cancel()
        noticeJob = scope.launch {
            val result = withContext(Dispatchers.IO) { UpdateCenter.fetchNotices() }
            _notices.update {
                it.copy(
                    loading = false,
                    notices = result.notices,
                    lastReadId = settings.lastNoticeId,
                    error = result.error,
                )
            }
        }
    }

    /** 关掉首屏横幅 / 在设置里标记已读：只记 id，不存公告内容。 */
    fun dismissNotice(id: String) {
        val value = id.trim()
        if (value.isEmpty()) return
        settings.lastNoticeId = value
        _notices.update { it.copy(lastReadId = value) }
    }

    /** 公告页「全部已读」：把最新一条记成已读，按列表位置判定即整页已读。 */
    fun markAllNoticesRead() {
        val newest = _notices.value.notices.firstOrNull()?.id ?: return
        dismissNotice(newest)
    }

    /* ---------------- 小说阅读 ---------------- */

    fun openBook(book: Book) {
        if (book.isComic) {
            openComic(book)
            return
        }
        val generation = ++readerGeneration
        readerLoadJob?.cancel()
        readerPrefetchJob?.cancel()
        _pageTurn.value = PageTurn()
        _reader.value = ReaderUiState(book = book, loading = true)
        readerLoadJob = scope.launch {
            books.touchRead(book.id)
            if (!isReaderCurrent(book, generation)) return@launch
            when {
                book.isSourceBook -> _reader.update { it.copy(loading = false, error = "这本旧书源记录已不支持，请重新导入文件") }
                book.isCloud -> openCloudBook(book, generation)
                else -> openLocalBook(book, generation)
            }
            if (isReaderCurrent(book, generation) && !book.isSourceBook) scheduleMarksSync()
        }
    }

    private fun isReaderCurrent(book: Book, generation: Long): Boolean =
        readerGeneration == generation && _reader.value.book?.id == book.id

    /** 本机书：正文就在 `books/<id>.txt`，断网也能读。 */
    private suspend fun openLocalBook(book: Book, generation: Long) {
        val text = withContext(Dispatchers.IO) { files.readText(book.id) }
        if (!isReaderCurrent(book, generation)) return
        if (text.isNullOrBlank()) {
            _reader.value = ReaderUiState(
                book = book,
                error = "这本书还没下到手机，连接桌面端后可以下载全文",
            )
            return
        }
        // 解析几 MB 正文是纯 CPU 活，放主线程会让打开书卡住几帧
        val parsed = withContext(Dispatchers.Default) { TextParser.parseBook(text) }
        if (!isReaderCurrent(book, generation)) return
        val savedMarks = withContext(Dispatchers.IO) { marks.read(book.id) }
        if (!isReaderCurrent(book, generation)) return
        val entry = progressMap[book.id]
        val index = (entry?.paraIndex ?: 0).coerceIn(0, (parsed.paragraphs.size - 1).coerceAtLeast(0))
        val chapterIndex = TextParser.chapterIndexForPara(parsed.chapters, index)
        _reader.value = ReaderUiState(
            book = book,
            paragraphs = parsed.paragraphs,
            chapters = parsed.chapters,
            chapterIndex = chapterIndex,
            chapterTitle = parsed.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
            paraIndex = index,
            percent = percentOf(index, parsed.paragraphs.size, 0, 0),
            offline = true,
            marks = savedMarks,
            charPrefix = prefixOf(parsed.paragraphs),
        )
        // 打开不等于在读：这里不写进度。否则一开书就打上「现在」的时间戳，
        // 会把桌面端更新的阅读位置直接盖掉 —— 只有真的滚动 / 翻页才回写。
    }

    /** 云端书：先取目录，再按章取正文（正文只进内存）。 */
    private suspend fun openCloudBook(book: Book, generation: Long) {
        if (!isReaderCurrent(book, generation)) return
        if (!_shelf.value.online) {
            _reader.value = ReaderUiState(
                book = book,
                error = "云端书需要连接桌面端才能阅读",
            )
            return
        }
        val toc = try {
            Result.success(withContext(Dispatchers.IO) { cloud.toc(book.id) })
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            Result.failure(err)
        }
        if (!isReaderCurrent(book, generation)) return
        val chapters = toc.getOrNull()?.chapters.orEmpty()
        if (chapters.isEmpty()) {
            val reason = toc.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            _reader.value = ReaderUiState(
                book = book,
                error = reason ?: "拿不到目录，确认桌面端已打开",
            )
            return
        }
        val entry = progressMap[book.id]
        val target = entry?.chapter ?: chapters.first().index
        val position = chapters.indexOfFirst { it.index == target }.coerceAtLeast(0)
        _reader.update { it.copy(toc = chapters) }
        readCloudChapter(book, chapters, position, entry, generation, save = false)
    }

    private suspend fun readCloudChapter(
        book: Book,
        toc: List<TocChapter>,
        position: Int,
        entry: ProgressEntry?,
        generation: Long,
        /** 打开书时只恢复位置、不写进度；翻章才回写。 */
        save: Boolean = true,
    ) {
        if (!isReaderCurrent(book, generation)) return
        val safePosition = position.coerceIn(0, toc.size - 1)
        val chapterNo = toc[safePosition].index
        val loaded = try {
            Result.success(withContext(Dispatchers.IO) { cloud.chapter(book.id, chapterNo) })
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            Result.failure(err)
        }
        if (!isReaderCurrent(book, generation)) return
        val text = loaded.getOrNull()?.text
        if (text.isNullOrBlank()) {
            val reason = loaded.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
            _reader.update {
                it.copy(loading = false, error = reason ?: "连接已断开 · 重试")
            }
            return
        }
        val parsed = withContext(Dispatchers.Default) { TextParser.parseBook(text) }
        if (!isReaderCurrent(book, generation)) return
        val savedMarks = withContext(Dispatchers.IO) { marks.read(book.id) }
        if (!isReaderCurrent(book, generation)) return
        val resume = if (entry != null && entry.chapter == chapterNo) (entry.paraIndex ?: 0) else 0
        val paraIndex = resume.coerceIn(0, (parsed.paragraphs.size - 1).coerceAtLeast(0))
        _reader.update {
            it.copy(
                loading = false,
                error = null,
                paragraphs = parsed.paragraphs,
                chapters = parsed.chapters,
                toc = toc,
                chapterIndex = safePosition,
                chapterTitle = toc[safePosition].title,
                paraIndex = paraIndex,
                percent = percentOf(paraIndex, parsed.paragraphs.size, safePosition, toc.size),
                offline = loaded.getOrNull()?.fromCache == true,
                marks = savedMarks,
                charPrefix = prefixOf(parsed.paragraphs),
            )
        }
        if (save && isReaderCurrent(book, generation)) {
            recordProgress(book, buildEntry(book, paraIndex, safePosition, parsed.chapters, chapterNo))
        }
        if (isReaderCurrent(book, generation)) prefetchNextChapter(book, toc, safePosition)
    }

    /**
     * 翻章失败后的「重试」。
     *
     * 失败时 `readCloudChapter` 只写 `error`，已经读到的 `paragraphs` 原封不动留着，
     * 所以这里重试不会把正文清空 —— 用户看到的是「内容还在，底下提示重试」。
     */
    fun retryChapter() {
        val state = _reader.value
        val book = state.book ?: return
        val generation = ++readerGeneration
        readerLoadJob?.cancel()
        _reader.update { it.copy(error = null) }
        readerLoadJob = scope.launch {
            when {
                state.isSourceBook -> _reader.update { it.copy(loading = false, error = "历史书源已不支持") }
                state.isCloud && state.toc.isEmpty() -> {
                    _reader.update { it.copy(loading = true) }
                    openCloudBook(book, generation)
                }
                state.isCloud -> readCloudChapter(book, state.toc, state.chapterIndex, progressMap[book.id], generation)
                state.paragraphs.isEmpty() -> {
                    _reader.update { it.copy(loading = true) }
                    openLocalBook(book, generation)
                }
                // 本机书正文在本地，能显示就不会有 error，兜底什么都不做。
                else -> Unit
            }
        }
    }

    /** 顺手把下一章拉进内存，翻章时不用等。失败一律吞掉。 */
    private fun prefetchNextChapter(book: Book, toc: List<TocChapter>, position: Int) {
        val next = toc.getOrNull(position + 1)?.index ?: return
        readerPrefetchJob?.cancel()
        readerPrefetchJob = scope.launch(Dispatchers.IO) {
            runCatching {
                cloud.prefetch(book.id, listOf(next))
            }
        }
    }

    fun switchChapter(index: Int) {
        val state = _reader.value
        val book = state.book ?: return
        if (index < 0) return
        if (state.isStreamed) {
            if (state.toc.isEmpty() || index >= state.toc.size) return
            if (index == state.chapterIndex && state.paragraphs.isNotEmpty()) return
            val generation = ++readerGeneration
            readerLoadJob?.cancel()
            lockJump()
            _reader.update { it.copy(loading = true, error = null, showToc = false) }
            readerLoadJob = scope.launch {
                try {
                    readCloudChapter(book, state.toc, index, progressMap[book.id], generation)
                } finally {
                    if (isReaderCurrent(book, generation)) unlockJump()
                }
            }
        } else {
            val chapter = state.chapters.getOrNull(index) ?: return
            val paraIndex = chapter.paraIndex.coerceIn(0, (state.paragraphs.size - 1).coerceAtLeast(0))
            // 一次写全：章节、段落、百分比同时到位，不给旧位置上报留空档
            _reader.update {
                it.copy(
                    chapterIndex = index,
                    chapterTitle = chapter.title,
                    paraIndex = paraIndex,
                    percent = percentOf(paraIndex, state.paragraphs.size, index, state.toc.size),
                    showToc = false,
                )
            }
            scrollToParagraph(paraIndex)
            recordProgress(book, buildEntry(book, paraIndex, index, state.chapters, null))
        }
    }

    fun prevChapter() = jumpChapter(-1)

    fun nextChapter() = jumpChapter(1)

    private fun jumpChapter(delta: Int) {
        val state = _reader.value
        val target = state.chapterIndex + delta
        if (target < 0 || target >= state.chapterCount) return
        switchChapter(target)
    }

    /** 拖动进度条。 */
    fun seekToPercent(percent: Double) {
        val state = _reader.value
        val book = state.book ?: return
        val safe = percent.coerceIn(0.0, 100.0)
        if (state.isStreamed) {
            val total = state.toc.size
            if (total <= 0) return
            val position = (safe / 100.0 * total).coerceIn(0.0, (total - 0.0001).coerceAtLeast(0.0))
            val chapter = position.toInt()
            val ratio = position - chapter
            if (chapter == state.chapterIndex) {
                val target = (ratio * (state.paragraphs.size - 1).coerceAtLeast(0)).toInt()
                    .coerceIn(0, (state.paragraphs.size - 1).coerceAtLeast(0))
                updatePosition(target)
            } else {
                val generation = ++readerGeneration
                readerLoadJob?.cancel()
                _reader.update { it.copy(loading = true) }
                readerLoadJob = scope.launch {
                    readCloudChapter(book, state.toc, chapter, null, generation)
                    if (!isReaderCurrent(book, generation)) return@launch
                    val after = _reader.value
                    if (after.chapterIndex != chapter || after.error != null) return@launch
                    val target = (ratio * (after.paragraphs.size - 1).coerceAtLeast(0)).toInt()
                        .coerceIn(0, (after.paragraphs.size - 1).coerceAtLeast(0))
                    updatePosition(target)
                }
            }
        } else {
            val target = (safe / 100.0 * (state.paragraphs.size - 1).coerceAtLeast(0)).toInt()
                .coerceIn(0, (state.paragraphs.size - 1).coerceAtLeast(0))
            updatePosition(target)
        }
    }

    /** 滚动时上报当前段落。 */
    fun updatePosition(paraIndex: Int) {
        // 跳转还没落地：这时上报的是旧布局的位置，收下就会把章节改写回去
        if (jumpLocked) return
        val state = _reader.value
        val book = state.book ?: return
        if (state.paragraphs.isEmpty()) return
        val index = paraIndex.coerceIn(0, state.paragraphs.size - 1)
        val chapterIndex = if (state.isStreamed) {
            state.chapterIndex
        } else {
            TextParser.chapterIndexForPara(state.chapters, index)
        }
        val chapterTitle = if (state.isStreamed) {
            state.chapterTitle
        } else {
            state.chapters.getOrNull(chapterIndex)?.title.orEmpty()
        }
        _reader.update {
            it.copy(
                paraIndex = index,
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                percent = percentOf(index, state.paragraphs.size, chapterIndex, state.toc.size),
            )
        }
        val chapterNo = if (state.isStreamed) state.toc.getOrNull(chapterIndex)?.index else null
        recordProgress(book, buildEntry(book, index, chapterIndex, state.chapters, chapterNo))
    }

    fun toggleToc() {
        _reader.update {
            val open = !it.showToc
            it.copy(
                showToc = open,
                showStyle = false,
                showMarks = false,
                search = if (open) it.search.copy(open = false) else it.search,
            )
        }
    }

    fun toggleStyle() {
        _reader.update {
            val open = !it.showStyle
            it.copy(
                showStyle = open,
                showToc = false,
                showMarks = false,
                search = if (open) it.search.copy(open = false) else it.search,
            )
        }
    }

    fun toggleControls() {
        _reader.update { it.copy(controls = !it.controls) }
    }

    /**
     * 请求翻一页（1 下一页 / -1 上一页）。
     *
     * 翻页是「读下去」的动作，自动滚动还在跑就先停掉 —— 否则手指刚点完下一页，
     * 自动滚动又把页面拖回去，看起来像点击失灵。
     */
    fun requestPageTurn(direction: Int) {
        if (direction == 0) return
        val state = _reader.value
        if (state.book == null || state.paragraphs.isEmpty()) return
        if (state.autoScroll) _reader.update { it.copy(autoScroll = false) }
        _pageTurn.update {
            PageTurn(seq = it.seq + 1, direction = if (direction > 0) 1 else -1)
        }
    }

    /**
     * 音量键翻页（由 Activity 的 `onKeyDown` 转发）。
     *
     * @param repeatCount 长按时的重复计数：0 是首次按下，之后系统会持续发 1、2、3…
     * @return true 表示这次按键已被阅读器消费，不再调音量
     */
    fun onVolumeKey(keyCode: Int, repeatCount: Int = 0): Boolean {
        if (!settings.volumeKeysTurn) return false
        val direction = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> 1
            KeyEvent.KEYCODE_VOLUME_UP -> -1
            else -> return false
        }
        val pdfState = _pdf.value
        if (pdfState.book != null && pdfState.pageCount > 0) {
            if (repeatCount > 0) return true
            val next = (pdfState.page + direction).coerceIn(0, pdfState.pageCount - 1)
            if (next != pdfState.page) savePdfPage(pdfState.book.id, next, pdfState.pageCount)
            return true
        }
        val state = _reader.value
        // 正文还没排好时不抢音量键，否则用户会以为音量失灵
        if (state.book == null || state.paragraphs.isEmpty()) return false
        // 长按只翻一页：重复事件吞掉不翻，否则按住音量键会一路翻到首页/末页
        if (repeatCount > 0) return true
        requestPageTurn(direction)
        return true
    }

    fun scrollToParagraph(paraIndex: Int) {
        // 目标发出去到列表真正滚到位之间，位置上报一律作废
        lockJump()
        _scrollTarget.value = paraIndex
    }

    fun clearScrollTarget() {
        unlockJump()
        _scrollTarget.value = -1
    }

    fun closeReader() {
        val book = _reader.value.book
        readerGeneration++
        readerLoadJob?.cancel()
        readerPrefetchJob?.cancel()
        unlockJump()
        flush()
        searchJob?.cancel()
        cloud.clear()
        _reader.value = ReaderUiState()
        if (book?.isSourceBook != true) {
            scope.launch { runCatching { sync.reportSnapshot() } }
        }
    }

    /* ---------------- 书签 · 划线 · 笔记 ---------------- */

    /** 每段之前的累计字数，长度 = 段落数 + 1（最后一项是全书总字数）。 */
    private fun prefixOf(paragraphs: List<com.folio.reader.core.Paragraph>): IntArray {
        if (paragraphs.isEmpty()) return IntArray(0)
        val prefix = IntArray(paragraphs.size + 1)
        var sum = 0
        for (index in paragraphs.indices) {
            prefix[index] = sum
            sum += paragraphs[index].text.length
        }
        prefix[paragraphs.size] = sum
        return prefix
    }

    /** 当前段落所属章节标题（本机书按段落号反查，云端书就是当前章）。 */
    private fun chapterTitleOf(state: ReaderUiState, paraIndex: Int): String {
        if (state.isStreamed) return state.chapterTitle
        val index = TextParser.chapterIndexForPara(state.chapters, paraIndex)
        return state.chapters.getOrNull(index)?.title.orEmpty()
    }

    fun toggleMarks() {
        _reader.update {
            val open = !it.showMarks
            it.copy(
                showMarks = open,
                showToc = false,
                showStyle = false,
                search = if (open) it.search.copy(open = false) else it.search,
            )
        }
    }

    /** 在指定段落上加 / 取消书签（默认当前段落）。 */
    fun toggleBookmark(paraIndex: Int = _reader.value.paraIndex) {
        val state = _reader.value
        val book = state.book ?: return
        if (state.paragraphs.isEmpty()) return
        val index = paraIndex.coerceIn(0, state.paragraphs.size - 1)
        val existing = state.marks.firstOrNull { it.paraIndex == index && it.isBookmark }
        if (existing != null) {
            removeMark(existing.id)
            return
        }
        val mark = ReaderMark.create(
            bookId = book.id,
            paraIndex = index,
            chapterTitle = chapterTitleOf(state, index),
            excerpt = state.paragraphs[index].text,
            kind = ReaderMark.KIND_BOOKMARK,
            chapterIndex = state.chapterIndex,
            chapterNo = if (state.isStreamed) state.toc.getOrNull(state.chapterIndex)?.index ?: -1 else -1,
        )
        commitMark(mark)
    }

    /** 划线（同段落重复划 = 取消）。 */
    fun toggleHighlight(paraIndex: Int = _reader.value.paraIndex) {
        val state = _reader.value
        val book = state.book ?: return
        if (state.paragraphs.isEmpty()) return
        val index = paraIndex.coerceIn(0, state.paragraphs.size - 1)
        val existing = state.marks.firstOrNull {
            it.paraIndex == index && it.kind == ReaderMark.KIND_HIGHLIGHT
        }
        if (existing != null) {
            removeMark(existing.id)
            return
        }
        val mark = ReaderMark.create(
            bookId = book.id,
            paraIndex = index,
            chapterTitle = chapterTitleOf(state, index),
            excerpt = state.paragraphs[index].text,
            kind = ReaderMark.KIND_HIGHLIGHT,
            chapterIndex = state.chapterIndex,
            chapterNo = if (state.isStreamed) state.toc.getOrNull(state.chapterIndex)?.index ?: -1 else -1,
        )
        commitMark(mark)
    }

    private fun commitMark(mark: ReaderMark) {
        scope.launch {
            val list = withContext(Dispatchers.IO) { marks.put(mark) }
            _reader.update { it.copy(marks = list) }
            scheduleMarksSync()
        }
    }

    fun removeMark(id: String) {
        val book = _reader.value.book ?: return
        scope.launch {
            val list = withContext(Dispatchers.IO) { marks.remove(book.id, id) }
            _reader.update { it.copy(marks = list) }
            scheduleMarksSync()
        }
    }

    /** 给某条痕迹写 / 改笔记；写空即退回纯书签。 */
    fun updateMarkNote(id: String, note: String) {
        val book = _reader.value.book ?: return
        scope.launch {
            val list = withContext(Dispatchers.IO) { marks.updateNote(book.id, id, note) }
            _reader.update { it.copy(marks = list) }
            scheduleMarksSync()
        }
    }

    /**
     * 改动痕迹后延迟推一次。
     *
     * 连续划几段不应该发几次请求；1.2 秒足够把一次阅读动作收拢成一次同步。
     * 失败完全静默：痕迹已经在本机落盘，下次打开书 / 回前台还会再试。
     */
    private fun scheduleMarksSync() {
        if (!settings.hasServer || _reader.value.book?.isSourceBook == true) return
        marksSyncJob?.cancel()
        marksSyncJob = scope.launch {
            delay(1200)
            val outcome = withContext(Dispatchers.IO) { marksSync.sync() }
            if (outcome.changed) refreshOpenMarks()
        }
    }

    /** 同步拉回后把当前打开的书刷新一遍，不用退出重进。 */
    private suspend fun refreshOpenMarks() {
        val book = _reader.value.book ?: return
        val list = withContext(Dispatchers.IO) { marks.read(book.id) }
        if (_reader.value.book?.id == book.id) _reader.update { it.copy(marks = list) }
    }

    /**
     * 同步取回更新的进度后，把正在读的这本书也挪过去。
     *
     * 不挪的话阅读器还停在旧位置：它下一次重新测量或翻页就拿着旧位置写进度，
     * 再盖上「现在」的时间戳，把刚取回来的桌面端进度又冲掉——用户看到的就是
     * 「电脑上明明读得更远，同步过去却退回手机的位置」。
     *
     * 只处理本机书：云端书的段落号是当前章窗口内的相对值，跨章要重新取正文，
     * 留到下次打开时自然落地。
     */
    private fun applySyncedProgress(ids: Set<String>) {
        if (ids.isEmpty()) return
        val state = _reader.value
        val book = state.book ?: return
        if (state.isStreamed || state.loading || book.id !in ids) return
        val entry = progressMap[book.id] ?: return
        val total = state.paragraphs.size
        if (total == 0) return
        val target = (entry.paraIndex ?: return).coerceIn(0, total - 1)
        if (target == state.paraIndex) return
        val chapterIndex = TextParser.chapterIndexForPara(state.chapters, target)
        _reader.update {
            it.copy(
                paraIndex = target,
                chapterIndex = chapterIndex,
                chapterTitle = state.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
                percent = entry.percent ?: percentOf(target, total, 0, 0),
            )
        }
        scrollToParagraph(target)
    }

    /** 跳到某条痕迹所在段落；云端书跨章时先把目标章拉下来。 */
    fun jumpToMark(mark: ReaderMark) {
        val state = _reader.value
        val book = state.book ?: return
        _reader.update { it.copy(showMarks = false, showToc = false) }
        if (state.isStreamed) {
            val position = state.toc.indexOfFirst { it.index == mark.chapterNo }
            if (position >= 0 && position != state.chapterIndex) {
                val generation = ++readerGeneration
                readerLoadJob?.cancel()
                _reader.update { it.copy(loading = true, error = null) }
                readerLoadJob = scope.launch {
                    val target = ProgressEntry(
                        id = book.id,
                        paraIndex = mark.paraIndex,
                        chapter = mark.chapterNo,
                        chapterIndex = mark.chapterNo,
                        chapterTitle = mark.chapterTitle,
                        windowBase = mark.chapterNo,
                        percent = state.percent,
                        updatedAt = System.currentTimeMillis(),
                    )
                    readCloudChapter(book, state.toc, position, target, generation)
                }
                return
            }
        }
        // 先改状态再上锁发滚动目标：上锁后 updatePosition 会被忽略
        updatePosition(mark.paraIndex)
        scrollToParagraph(mark.paraIndex)
    }

    /* ---------------- 全书搜索 ---------------- */

    fun toggleSearch() {
        val state = _reader.value
        if (state.search.open) {
            closeSearch()
        } else {
            _reader.update {
                it.copy(
                    search = it.search.copy(open = true),
                    showToc = false,
                    showStyle = false,
                    showMarks = false,
                )
            }
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        _reader.update { it.copy(search = SearchUiState()) }
    }

    fun updateSearchQuery(query: String) {
        _reader.update {
            it.copy(search = it.search.copy(query = query, running = query.isNotBlank(), cursor = -1))
        }
        searchJob?.cancel()
        if (query.isBlank()) {
            _reader.update { it.copy(search = it.search.copy(hits = emptyList(), running = false)) }
            return
        }
        searchJob = scope.launch {
            delay(260)
            val state = _reader.value
            val hits = withContext(Dispatchers.Default) {
                TextSearch.search(state.paragraphs, state.chapters, query)
            }
            _reader.update {
                if (it.search.query == query) {
                    it.copy(search = it.search.copy(hits = hits, running = false))
                } else {
                    it
                }
            }
        }
    }

    fun jumpToSearchHit(hit: SearchHit) {
        val state = _reader.value
        val cursor = state.search.hits.indexOf(hit)
        _reader.update {
            it.copy(
                search = it.search.copy(cursor = cursor),
                showToc = false,
                showMarks = false,
            )
        }
        updatePosition(hit.paraIndex)
        scrollToParagraph(hit.paraIndex)
    }

    /** 命中列表里上一条 / 下一条。 */
    fun stepSearchHit(delta: Int) {
        val state = _reader.value
        val hits = state.search.hits
        if (hits.isEmpty()) return
        val next = if (state.search.cursor < 0) {
            if (delta > 0) 0 else hits.lastIndex
        } else {
            (state.search.cursor + delta).coerceIn(0, hits.lastIndex)
        }
        jumpToSearchHit(hits[next])
    }

    /* ---------------- 自动滚动 ---------------- */

    fun toggleAutoScroll() {
        val state = _reader.value
        if (state.paragraphs.isEmpty()) return
        _reader.update { it.copy(autoScroll = !it.autoScroll, controls = false) }
    }

    fun stopAutoScroll() {
        if (_reader.value.autoScroll) {
            // 走到书末自动停下时把控件叫回来，否则读者会面对一个没有任何出口的页面。
            _reader.update { it.copy(autoScroll = false, controls = true) }
        }
    }

    private fun percentOf(paraIndex: Int, paraCount: Int, chapterIndex: Int, tocTotal: Int): Double {
        val inner = if (paraCount <= 0) 0.0 else paraIndex.toDouble() / paraCount
        return if (tocTotal > 0) {
            ((chapterIndex + inner) / tocTotal * 100.0).coerceIn(0.0, 100.0)
        } else {
            (inner * 100.0).coerceIn(0.0, 100.0)
        }
    }

    private fun buildEntry(
        book: Book,
        paraIndex: Int,
        chapterIndex: Int,
        chapters: List<com.folio.reader.core.Chapter>,
        chapterNo: Int? = null,
    ): ProgressEntry {
        val state = _reader.value
        val streamed = book.isCloud || book.isSourceBook
        val title = if (streamed) {
            state.chapterTitle
        } else {
            chapters.getOrNull(chapterIndex)?.title.orEmpty()
        }
        val cloudChapter = chapterNo ?: chapterIndex
        return ProgressEntry(
            id = book.id,
            paraIndex = paraIndex,
            chapter = if (streamed) cloudChapter else null,
            chapterIndex = if (streamed) cloudChapter else null,
            chapterTitle = title,
            windowBase = if (streamed) cloudChapter else null,
            percent = state.percent,
            updatedAt = System.currentTimeMillis(),
        )
    }

    /* ---------------- 漫画阅读 ---------------- */

    fun openComic(book: Book) {
        val generation = ++comicGeneration
        comicLoadJob?.cancel()
        cloud.clear()
        prefetchedChapters.clear()
        _comic.value = ComicUiState(
            book = book,
            loading = true,
            direction = settings.comicDirection,
        )
        comicLoadJob = scope.launch {
            books.touchRead(book.id)
            if (!isComicCurrent(book, generation)) return@launch
            when {
                book.isSourceBook -> _comic.update { it.copy(loading = false, error = "历史书源已不支持") }
                book.isCloud -> {
                    if (!_shelf.value.online) {
                        _comic.update { it.copy(loading = false, error = "云端书需要连接桌面端才能阅读") }
                        return@launch
                    }
                    val toc = try {
                        Result.success(withContext(Dispatchers.IO) { cloud.toc(book.id) })
                    } catch (err: CancellationException) {
                        throw err
                    } catch (err: Exception) {
                        Result.failure(err)
                    }
                    if (!isComicCurrent(book, generation)) return@launch
                    val chapters = toc.getOrNull()?.chapters.orEmpty()
                    if (chapters.isEmpty()) {
                        val reason = toc.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                        _comic.update {
                            it.copy(loading = false, error = reason ?: "拿不到话列表，确认桌面端已打开")
                        }
                        return@launch
                    }
                    val entry = progressMap[book.id]
                    val target = entry?.chapter ?: chapters.first().index
                    val position = chapters.indexOfFirst { it.index == target }.coerceAtLeast(0)
                    // 本机页号只有在不比同步进度旧时才可信：桌面端读得更远时要从第 0 页进新话
                    val localPageFresh = book.comicPage != null && book.comicPageAt >= (entry?.updatedAt ?: 0L)
                    loadComicChapter(book, chapters, position, if (localPageFresh) book.comicPage ?: 0 else 0, generation)
                }
                else -> openLocalComic(book, generation)
            }
        }
    }

    private fun isComicCurrent(book: Book, generation: Long): Boolean =
        comicGeneration == generation && _comic.value.book?.id == book.id

    /** 本地漫画：整本压缩包按页读，固定一话（chapter 0）。 */
    private suspend fun openLocalComic(book: Book, generation: Long) {
        val total = withContext(Dispatchers.IO) { localComics.pageCount(book.id) }
        if (!isComicCurrent(book, generation)) return
        if (total == null) {
            _comic.update {
                it.copy(loading = false, error = "这本漫画还没同步到手机，连接桌面端后重试")
            }
            return
        }
        if (total <= 0) {
            _comic.update { it.copy(loading = false, error = "漫画文件里没有可读的图片") }
            return
        }
        val entry = progressMap[book.id]
        // 桌面端只同步到百分比：没有本机页号时按百分比换算，续读位置才对得上。
        // 百分比是 0 基（第 1 页 0%），四舍五入回来正好是原页号。
        val fromProgress = comicPageFromPercent(entry?.percent ?: 0.0, total)
        // 本机页号过期（桌面端读得更远）时以同步进度为准，否则手机永远停在旧页并把它推回去
        val localPageFresh = book.comicPage != null && book.comicPageAt >= (entry?.updatedAt ?: 0L)
        val page = (if (localPageFresh) book.comicPage ?: fromProgress else fromProgress)
            .coerceIn(0, total - 1)
        val toc = listOf(TocChapter(index = 0, title = "全一话"))
        _comic.update {
            it.copy(
                book = book,
                toc = toc,
                chapterIndex = 0,
                chapterNo = 0,
                chapterTitle = toc[0].title,
                total = total,
                page = page,
                loading = false,
                error = null,
            )
        }
        if (isComicCurrent(book, generation)) {
            recordComicProgress(book, toc, 0, 0, page, total, immediate = true)
        }
    }

    private suspend fun loadComicChapter(
        book: Book,
        toc: List<TocChapter>,
        position: Int,
        startPage: Int,
        generation: Long,
    ) {
        if (!isComicCurrent(book, generation)) return
        val safePosition = position.coerceIn(0, toc.size - 1)
        val chapterNo = toc[safePosition].index
        val pages = try {
            Result.success(withContext(Dispatchers.IO) { connection.client().comicPages(book.id, chapterNo) })
        } catch (err: CancellationException) {
            throw err
        } catch (err: Exception) {
            Result.failure(err)
        }
        if (!isComicCurrent(book, generation)) return
        val total = pages.getOrNull()?.total ?: 0
        if (total <= 0) {
            val reason = pages.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                ?: "这一话没有图片"
            _comic.update {
                it.copy(loading = false, error = reason)
            }
            return
        }
        val page = startPage.coerceIn(0, total - 1)
        _comic.update {
            it.copy(
                book = book,
                toc = toc,
                chapterIndex = safePosition,
                chapterNo = chapterNo,
                chapterTitle = toc[safePosition].title,
                total = total,
                page = page,
                loading = false,
                error = null,
            )
        }
        if (isComicCurrent(book, generation)) {
            recordComicProgress(book, toc, safePosition, chapterNo, page, total, immediate = true)
            maybePrefetchNextChapter(book, toc, safePosition, page, total)
        }
    }

    /** 当前页变化（滚动或翻页触发）：只记进度与预取，图片由 Coil 按页请求。 */
    fun onComicPageChanged(page: Int) {
        val state = _comic.value
        val book = state.book ?: return
        if (page == state.page || page < 0 || page >= state.total) return
        _comic.update { it.copy(page = page) }
        recordComicProgress(book, state.toc, state.chapterIndex, state.chapterNo, page, state.total, false)
        maybePrefetchNextChapter(book, state.toc, state.chapterIndex, page, state.total)
    }

    fun switchComicChapter(index: Int) {
        val state = _comic.value
        val book = state.book ?: return
        if (index < 0 || index >= state.toc.size) return
        if (index == state.chapterIndex && state.total > 0) return
        val generation = ++comicGeneration
        comicLoadJob?.cancel()
        _comic.update { it.copy(loading = true, error = null) }
        comicLoadJob = scope.launch {
            loadComicChapter(book, state.toc, index, 0, generation)
        }
    }

    fun prevComicChapter() {
        val state = _comic.value
        if (!state.hasPrevChapter) return
        switchComicChapter(state.chapterIndex - 1)
    }

    fun nextComicChapter() {
        val state = _comic.value
        if (!state.hasNextChapter) return
        switchComicChapter(state.chapterIndex + 1)
    }

    fun toggleComicControls() {
        _comic.update { it.copy(controls = !it.controls) }
    }

    /** 话选择抽屉的显隐。 */
    fun toggleComicToc() {
        _comic.update { it.copy(showToc = !it.showToc) }
    }

    /**
     * 重试整话：`ComicReaderScreen` 的「重试」按钮走这里。
     *
     * 不整份重来（重来会把用户翻到的位置打回第一页）。
     */
    fun reloadComic() {
        val state = _comic.value
        val book = state.book ?: return
        if (state.toc.isEmpty()) {
            openComic(book)
            return
        }
        val generation = ++comicGeneration
        comicLoadJob?.cancel()
        _comic.update { it.copy(loading = true, error = null) }
        comicLoadJob = scope.launch {
            loadComicChapter(book, state.toc, state.chapterIndex, state.page, generation)
        }
    }

    /** 读到本话 80% 就预取下一话的页清单与前两张。 */
    private fun maybePrefetchNextChapter(
        book: Book,
        toc: List<TocChapter>,
        position: Int,
        page: Int,
        total: Int,
    ) {
        if (total <= 0) return
        if ((page + 1).toFloat() / total < 0.8f) return
        val next = toc.getOrNull(position + 1) ?: return
        val stamp = "${book.id}#${next.index}"
        if (!prefetchedChapters.add(stamp)) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                run {
                    val pages = connection.client().comicPages(book.id, next.index)
                    repeat(minOf(2, pages.total)) { index ->
                        coil.enqueue(
                            ImageRequest.Builder(app)
                                .data(ComicPage.of(book.id, next.index, index))
                                .build(),
                        )
                    }
                }
            }
        }
    }

    /**
     * 漫画进度：对齐到「话」级。
     *
     * `chapter` / `windowBase` / `paraIndex` 都写话序号（与桌面端口径一致），
     * `percent` 由 [comicPercent] 算（话位置 + 话内页比例）；话内页号只落本机
     * （`LocalBook.comicPage`），不进 `ProgressEntry`，因此不会污染桌面端。
     */
    private fun recordComicProgress(
        book: Book,
        toc: List<TocChapter>,
        position: Int,
        chapterNo: Int,
        page: Int,
        total: Int,
        immediate: Boolean,
    ) {
        val percent = comicPercent(
            chapterIndex = position,
            pageIndex = page,
            pageCount = total,
            chapterCount = toc.size,
        )
        val title = toc.getOrNull(position)?.title.orEmpty()
        val entry = ProgressEntry(
            id = book.id,
            paraIndex = chapterNo,
            chapter = chapterNo,
            chapterIndex = chapterNo,
            chapterTitle = title,
            windowBase = chapterNo,
            percent = percent,
            updatedAt = System.currentTimeMillis(),
        )
        // 页号只体现在 percent 里，漫画必须带上它判重，否则同话内翻页不落盘
        if (ProgressMerger.samePlace(progressMap[book.id], entry, includePercent = true)) return
        progressMap[book.id] = entry
        _shelf.update { it.copy(progress = progressMap.toMap()) }
        comicProgressJob?.cancel()
        comicProgressJob = scope.launch {
            if (!immediate) delay(700)
            progressStore.write(progressMap)
            if (!book.isSourceBook) withContext(Dispatchers.IO) { progressSync.push(book, entry) }
        }
    }

    /** 关掉漫画阅读器：把话内页号落到本地，释放图片内存。 */
    fun closeComic() {
        comicGeneration++
        comicLoadJob?.cancel()
        val state = _comic.value
        val book = state.book
        if (book != null) {
            val current = books.findById(book.id)
            if (current != null) {
                // 记下时间戳：下次打开要与同步来的进度比新旧，不能无脑信本机页号
                books.upsert(
                    current.copy(comicPage = state.page, comicPageAt = System.currentTimeMillis())
                )
            }
        }
        flush()
        coil.memoryCache?.clear()
        cloud.clear()
        _comic.value = ComicUiState(direction = settings.comicDirection)
    }

    /* ---------------- EPUB ---------------- */

    /**
     * 打开 EPUB：先找回上次位置，再让 Readium 解析。
     *
     * 解析放在 IO 线程（`EpubLibrary.open` 内部切），页面只显示加载态与失败原因。
     */
    fun openEpub(book: Book) {
        val local = books.findById(book.id)
        if (local == null || !local.isEpub) {
            _epub.value = EpubUiState(book = book, error = "这本书没有落盘的 EPUB 文件，请重新导入")
            return
        }
        val saved = runCatching { container.epubProgress.load(book.id) }.getOrNull()
        val synced = progressMap[book.id]
        // 桌面端可能读得更远：同步进度比本机位置新时，按全书百分比落位
        val syncedFraction = if (synced != null && synced.updatedAt > (saved?.updatedAt ?: 0L)) {
            epubFraction(synced.percent)
        } else {
            0.0
        }
        _epub.value = EpubUiState(
            book = book,
            loading = true,
            initialFraction = syncedFraction.takeIf { it > 0.0 },
        )
        scope.launch {
            container.epubLibrary.open(local).fold(
                onSuccess = { _epub.update { it.copy(loading = false) } },
                onFailure = { err ->
                    _epub.update { it.copy(loading = false, error = err.message ?: "打不开这本 EPUB") }
                },
            )
        }
    }

    /**
     * 记录 EPUB 位置：本机 locator 落盘，同时按全书百分比写一条同步进度。
     *
     * 双端读的是同一本 EPUB（同一个 id），百分比是唯一能互通的锚点：
     * 桌面端写 `percent`，手机下次打开按它落位，反向同理。
     */
    fun saveEpubLocator(bookId: String, locator: Locator) {
        scope.launch(Dispatchers.IO) { runCatching { container.epubProgress.save(bookId, locator) } }
        val book = books.findById(bookId) ?: return
        val percent = epubPercent(locator.locations.totalProgression, locator.locations.progression) ?: return
        // EPUB 没有段落号，位置只体现在 percent 里，判重要带上它
        recordProgress(
            book,
            ProgressEntry(
                id = bookId,
                chapterTitle = locator.title,
                percent = percent,
                updatedAt = System.currentTimeMillis(),
            ),
            includePercent = true,
        )
    }

    /** 离开 EPUB 阅读页：释放 Readium 的 Publication（文件句柄与已解析资源）。 */
    fun closeEpub() {
        _epub.value.book?.let { container.epubLibrary.close(it.id) }
        _epub.value = EpubUiState()
    }

    fun openPdf(book: Book) {
        val file = files.fileForBook(book.id, "pdf")
        if (!file.isFile) {
            _pdf.value = PdfUiState(book = book, error = "这本书还没下到手机，连接桌面端后可以下载全文")
            return
        }
        _pdf.value = PdfUiState(book = book, loading = true, filePath = file.absolutePath)
        scope.launch {
            books.touchRead(book.id)
            val count = withContext(Dispatchers.IO) { pdfPageCount(file) }
            if (count <= 0) {
                _pdf.value = PdfUiState(book = book, error = "打不开这本 PDF")
                return@launch
            }
            val saved = progressMap[book.id]
            val page = when {
                saved?.paraIndex != null -> saved.paraIndex.coerceIn(0, count - 1)
                saved?.percent != null && count > 1 ->
                    ((saved.safePercent / 100.0) * (count - 1)).toInt().coerceIn(0, count - 1)
                else -> 0
            }
            _pdf.value = PdfUiState(
                book = book,
                filePath = file.absolutePath,
                page = page,
                pageCount = count,
            )
        }
    }

    fun savePdfPage(bookId: String, page: Int, pageCount: Int) {
        val book = books.findById(bookId) ?: return
        val safePage = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val percent = when {
            pageCount <= 0 -> 0.0
            pageCount == 1 -> 100.0
            else -> (safePage.toDouble() / (pageCount - 1)) * 100.0
        }
        _pdf.update { if (it.book?.id == bookId) it.copy(page = safePage, pageCount = pageCount) else it }
        recordProgress(
            book,
            ProgressEntry(
                id = bookId,
                paraIndex = safePage,
                percent = percent,
                updatedAt = System.currentTimeMillis(),
            ),
            includePercent = true,
        )
    }

    fun closePdf() {
        _pdf.value = PdfUiState()
    }

    private fun pdfPageCount(file: java.io.File): Int = runCatching {
        android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            android.graphics.pdf.PdfRenderer(pfd).use { it.pageCount }
        }
    }.getOrDefault(0)

    /* ---------------- 进度落盘与回写 ---------------- */

    private fun recordProgress(book: Book, entry: ProgressEntry, includePercent: Boolean = false) {
        // 位置没动就不写。打开书时的还原滚动、重新测量都会走到这里，
        // 每次都盖一个「现在」会把桌面端更新的位置冲掉；只有真的翻过去才回写。
        if (ProgressMerger.samePlace(progressMap[book.id], entry, includePercent)) return
        progressMap[book.id] = entry
        _shelf.update { it.copy(progress = progressMap.toMap()) }
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(600)
            progressStore.write(progressMap)
        }
        if (book.isSourceBook) return
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(1500)
            val ok = withContext(Dispatchers.IO) { progressSync.push(book, entry) }
            if (ok) {
                _shelf.update { it.copy(connection = ConnectionState.CONNECTED) }
            } else {
                _shelf.update {
                    it.copy(message = "进度先存在手机里，连上桌面端会自动补同步")
                }
            }
        }
    }

    /** 立刻把进度写盘并尝试补写。 */
    fun flush() {
        persistJob?.cancel()
        progressStore.write(progressMap)
        val dirty = progressStore.readPending()
        if (dirty.isEmpty()) return
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { progressSync.flushPending() }
            if (outcome.ok) {
                _shelf.update { it.copy(message = "进度已同步到桌面端") }
            }
        }
    }

    /* ---------------- 书架动作 ---------------- */

    fun setFilter(filter: String) {
        _shelf.update { it.copy(filter = filter) }
    }

    fun setQuery(query: String) {
        _shelf.update { it.copy(query = query) }
    }

    /**
     * 换书架排序。写盘后立刻回填，下拉刷新 / 重启都保持同一个顺序。
     */
    fun setShelfSort(sort: String) {
        if (sort == _shelf.value.sort) return
        settings.shelfSort = sort
        _shelf.update { it.copy(sort = sort) }
    }

    /** 把一本桌面端的书整本下到手机（之后断网也能读）。 */
    fun downloadOffline(book: Book) {
        if (book.isSourceBook) {
            _shelf.update { it.copy(message = "书源书按需联网阅读，正文不落盘") }
            return
        }
        if (book.isCloud) {
            _shelf.update { it.copy(message = "云端书需要连接桌面端才能阅读") }
            return
        }
        if (book.hasLocalFile) {
            _shelf.update { it.copy(message = "《${book.title}》已经在本机了") }
            return
        }
        scope.launch {
            _shelf.update { it.copy(message = "正在下载《${book.title}》…") }
            val outcome = sync.pullBook(book.remoteId ?: book.id)
            _shelf.update { it.copy(message = outcome.message) }
            reloadLocal()
        }
    }

    /**
     * 删除本机副本（本机书的长按菜单）。
     *
     * 正文与条目一起删，否则 `books/` 里会留下没人引用的孤儿文件。
     */
    fun deleteLocalCopy(book: Book) {
        removeEntry(book, message = "已删除《${book.title}》的本机副本")
    }

    /**
     * 从手机书架移除（桌面端书的长按菜单）。
     *
     * 桌面端那份不动：下次同步会重新出现，这是预期行为（手机只是「不看了」）。
     * 如果这本已经下到手机，正文也一并删掉。
     */
    fun removeFromShelf(book: Book) {
        removeEntry(book, message = "已从手机书架移除《${book.title}》")
    }

    private fun removeEntry(book: Book, message: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                files.delete(book.id)
                books.remove(book.id)
                syncState.remove(book.id)
                progressStore.remove(book.id)
                cloud.clear(book.id)
            }
            _shelf.update { it.copy(message = message) }
            reloadLocal()
        }
    }

    /* ---------------- 导入 ---------------- */

    /**
     * 导入多个文件（SAF 多选）。
     *
     * 逐个导入是为了给出「2/5」这种进度：一本 20MB 的 txt 在低端机上要几百毫秒，
     * 选十本时如果什么都不显示，用户会以为没反应。
     */
    fun importDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            _shelf.update {
                it.copy(importing = true, importLabel = "正在导入 0/${uris.size}…", message = null)
            }
            var importedId: String? = null
            var importedTitle = ""
            var duplicateTitle = ""
            var failedReason = ""
            var importedCount = 0
            var duplicateCount = 0
            var failedCount = 0

            uris.forEachIndexed { index, uri ->
                _shelf.update { it.copy(importLabel = "正在导入 ${index + 1}/${uris.size}…") }
                when (val outcome = withContext(Dispatchers.IO) { importOne(uri) }) {
                    is BookImporter.Outcome.Imported -> {
                        importedCount += 1
                        importedId = outcome.book.id
                        importedTitle = outcome.book.title
                    }
                    is BookImporter.Outcome.Duplicate -> {
                        duplicateCount += 1
                        duplicateTitle = books.findById(outcome.existingId)?.title.orEmpty()
                    }
                    is BookImporter.Outcome.Failed -> {
                        failedCount += 1
                        if (failedReason.isBlank()) failedReason = outcome.reason
                    }
                }
            }

            val message = when {
                uris.size == 1 && importedCount == 1 -> "《$importedTitle》已加入书架"
                uris.size == 1 && duplicateCount == 1 -> "《${duplicateTitle.ifBlank { "这本书" }}》已在书架里"
                uris.size == 1 && failedCount == 1 -> failedReason
                failedCount > 0 && importedCount > 0 ->
                    "导入 $importedCount 本，$failedCount 本失败：$failedReason"
                failedCount > 0 -> "导入失败：$failedReason"
                duplicateCount > 0 && importedCount == 0 -> "这些书已经在书架里了"
                else -> "已导入 $importedCount 本"
            }
            _shelf.update {
                it.copy(
                    importing = false,
                    importLabel = "",
                    message = message,
                    highlightId = importedId,
                )
            }
            loadSettingsState()
            reloadLocal()
        }
    }

    private fun importOne(uri: Uri): BookImporter.Outcome {
        val name = displayNameOf(uri)
        // 不要先 readBytes：那会把 1GB 文件整块读进内存再判上限。交给 importStream 按格式限额
        // （txt 30MB / CBZ 100MB / EPUB 200MB），读超上限立刻停下。
        val stream = runCatching { app.contentResolver.openInputStream(uri) }.getOrNull()
            ?: return BookImporter.Outcome.Failed("读不到这个文件")
        return importer.importStream(name, stream)
    }

    private fun displayNameOf(uri: Uri): String {
        val fromProvider = runCatching {
            app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "未命名.txt"
    }

    /* ---------------- 设置 ---------------- */

    fun loadSettingsState() {
        _settings.update {
            it.copy(
                serverUrl = settings.serverUrl,
                token = settings.token,
                fontSizeSp = settings.fontSizeSp,
                lineHeight = settings.lineHeight,
                letterSpacingEm = settings.letterSpacingEm,
                paragraphSpacing = settings.paragraphSpacing,
                firstLineIndent = settings.firstLineIndent,
                autoScrollSpeed = settings.autoScrollSpeed,
                keepScreenOn = settings.keepScreenOn,
                tapToTurn = settings.tapToTurn,
                volumeKeysTurn = settings.volumeKeysTurn,
                fontFamily = settings.fontFamily,
                userFontId = settings.userFontId,
                themePreset = settings.themePreset,
                pagePadding = settings.pagePadding,
                readingMode = settings.readingMode,
                comicDirection = settings.comicDirection,
                accent = settings.accent.toLong() and 0xFFFFFFFFL,
                paper = settings.paper.toLong() and 0xFFFFFFFFL,
                ink = settings.ink.toLong() and 0xFFFFFFFFL,
                autoSync = settings.autoSync,
                autoTransferUnder20MB = settings.autoTransferUnder20MB,
                wifiOnly = settings.wifiOnly,
                hideRemoteWhenOffline = settings.hideRemoteWhenOffline,
                connection = connection.cachedHealth().state,
                connectionDetail = connection.cachedHealth().detail,
                serverVersion = connection.cachedHealth().serverVersion,
                lastSyncAt = syncState.lastSyncAt(),
                conflictCount = _shelf.value.conflictCount,
                memoryBytes = cloud.cacheBytes + (coil.memoryCache?.size ?: 0L),
            )
        }
        refreshStorageStats()
    }

    /**
     * 书库与 cache 的真实占用：两棵目录树的递归统计。
     *
     * 书架几百本、缓存过万张图时 `walkTopDown` + `length()` 会阻塞主线程，
     * 表现是设置页打开时掉帧、首屏慢一拍。这里整体挪到 IO，算完再回填；
     * 同一时刻只保留最后一次统计，避免连续操作把扫描排成队列。
     */
    private fun refreshStorageStats() {
        storageStatsJob?.cancel()
        storageStatsJob = scope.launch {
            val stats = withContext(Dispatchers.IO) {
                val local = files.root().walkTopDown().filter { it.isFile }.sumOf { it.length() }
                // 直接读 cacheDir 实际占用，而不是写死 0
                local to JsonIo.sizeOf(app.cacheDir)
            }
            _settings.update { it.copy(localBytes = stats.first, cacheBytes = stats.second) }
        }
    }

    fun updateServerUrl(value: String) {
        settings.serverUrl = value
        connection.noteConfigChanged()
        // 旧连接还带着旧地址：先断开，测试连接成功后 testConnection 会重新拉起
        connection.channel.stop()
        _settings.update { it.copy(serverUrl = value, connection = connection.cachedHealth().state) }
    }

    fun updateToken(value: String) {
        settings.token = value
        connection.noteConfigChanged()
        connection.channel.stop()
        _settings.update { it.copy(token = value, connection = connection.cachedHealth().state) }
    }

    /* --- 排版：小说 --- */

    fun updateFontSize(value: Float) {
        val size = value.coerceIn(12f, 32f)
        settings.fontSizeSp = size
        _settings.update { it.copy(fontSizeSp = size) }
    }

    fun updateLineHeight(value: Float) {
        settings.lineHeight = value
        _settings.update { it.copy(lineHeight = value) }
    }

    fun updateReadingMode(mode: String) {
        val safe = if (mode == SettingsStore.MODE_PAGED) SettingsStore.MODE_PAGED else SettingsStore.MODE_SCROLL
        settings.readingMode = safe
        _settings.update { it.copy(readingMode = safe) }
    }

    fun updateLetterSpacing(value: Float) {
        settings.letterSpacingEm = value
        _settings.update { it.copy(letterSpacingEm = value) }
    }

    fun updateParagraphSpacing(value: Float) {
        settings.paragraphSpacing = value
        _settings.update { it.copy(paragraphSpacing = value) }
    }

    fun updateFirstLineIndent(value: Boolean) {
        settings.firstLineIndent = value
        _settings.update { it.copy(firstLineIndent = value) }
    }

    fun updateAutoScrollSpeed(value: Int) {
        settings.autoScrollSpeed = value
        _settings.update { it.copy(autoScrollSpeed = value.coerceIn(0, 3)) }
    }

    fun updateKeepScreenOn(value: Boolean) {
        settings.keepScreenOn = value
        _settings.update { it.copy(keepScreenOn = value) }
    }

    fun updateTapToTurn(value: Boolean) {
        settings.tapToTurn = value
        _settings.update { it.copy(tapToTurn = value) }
    }

    fun updateVolumeKeysTurn(value: Boolean) {
        settings.volumeKeysTurn = value
        _settings.update { it.copy(volumeKeysTurn = value) }
    }

    fun updateFontFamily(value: String) {
        settings.fontFamily = value
        _settings.update { it.copy(fontFamily = value) }
    }

    /* --- 字体商店 --- */

    /**
     * 拉目录。
     *
     * @param force true = 跳过 7 天缓存强制走网络（「刷新」按钮）
     */
    fun loadFontStore(force: Boolean = false) {
        if (_fontStore.value.loading) return
        _fontStore.update { it.copy(loading = true, error = "") }
        fontCatalogJob?.cancel()
        fontCatalogJob = scope.launch {
            val installed = withContext(Dispatchers.IO) { fonts.installed() }
            try {
                val result = fontRepository.catalog(force)
                _fontStore.update {
                    it.copy(
                        loading = false,
                        catalog = result.fonts,
                        installed = installed,
                        source = result.source,
                        fetchedAt = result.fetchedAt,
                        error = result.error,
                    )
                }
            } catch (err: Exception) {
                _fontStore.update {
                    it.copy(
                        loading = false,
                        installed = installed,
                        error = err.message.orEmpty().ifBlank { "字体目录获取失败" },
                    )
                }
            }
        }
    }

    /** 下载并安装；下载期间 [FontStoreUiState.installing] 是这个字体的 id。 */
    fun installFont(id: String) {
        val font = _fontStore.value.catalog.firstOrNull { it.id == id } ?: return
        if (_fontStore.value.installing.isNotBlank()) return
        _fontStore.update {
            it.copy(
                installing = id,
                bytesReceived = 0L,
                bytesTotal = font.file.size,
                error = "",
            )
        }
        scope.launch {
            try {
                fontRepository.install(font) { received, total ->
                    val size = if (total > 0) total else font.file.size
                    _fontStore.update { it.copy(bytesReceived = received, bytesTotal = size) }
                }
                val installed = withContext(Dispatchers.IO) { fonts.installed() }
                _fontStore.update { it.copy(installing = "", installed = installed) }
            } catch (err: Exception) {
                val installed = withContext(Dispatchers.IO) { fonts.installed() }
                _fontStore.update {
                    it.copy(
                        installing = "",
                        installed = installed,
                        error = err.message.orEmpty().ifBlank { "安装失败" },
                    )
                }
            }
        }
    }

    fun removeFont(id: String) {
        scope.launch {
            val remaining = withContext(Dispatchers.IO) {
                fonts.remove(id)
                fonts.installed()
            }
            _fontStore.update { it.copy(installed = remaining) }
            if (settings.userFontId == id) {
                settings.userFontId = ""
                _settings.update { it.copy(userFontId = "") }
            }
        }
    }

    /** 选中一款商店字体；传空串 = 回到系统字体。 */
    fun selectUserFont(id: String) {
        val value = if (id.isBlank() || fonts.find(id) != null) id.trim() else ""
        settings.userFontId = value
        _settings.update { it.copy(userFontId = value) }
    }

    fun updateThemePreset(preset: String) {
        val (paper, ink) = colorsOf(preset)
        settings.themePreset = preset
        settings.paper = paper
        settings.ink = ink
        _settings.update {
            it.copy(
                themePreset = preset,
                paper = paper.toLong() and 0xFFFFFFFFL,
                ink = ink.toLong() and 0xFFFFFFFFL,
            )
        }
    }

    fun updatePagePadding(value: Int) {
        settings.pagePadding = value
        _settings.update { it.copy(pagePadding = value) }
    }

    fun updateAccent(value: Int) {
        settings.accent = value
        _settings.update { it.copy(accent = value.toLong() and 0xFFFFFFFFL) }
    }

    /* --- 排版：漫画 --- */

    fun updateComicDirection(value: String) {
        settings.comicDirection = value
        _settings.update { it.copy(comicDirection = value) }
        _comic.update { it.copy(direction = value) }
    }

    /* --- 同步开关 --- */

    fun updateAutoSync(value: Boolean) {
        settings.autoSync = value
        _settings.update { it.copy(autoSync = value) }
    }

    fun updateAutoTransfer(value: Boolean) {
        settings.autoTransferUnder20MB = value
        _settings.update { it.copy(autoTransferUnder20MB = value) }
    }

    fun updateWifiOnly(value: Boolean) {
        settings.wifiOnly = value
        _settings.update { it.copy(wifiOnly = value) }
    }

    fun updateHideRemote(value: Boolean) {
        settings.hideRemoteWhenOffline = value
        _settings.update { it.copy(hideRemoteWhenOffline = value) }
        _shelf.update { it.copy(hideRemoteWhenOffline = value) }
    }

    /** 清掉内存缓存（章节 + 图片 + 封面）。磁盘上本来就没有缓存可清。 */
    fun clearMemoryCache() {
        cloud.clear()
        coil.memoryCache?.clear()
        loadSettingsState()
        _settings.update { it.copy(message = "内存缓存已清空，磁盘缓存本来就是 0") }
    }

    /** 局域网内搜索桌面端：一次性广播 + 5 秒窗口，可取消。 */
    fun discover(onFound: (List<String>) -> Unit) {
        val seq = ++discoverSeq
        _settings.update { it.copy(searching = true, message = null) }
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                LanDiscovery.discover { seq != discoverSeq }
            }
            if (seq != discoverSeq) return@launch
            val urls = found.map { it.url }
            _settings.update { it.copy(discovered = urls, searching = false) }
            _shelf.update {
                it.copy(message = if (urls.isEmpty()) "没搜到桌面端，确认同一 Wi-Fi" else "找到 ${urls.size} 台桌面端")
            }
            onFound(urls)
        }
    }

    /** 取消正在进行的搜索。 */
    fun cancelDiscover() {
        discoverSeq += 1
        _settings.update { it.copy(searching = false) }
    }

    companion object {
        /** 回前台自动同步的最小间隔：1 分钟。 */
        private const val AUTO_SYNC_MIN_GAP_MS = 60_000L

        /** 底色预设 → (背景, 文字)。夜间模式也走同一套主题，不另开分支。 */
        fun colorsOf(preset: String): Pair<Int, Int> = when (preset) {
            SettingsStore.THEME_PAPER -> 0xFFFBF8F1.toInt() to 0xFF23201C.toInt()
            SettingsStore.THEME_CREAM -> 0xFFF1E7D3.toInt() to 0xFF1F1A12.toInt()
            SettingsStore.THEME_GRAPHITE -> 0xFF1C1C1E.toInt() to 0xFFE6E6E1.toInt()
            SettingsStore.THEME_NIGHT -> 0xFF0C0C0E.toInt() to 0xFFC9C9C4.toInt()
            else -> 0xFFF4F4F1.toInt() to 0xFF111111.toInt()
        }
    }
}
