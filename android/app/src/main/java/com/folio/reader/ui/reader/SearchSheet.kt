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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.folio.reader.core.SearchHit
import com.folio.reader.ui.FolioEmptyState
import com.folio.reader.ui.FolioLoadingRow
import com.folio.reader.ui.FolioSheet
import com.folio.reader.ui.FolioTextAction
import com.folio.reader.ui.PageMargin
import com.folio.reader.ui.RowInset
import com.folio.reader.ui.SearchUiState
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Search
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 全书搜索面板（HyperOS）：搜索框 + 命中状态 + 高亮结果。
 * 命中高亮由 [SearchHit.start] / [SearchHit.end] 直接给出，UI 不再重复找词。
 *
 * 结果行铺在面板底上、行间一条缩进发丝线；当前命中的那一行吃主题蓝的浅底。
 */
@Composable
fun SearchSheet(
    state: SearchUiState,
    onQueryChange: (String) -> Unit,
    onJump: (SearchHit) -> Unit,
    onStep: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val scheme = MiuixTheme.colorScheme

    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequester.requestFocus()
    }

    FolioSheet(
        onDismiss = onDismiss,
        title = "全书搜索",
        subtitle = if (state.total > 0) "命中 ${state.total} 条" else "SEARCH",
    ) {
        TextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin)
                .focusRequester(focusRequester),
            label = "输入关键词",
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = PageMargin, end = PageMargin - 6.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    state.running -> "正在搜索…"
                    state.cursor < 0 -> "命中 ${state.total} 条"
                    else -> "当前 ${state.cursor + 1} / ${state.total}"
                },
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.footnote1,
                color = if (state.running) scheme.primary else scheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
            StepAction("上一处", state.total > 0) { onStep(-1) }
            Spacer(Modifier.width(4.dp))
            StepAction("下一处", state.total > 0) { onStep(1) }
        }

        when {
            state.query.isBlank() -> FolioEmptyState(title = "输入关键词，搜这一本书")
            state.running && state.hits.isEmpty() -> FolioLoadingRow("正在搜索…")
            state.hits.isEmpty() -> FolioEmptyState(
                title = "没有找到",
                message = "换个关键词试试",
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
            ) {
                itemsIndexed(
                    items = state.hits,
                    key = { _, hit -> "${hit.paraIndex}-${hit.start}" },
                ) { index, hit ->
                    val current = index == state.cursor
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (current) scheme.tertiaryContainer else Color.Transparent
                                )
                                .clickable { onJump(hit) }
                                .padding(horizontal = RowInset, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = "${index + 1}".padStart(3, '0'),
                                modifier = Modifier.width(38.dp),
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (current) scheme.primary else scheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = hit.chapterTitle.ifBlank { "第 ${hit.chapterIndex + 1} 章" },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = highlighted(hit),
                                    style = MiuixTheme.textStyles.body2,
                                    color = scheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (current) {
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    Modifier
                                        .width(3.dp)
                                        .height(20.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(scheme.primary)
                                )
                            }
                        }
                        if (index != state.hits.lastIndex) {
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

/** 命中摘录：关键词用主题蓝薄底 + 加粗标出来。 */
@Composable
private fun highlighted(hit: SearchHit): AnnotatedString {
    val accent = MiuixTheme.colorScheme.primary
    return buildAnnotatedString {
        append(hit.excerpt)
        if (hit.start >= 0 && hit.start < hit.end && hit.end <= hit.excerpt.length) {
            addStyle(
                SpanStyle(
                    background = accent.copy(alpha = 0.16f),
                    color = accent,
                    fontWeight = FontWeight.Bold,
                ),
                hit.start,
                hit.end,
            )
        }
    }
}

@Composable
private fun StepAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    FolioTextAction(text = label, enabled = enabled, onClick = onClick)
}
