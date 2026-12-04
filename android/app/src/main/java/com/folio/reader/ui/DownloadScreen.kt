package com.folio.reader.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.core.Book
import com.folio.reader.ui.session.SessionStore
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Order
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape

/* ==========================================================================
   书籍下载（书源中心）
   --------------------------------------------------------------------------
   一个书源目录页：分类、分组、书目、详情。形态按 HyperOS 的「文件管理」来：
   白卡片里一行行列表 + 缩进发丝线，分类是填充灰胶囊，操作是文字按钮。
   ========================================================================== */

@Composable
fun DownloadCatalog(
    session: SessionStore,
    compact: Boolean = false,
    onExpand: () -> Unit = {},
    onOpenBook: (Book) -> Unit,
) {
    val state by session.downloads.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { session.downloads.start() }
    val scheme = MiuixTheme.colorScheme

    Column(Modifier.fillMaxWidth()) {
        // 标题行：书源图标 + 名称，紧凑模式下右侧「全部」进二级页。
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MinTouchTarget)
                .padding(start = RowInset, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiuixIcons.Useful.Order,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = scheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "书籍下载 · 奇书网",
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (compact) {
                FolioTextAction(text = "全部", onClick = onExpand)
            }
        }

        if (state.categories.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = RowInset),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.categories.forEach { category ->
                    CatalogPill(
                        label = category.title,
                        onClick = { session.downloads.browse(category) },
                    )
                }
            }
        }

        if (state.loading) {
            Spacer(Modifier.height(4.dp))
            FolioLoadingRow("正在加载…")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = RowInset),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "取消", onClick = session.downloads::cancel, minWidth = 0.dp)
            }
        }

        if (state.error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = RowInset),
                style = MiuixTheme.textStyles.footnote1,
                color = BrandNegative,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = RowInset),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "重试", onClick = session.downloads::retry, minWidth = 0.dp)
            }
        }

        if (state.message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.message,
                modifier = Modifier.fillMaxWidth().padding(horizontal = RowInset),
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariantSummary,
            )
        }

        val groups = state.page?.groups.orEmpty()
        if (groups.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = RowInset),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEachIndexed { index, group ->
                    FolioFilterChip(
                        label = group.title,
                        selected = state.group == index,
                        onClick = { session.downloads.selectGroup(index) },
                    )
                }
            }
        }

        val books = groups.getOrNull(state.group)?.books.orEmpty()
        if (books.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth()) {
                books.take(if (compact) 5 else 100).forEachIndexed { index, link ->
                    if (index > 0) FolioCardDivider()
                    SuperArrow(
                        title = link.title,
                        onClick = { session.downloads.details(link) },
                    )
                }
            }
        }

        if (!compact) {
            state.page?.next?.let { next ->
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = RowInset),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        text = "下一页",
                        onClick = { session.downloads.browse(next) },
                        minWidth = 0.dp,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    state.detail?.let { detail ->
        FolioSheet(
            onDismiss = session.downloads::closeDetail,
            title = detail.title,
            subtitle = detail.author,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SheetPadding),
            ) {
                Text(
                    text = "${detail.category} · ${detail.status}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = detail.description,
                    style = MiuixTheme.textStyles.body2,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "下载网站公开提供的 TXT，存入本机后可离线阅读。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                )
                if (state.error.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.error,
                        style = MiuixTheme.textStyles.footnote1,
                        color = BrandNegative,
                    )
                }
                Spacer(Modifier.height(16.dp))
                if (state.loading) {
                    FolioLoadingRow("正在下载或读取详情…")
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            text = "取消",
                            onClick = session.downloads::cancel,
                            minWidth = 0.dp,
                        )
                    }
                } else {
                    Button(
                        onClick = { session.downloads.download(onOpenBook) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
                    ) {
                        Text(
                            text = "下载并阅读",
                            modifier = Modifier.weight(1f),
                            style = MiuixTheme.textStyles.button,
                            color = scheme.onPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** 目录分类 / 分组用的填充灰胶囊（未选中态）。 */
@Composable
private fun CatalogPill(label: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.heightIn(min = ControlHeight - 6.dp),
        shape = G2RoundedCornerShape(ControlHeight / 2),
        color = scheme.secondaryContainer,
        contentColor = scheme.onSurface,
    ) {
        Box(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun DownloadScreen(session: SessionStore, onBack: () -> Unit, onOpenBook: (Book) -> Unit) {
    FolioPageScaffold(title = "书籍下载", onBack = onBack) { padding ->
        LazyColumn(
            // folioScroll：把滚动接到顶栏，紧凑标题也会跟着收起。
            modifier = Modifier.fillMaxSize().folioScroll(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "catalog") {
                FolioGroupCard { DownloadCatalog(session, onOpenBook = onOpenBook) }
            }
        }
    }
}
