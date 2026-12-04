package com.folio.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.folio.reader.core.ReaderMark
import com.folio.reader.ui.FolioEmptyState
import com.folio.reader.ui.FolioGroupCard
import com.folio.reader.ui.FolioSheet
import com.folio.reader.ui.FolioTextAction
import com.folio.reader.ui.PageMargin
import com.folio.reader.ui.RowInset
import com.folio.reader.ui.SectionGap
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.VerticalDivider
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 书签与笔记面板（HyperOS）：统计卡片 + 主操作 + 痕迹列表。
 * 点整行跳转；行内「跳转 / 笔记 / 删除」是小号文字按钮。
 *
 * 统计走一张三列的白卡片，列表行直接铺在面板底上、行间一条缩进发丝线，
 * 笔记那段用主题蓝的竖线挂在摘录下面 —— 都是澎湃 OS 的列表语言。
 */
@Composable
fun MarksSheet(
    marks: List<ReaderMark>,
    currentPara: Int,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onJump: (ReaderMark) -> Unit,
    onRemove: (String) -> Unit,
    onUpdateNote: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<ReaderMark?>(null) }
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    val scheme = MiuixTheme.colorScheme

    FolioSheet(
        onDismiss = onDismiss,
        title = "书签与笔记",
        subtitle = "${marks.size} 条痕迹",
    ) {
        Spacer(Modifier.height(6.dp))

        // 三条统计
        FolioGroupCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatCell("${marks.count { it.isBookmark }}", "书签", Modifier.weight(1f))
                VerticalDivider(Modifier.height(30.dp), color = scheme.dividerLine)
                StatCell("${marks.count { !it.isBookmark }}", "划线", Modifier.weight(1f))
                VerticalDivider(Modifier.height(30.dp), color = scheme.dividerLine)
                StatCell(
                    if (isBookmarked) "有" else "无",
                    "P.${currentPara + 1}",
                    Modifier.weight(1f),
                )
            }
        }

        Button(
            onClick = onToggleBookmark,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageMargin, vertical = 10.dp),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(
                text = if (isBookmarked) "取消本页书签" else "给当前位置加书签",
                style = MiuixTheme.textStyles.button,
                color = scheme.onPrimary,
            )
        }

        if (marks.isEmpty()) {
            FolioEmptyState(
                title = "还没有痕迹",
                message = "点顶栏书签图标，或在段落上划线",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(marks, key = { _, mark -> mark.id }) { index, mark ->
                    Column(Modifier.fillMaxWidth()) {
                        MarkRow(
                            mark = mark,
                            dateLabel = dateFormat.format(Date(mark.createdAt)),
                            onJump = { onJump(mark) },
                            onEdit = { editing = mark },
                            onRemove = { onRemove(mark.id) },
                        )
                        if (index != marks.lastIndex) {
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

    val noteMark = editing
    if (noteMark != null) {
        NoteEditor(
            mark = noteMark,
            onDismiss = { editing = null },
            onConfirm = { text ->
                onUpdateNote(noteMark.id, text)
                editing = null
            },
        )
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    Column(
        modifier = modifier.padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MiuixTheme.textStyles.title4,
            color = scheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = scheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
    }
}

@Composable
private fun MarkRow(
    mark: ReaderMark,
    dateLabel: String,
    onJump: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onJump() }
            .padding(horizontal = RowInset, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "P.${mark.paraIndex + 1}",
            modifier = Modifier.widthIn(min = 42.dp),
            style = MiuixTheme.textStyles.footnote2,
            color = scheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = mark.excerpt.ifBlank { "（无摘录）" },
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (mark.note.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(scheme.primary)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = mark.note,
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariantSummary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = buildString {
                        append(mark.chapterTitle.ifBlank { "第 ${mark.chapterIndex + 1} 章" })
                        append(" · ")
                        append(dateLabel)
                    },
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.footnote2,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MarkAction("跳转", onJump)
                MarkAction("笔记", onEdit)
                MarkAction("删除", onRemove)
            }
        }
    }
}

@Composable
private fun MarkAction(text: String, onClick: () -> Unit) {
    FolioTextAction(text = text, onClick = onClick)
}

@Composable
private fun NoteEditor(
    mark: ReaderMark,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(mark.id) { mutableStateOf(mark.note) }
    val scheme = MiuixTheme.colorScheme

    FolioSheet(onDismiss = onDismiss, title = "笔记") {
        Column(Modifier.fillMaxWidth().padding(horizontal = PageMargin)) {
            Spacer(Modifier.height(2.dp))
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                label = "写点什么",
                labelColor = scheme.onSurfaceVariantSummary,
                useLabelAsPlaceholder = true,
                minLines = 4,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = SectionGap, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(),
                ) {
                    Text(
                        text = "取消",
                        style = MiuixTheme.textStyles.button,
                        color = scheme.onSurface,
                    )
                }
                Button(
                    onClick = { onConfirm(text) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(
                        text = "保存",
                        style = MiuixTheme.textStyles.button,
                        color = scheme.onPrimary,
                    )
                }
            }
        }
    }
}
