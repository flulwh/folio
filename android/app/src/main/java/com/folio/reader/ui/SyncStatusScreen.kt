package com.folio.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.core.Book
import com.folio.reader.core.SyncState
import com.folio.reader.ui.model.SyncModel
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape
import java.util.Locale

/**
 * 同步报告（HyperOS 设置页形态）。
 *
 * 折叠大标题 → 分组小标题 → 白卡片（行与行之间一条 16dp 缩进的发丝线）：
 * 「连接」一张卡（连接状态 / 桌面端版本 / 上次同步）、动作一张卡、
 * 「逐本状态」每本一张卡、「诊断」一张卡。
 * 文案与状态机保持原样，这里只换皮。
 */
@Composable
fun SyncStatusScreen(
    model: SyncModel,
    onBack: (() -> Unit)?,
    bottomBar: @Composable () -> Unit = {},
) {
    val vm = model.session
    val state by vm.shelf.collectAsStateWithLifecycle()
    // 去重只在书单变化时做；重组时不要每次重新扫描整份书架。
    val books = remember(state.books) { state.books.distinctBy { it.id } }
    val scheme = MiuixTheme.colorScheme

    FolioPageScaffold(
        title = "同步",
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        largeTitle = true,
        bottomBar = bottomBar,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().folioScroll(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item("connection") {
                FolioSectionHeader(text = "连接")
                FolioGroupCard {
                    BasicComponent(
                        title = "连接状态",
                        summary = state.connectionLabel,
                        rightActions = {
                            StatusBadge(
                                text = if (state.online) "在线" else "离线",
                                color = if (state.online) scheme.primary else scheme.onSurfaceVariantSummary,
                            )
                        },
                    )
                    FolioCardDivider()
                    BasicComponent(
                        title = "桌面端",
                        rightActions = { RowValue(state.serverVersion.ifBlank { "—" }) },
                    )
                    FolioCardDivider()
                    BasicComponent(
                        title = "上次同步",
                        rightActions = { RowValue(lastSyncText(state.lastSyncAt)) },
                    )
                }
            }

            item("actions") {
                FolioGroupCard(modifier = CardGapModifier) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(RowInset),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { vm.syncNow() },
                            enabled = !state.syncing,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(
                                text = if (state.syncing) "同步中…" else "立即同步",
                                style = MiuixTheme.textStyles.button,
                                // 同步进行中按钮是禁用态（浅色底），文字要跟着换，别用白字压浅蓝底。
                                color = if (state.syncing) scheme.disabledOnPrimaryButton else scheme.onPrimary,
                                maxLines = 1,
                            )
                        }
                        Button(
                            onClick = { vm.testConnection() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "重新检测",
                                style = MiuixTheme.textStyles.button,
                                color = scheme.onSecondaryVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (state.conflictCount > 0) {
                item("conflicts") {
                    FolioGroupCard(modifier = CardGapModifier) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = RowInset, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(BrandNegative),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "${state.conflictCount} 本内容不一致，请选择保留哪一版",
                                modifier = Modifier.weight(1f),
                                style = MiuixTheme.textStyles.footnote1,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item("books-label") {
                FolioSectionHeader(text = "逐本状态", trailing = "${books.size}")
            }

            if (books.isEmpty()) {
                item("books-empty") {
                    FolioGroupCard(modifier = CardGapModifier) {
                        Text(
                            text = "导入一本 txt，或连上桌面端同步一次。",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = RowInset, vertical = 16.dp),
                            style = MiuixTheme.textStyles.body1,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            } else {
                items(count = books.size, key = { books[it].id }) { index ->
                    Reveal(index = index) {
                        SyncBookRow(
                            book = books[index],
                            state = state,
                            onRetry = { vm.retrySync(books[index]) },
                        )
                    }
                }
            }

            item("diagnostics") {
                FolioSectionHeader(text = "诊断")
                FolioGroupCard {
                    Text(
                        text = diagnosticsOf(state),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = RowInset, vertical = 14.dp),
                        style = MiuixTheme.textStyles.footnote1,
                        fontFamily = FontFamily.Monospace,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

/** 卡片与上一段内容之间的呼吸：16dp 外边距已经在 [FolioGroupCard] 里，这里只补上方的间距。 */
private val CardGapModifier: Modifier =
    Modifier.padding(horizontal = PageMargin).padding(top = 10.dp)

/** 卡片里右侧的当前值：次要灰、单行省略。 */
@Composable
private fun RowValue(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 状态徽标：8dp 圆角的小药丸，底色是语义色的 12% 淡色。 */
@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(
        shape = G2RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MiuixTheme.textStyles.footnote2,
            color = color,
            maxLines = 1,
        )
    }
}

/** 一本书的同步状态行：卡片内一行（标题 / 摘要 / 状态徽标 / 重试），传输中再补一条进度。 */
@Composable
private fun SyncBookRow(book: Book, state: ShelfUiState, onRetry: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val syncState = state.stateOf(book)
    val reason = state.reasonOf(book)
    val percent = state.transferPercent(book)
    val retryable = syncState == SyncState.FAILED || syncState == SyncState.NOT_SYNCED

    FolioGroupCard(modifier = Modifier.padding(horizontal = PageMargin).padding(top = 8.dp)) {
        BasicComponent(
            title = book.title,
            summary = buildString {
                append(state.sourceLabelOf(book))
                append(" · ")
                append(if (book.hasLocalFile) sizeLabel(book.size) else "未下载")
                if (!reason.isNullOrBlank()) append(" · ").append(reason)
            },
            rightActions = {
                StatusBadge(
                    text = labelOf(syncState),
                    color = when (syncState) {
                        SyncState.FAILED, SyncState.CONTENT_MISMATCH -> BrandNegative
                        SyncState.SYNCED -> scheme.primary
                        else -> scheme.onSurfaceVariantSummary
                    },
                )
                if (retryable) {
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "重试",
                        onClick = onRetry,
                        minWidth = 0.dp,
                        cornerRadius = 12.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.textButtonColors(
                            color = scheme.secondaryContainer,
                            textColor = scheme.primary,
                        ),
                    )
                }
            },
            onClick = if (retryable) onRetry else null,
        )
        if (syncState == SyncState.TRANSFERRING) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = RowInset, end = RowInset)
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LinearProgressIndicator(
                    progress = (percent / 100f).coerceIn(0f, 1f),
                    modifier = Modifier.weight(1f),
                    height = 5.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "$percent%",
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun lastSyncText(at: Long): String {
    if (at <= 0L) return "从未"
    val minutes = ((System.currentTimeMillis() - at) / 60000L).coerceAtLeast(0L)
    return when {
        minutes < 1L -> "刚刚"
        minutes < 60L -> "$minutes 分前"
        minutes < 24L * 60L -> "${minutes / 60} 小时前"
        else -> android.text.format.DateFormat.format("MM-dd", at).toString()
    }
}

private fun diagnosticsOf(state: ShelfUiState): String {
    val last = if (state.lastSyncAt > 0L) {
        android.text.format.DateFormat.format("MM-dd HH:mm:ss", state.lastSyncAt).toString()
    } else {
        "—"
    }
    return buildString {
        appendLine("CONNECTION  ${state.connectionLabel}")
        appendLine("SERVER      ${state.serverVersion.ifBlank { "—" }}")
        appendLine("LAST SYNC   $last")
        appendLine("BOOKS       ${state.books.size}")
        appendLine("LOCAL       ${mbText(state.localBytes)} MB")
        append("CONFLICTS   ${state.conflictCount}")
    }
}

private fun mbText(bytes: Long): String =
    String.format(Locale.US, "%.1f", bytes / 1048576.0)

private fun labelOf(state: SyncState): String = when (state) {
    SyncState.SYNCED -> "已同步"
    SyncState.NOT_SYNCED -> "待同步"
    SyncState.TRANSFERRING -> "传输中"
    SyncState.FAILED -> "失败"
    SyncState.CONTENT_MISMATCH -> "内容不一致"
    SyncState.EXCLUDED -> "仅本机"
}

private fun sizeLabel(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}
