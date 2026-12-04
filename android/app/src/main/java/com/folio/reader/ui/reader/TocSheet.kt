package com.folio.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.folio.reader.ui.FolioEmptyState
import com.folio.reader.ui.FolioSectionHeader
import com.folio.reader.ui.FolioSheet
import com.folio.reader.ui.MinTouchTarget
import com.folio.reader.ui.PageMargin
import com.folio.reader.ui.RowInset
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 目录面板（HyperOS）：搜索框 + 章节列表，当前章用主题蓝标出来。
 *
 * 本机书的章来自正则切分，云端书的章来自 `/api/toc`，这一层只认 [labels] 与 [currentIndex]。
 * 面板外壳（圆角、卡片底、拖拽条、遮罩）全部由 [FolioSheet] 负责，这里只画内容：
 * 行直接铺在面板底上，行间一条左侧 16dp 起笔的发丝线 —— 和澎湃 OS 的列表一致。
 */
@Composable
fun TocSheet(
    labels: List<String>,
    currentIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyword by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scheme = MiuixTheme.colorScheme

    val filtered = if (keyword.isBlank()) {
        labels.indices.toList()
    } else {
        labels.indices.filter { labels[it].contains(keyword.trim(), ignoreCase = true) }
    }

    LaunchedEffect(currentIndex, labels.size) {
        val at = filtered.indexOf(currentIndex)
        if (at >= 0) listState.scrollToItem(at)
    }

    FolioSheet(
        onDismiss = onDismiss,
        title = "目录",
        subtitle = "${labels.size} 章",
    ) {
        TextField(
            value = keyword,
            onValueChange = { keyword = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin),
            label = "搜索章节",
            labelColor = scheme.onSurfaceVariantSummary,
            useLabelAsPlaceholder = true,
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = MiuixIcons.Useful.Search,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 14.dp, end = 6.dp)
                        .size(18.dp),
                    tint = scheme.onSurfaceVariantSummary,
                )
            },
        )

        if (keyword.isNotBlank()) {
            FolioSectionHeader(
                text = if (filtered.isEmpty()) "没有匹配的章节" else "找到 ${filtered.size} 章",
                topGap = 10.dp,
            )
            Spacer(Modifier.height(4.dp))
        }

        if (filtered.isEmpty()) {
            FolioEmptyState(
                title = "没有找到",
                message = "换个更短的关键词试试",
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(
                    items = filtered,
                    key = { _, chapterIndex -> chapterIndex },
                ) { position, chapterIndex ->
                    val selected = chapterIndex == currentIndex
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = MinTouchTarget)
                                .background(
                                    if (selected) scheme.tertiaryContainer else Color.Transparent
                                )
                                // 少了这个 modifier，目录就只是「能看不能点」的列表：
                                // onSelect 一路传到 SessionStore.switchChapter 都接好了，
                                // 但没有 clickable 就永远不会触发。漫画目录有这一行，小说目录漏了。
                                .clickable { onSelect(chapterIndex) }
                                .padding(horizontal = RowInset, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = (chapterIndex + 1).toString().padStart(2, '0'),
                                modifier = Modifier.width(34.dp),
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                            Text(
                                text = labels[chapterIndex].ifBlank { "第 ${chapterIndex + 1} 章" },
                                modifier = Modifier.weight(1f),
                                style = MiuixTheme.textStyles.body1,
                                color = if (selected) scheme.primary else scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (selected) {
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(scheme.primary)
                                )
                            }
                        }
                        if (position != filtered.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = RowInset),
                                color = scheme.dividerLine,
                            )
                        }
                    }
                }
            }
        }
    }
}
