package com.folio.reader.ui.session

import com.folio.reader.core.*
import com.folio.reader.data.BookStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class DownloadState(
    val categories: List<CatalogLink> = emptyList(),
    val page: CatalogPage? = null,
    val group: Int = 0,
    val detail: CatalogDetail? = null,
    val loading: Boolean = false,
    val error: String = "",
    val message: String = "",
)

class DownloadSession(private val scope: CoroutineScope, private val importer: BookImporter, private val books: BookStore, private val reload: () -> Unit) {
    private val client = BookCatalog()
    private val mutable = MutableStateFlow(DownloadState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var retryAction: () -> Unit = { start() }
    private fun run(action: suspend () -> Unit) {
        job?.cancel()
        mutable.update { it.copy(loading = true, error = "", message = "") }
        job = scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutable.update { it.copy(error = e.message ?: "网站暂不可用，请稍后重试") } }
            finally { if (currentCoroutineContext().isActive) mutable.update { it.copy(loading = false) } }
        }
    }
    fun start() {
        if (state.value.categories.isNotEmpty() || state.value.loading) return
        retryAction = { start() }
        run {
            val categories = withContext(Dispatchers.IO) { CatalogParser.categories(client.html(CatalogParser.ROOT, true)) }
            require(categories.isNotEmpty()) { "网站目录不可用或需要验证，请稍后重试" }
            mutable.update { it.copy(categories = categories) }
            val initial = categories.firstOrNull { it.url.endsWith("/paihangbang/") } ?: categories.first()
            val page = withContext(Dispatchers.IO) { CatalogParser.page(client.html(initial.url), initial.url) }
            mutable.update { it.copy(page = page, group = 0) }
        }
    }
    fun browse(link: CatalogLink) {
        retryAction = { browse(link) }
        run {
            val page = withContext(Dispatchers.IO) { CatalogParser.page(client.html(link.url), link.url) }
            require(page.groups.any { it.books.isNotEmpty() }) { "网站未返回书籍列表，可能需要验证" }
            mutable.update { it.copy(page = page, group = 0) }
        }
    }
    fun selectGroup(index: Int) { mutable.update { it.copy(group = index) } }
    fun details(link: CatalogLink) {
        retryAction = { details(link) }
        run {
            val detail = withContext(Dispatchers.IO) { CatalogParser.detail(client.html(link.url, true), link.url) }
            mutable.update { it.copy(detail = detail) }
        }
    }
    fun download(onOpen: (Book) -> Unit) {
        val detail = state.value.detail ?: return
        retryAction = { download(onOpen) }
        run {
            val bytes = client.download(detail)
            currentCoroutineContext().ensureActive()
            val book = withContext(Dispatchers.IO) {
                when (val result = importer.importStream(CatalogParser.filename(detail.title), bytes.inputStream())) {
                    is BookImporter.Outcome.Imported -> result.book
                    is BookImporter.Outcome.Duplicate -> books.findById(result.existingId) ?: error("书籍已移除，请重试")
                    is BookImporter.Outcome.Failed -> error(result.reason)
                }
            }
            reload()
            mutable.update { it.copy(detail = null, message = "已导入《${book.title}》，可离线阅读") }
            onOpen(book)
        }
    }
    fun cancel() { job?.cancel(); mutable.update { it.copy(loading = false, message = "已取消") } }
    fun retry() { retryAction() }
    fun closeDetail() { cancel(); mutable.update { it.copy(detail = null) } }
}
