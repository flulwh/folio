package com.folio.reader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.core.*
import com.folio.reader.ui.session.SessionStore
import io.github.alexzhirkevich.cupertino.CupertinoButton
import io.github.alexzhirkevich.cupertino.CupertinoText
import io.github.alexzhirkevich.cupertino.ExperimentalCupertinoApi

@OptIn(ExperimentalCupertinoApi::class)
@Composable
fun DownloadCatalog(session: SessionStore, compact: Boolean = false, onExpand: () -> Unit = {}, onOpenBook: (Book) -> Unit) {
    val state by session.downloads.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { session.downloads.start() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            CupertinoText("书籍下载 · 奇书网", modifier = Modifier.weight(1f))
            if (compact) CupertinoText("全部", modifier = Modifier.clickable(onClick = onExpand).padding(8.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            state.categories.forEach { category ->
                CupertinoButton(onClick = { session.downloads.browse(category) }) { CupertinoText(category.title) }
            }
        }
        if (state.loading) {
            FolioLoadingRow("正在加载…")
            CupertinoButton(onClick = session.downloads::cancel) { CupertinoText("取消") }
        }
        if (state.error.isNotBlank()) {
            CupertinoText(state.error)
            CupertinoButton(onClick = session.downloads::retry) { CupertinoText("重试") }
        }
        if (state.message.isNotBlank()) CupertinoText(state.message)
        val groups = state.page?.groups.orEmpty()
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            groups.forEachIndexed { i, group -> CupertinoButton(onClick = { session.downloads.selectGroup(i) }) { CupertinoText(group.title) } }
        }
        val books = groups.getOrNull(state.group)?.books.orEmpty()
        books.take(if (compact) 5 else 100).forEach { book ->
            CupertinoText(book.title, modifier = Modifier.fillMaxWidth().clickable { session.downloads.details(book) }.padding(vertical = 12.dp))
        }
        if (!compact) state.page?.next?.let { next -> CupertinoButton(onClick = { session.downloads.browse(next) }) { CupertinoText("下一页") } }
    }
    state.detail?.let { detail ->
        FolioSheet(onDismiss = session.downloads::closeDetail, title = detail.title, subtitle = detail.author) {
            CupertinoText("${detail.category} · ${detail.status}")
            CupertinoText(detail.description)
            CupertinoText("下载网站公开提供的 TXT，存入本机后可离线阅读。")
            if (state.error.isNotBlank()) CupertinoText(state.error)
            if (state.loading) {
                FolioLoadingRow("正在下载或读取详情…")
                CupertinoButton(onClick = session.downloads::cancel) { CupertinoText("取消") }
            } else {
                CupertinoButton(onClick = { session.downloads.download(onOpenBook) }) { CupertinoText("下载并阅读") }
            }
        }
    }
}

@Composable
fun DownloadScreen(session: SessionStore, onBack: () -> Unit, onOpenBook: (Book) -> Unit) {
    FolioPageScaffold(title = "书籍下载", onBack = onBack) { padding ->
        LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            item { Column(Modifier.padding(PageMargin)) { DownloadCatalog(session, onOpenBook = onOpenBook) } }
        }
    }
}
