package com.folio.reader.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.alexzhirkevich.cupertino.CupertinoSlider
import io.github.alexzhirkevich.cupertino.CupertinoSwitch
import io.github.alexzhirkevich.cupertino.CupertinoText
import io.github.alexzhirkevich.cupertino.ExperimentalCupertinoApi
import io.github.alexzhirkevich.cupertino.section.SectionItem
import io.github.alexzhirkevich.cupertino.section.SectionScope
import io.github.alexzhirkevich.cupertino.theme.CupertinoTheme

/* ==========================================================================
   【迁移期临时文件 · 迁完就删】
   --------------------------------------------------------------------------
   4.11 换 Miuix 的过程中，设置页与排版面板还在用 Cupertino 的 Section 语法
   写行，那两个行组件（SectionScope.FolioSwitchItem / FolioSliderItem）先留着
   让整棵树保持可编译，等这两个页面改完（改用 Card + SuperSwitch / FolioSliderRow）
   这个文件连同 cupertino 依赖一起删掉。
   ========================================================================== */

@OptIn(ExperimentalCupertinoApi::class)
@Composable
fun SectionScope.FolioSwitchItem(
    title: String,
    summary: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = CupertinoTheme.colorScheme
    SectionItem(
        trailingContent = { CupertinoSwitch(checked = checked, onCheckedChange = onCheckedChange) },
        title = {
            Column {
                CupertinoText(text = title, style = CupertinoTheme.typography.body, color = scheme.label)
                if (summary != null) {
                    Spacer(Modifier.size(2.dp))
                    CupertinoText(
                        text = summary,
                        style = CupertinoTheme.typography.footnote,
                        color = scheme.secondaryLabel,
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalCupertinoApi::class)
@Composable
fun SectionScope.FolioSliderItem(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    minValue: Float,
    maxValue: Float,
) {
    val scheme = CupertinoTheme.colorScheme
    SectionItem(title = {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CupertinoText(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = CupertinoTheme.typography.body,
                    color = scheme.label,
                )
                CupertinoText(
                    text = valueLabel,
                    style = CupertinoTheme.typography.subhead,
                    color = scheme.secondaryLabel,
                )
            }
            CupertinoSlider(
                value = value,
                onValueChange = onValueChange,
                valueRange = minValue..maxValue,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    })
}
