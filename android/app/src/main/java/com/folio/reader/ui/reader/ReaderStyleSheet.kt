package com.folio.reader.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.folio.reader.data.SettingsStore
import com.folio.reader.ui.FolioCardDivider
import com.folio.reader.ui.FolioGroupCard
import com.folio.reader.ui.FolioPaletteSelector
import com.folio.reader.ui.FolioSectionHeader
import com.folio.reader.ui.FolioSegmentedControl
import com.folio.reader.ui.FolioSheet
import com.folio.reader.ui.FolioSliderRow
import com.folio.reader.ui.FolioSwitchRow
import com.folio.reader.ui.FontFamilies
import com.folio.reader.ui.RowInset
import com.folio.reader.ui.SettingsUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/** 排版面板顶部的试样，用当前字号 / 行距 / 字距 / 段距实时排版。 */
private const val SPECIMEN_ONE =
    "纸上的字，先要安静。把字号、行距、字距与段距调好，正文才肯把注意力还给故事本身。"

private const val SPECIMEN_TWO =
    "排版不是装饰，而是一种秩序：一页里所有的数字都该对齐，所有的分隔都只留一条线。"

/**
 * 排版面板（HyperOS）：阅读方式 + 试样 + 正文 / 字体 / 底色 / 版面 / 自动滚动 / 翻页。
 * 所有改动即时生效，不做二次确认。
 *
 * 「翻页」组的第一行是**屏幕亮度**：只改阅读器这个窗口，默认跟随系统，
 * 用户一拖就变成本 App 的固定亮度（左边缘上下滑也是同一个值）。
 *
 * 形态沿用澎湃 OS 设置页：小标题（SmallTitle）下面挂一张 16dp 圆角的白卡片，
 * 卡片里行与行之间一条左侧 16dp 起笔的发丝线；滑杆用 [FolioSliderRow]，
 * 开关用 [FolioSwitchRow]，分段控件用 [FolioSegmentedControl]。
 */
@Composable
fun ReaderStyleSheet(
    state: SettingsUiState,
    onFontSize: (Float) -> Unit,
    onLineHeight: (Float) -> Unit,
    onLetterSpacing: (Float) -> Unit,
    onParagraphSpacing: (Float) -> Unit,
    onFirstLineIndent: (Boolean) -> Unit,
    onFontFamily: (String) -> Unit,
    onThemePreset: (String) -> Unit,
    onPagePadding: (Int) -> Unit,
    onAutoScrollSpeed: (Int) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onTapToTurn: (Boolean) -> Unit,
    onVolumeKeysTurn: (Boolean) -> Unit,
    onReadingMode: (String) -> Unit,
    /** 当前生效的窗口亮度（0.1–1.0）；跟随系统时就是系统的当前亮度。 */
    brightness: Float,
    /** 是否还在跟随系统亮度（用户没拖过滑杆）。 */
    brightnessFollowing: Boolean,
    onBrightness: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val specimenStyle = TextStyle(
        fontFamily = FontFamilies.rememberReaderFamily(
            state.userFontId,
            if (state.fontFamily == SettingsStore.FONT_SANS) FontFamily.SansSerif else FontFamily.Serif,
        ),
        fontSize = state.fontSizeSp.sp,
        lineHeight = (state.fontSizeSp * state.lineHeight).sp,
        letterSpacing = state.letterSpacingEm.em,
        textIndent = if (state.firstLineIndent) TextIndent(firstLine = 2.em) else TextIndent.None,
    )
    val speedIndex = state.autoScrollSpeed.coerceIn(0, 3)

    FolioSheet(onDismiss = onDismiss, title = "排版", subtitle = "TYPE / STYLE") {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
        ) {
            // 阅读方式
            StyleSection(title = "阅读方式") {
                CardInset {
                    FolioSegmentedControl(
                        options = listOf("上下滚动", "左右翻页"),
                        selectedIndex = if (state.readingMode == SettingsStore.MODE_PAGED) 1 else 0,
                        onSelect = {
                            onReadingMode(
                                if (it == 1) SettingsStore.MODE_PAGED else SettingsStore.MODE_SCROLL
                            )
                        },
                    )
                }
            }

            // 试样
            StyleSection(title = "字样") {
                CardInset {
                    Text(text = SPECIMEN_ONE, style = specimenStyle, color = scheme.onSurface)
                    Spacer(Modifier.height((state.fontSizeSp * state.paragraphSpacing).dp))
                    Text(text = SPECIMEN_TWO, style = specimenStyle, color = scheme.onSurface)
                }
            }

            StyleSection(title = "正文") {
                StyleSlider(
                    title = "字号",
                    valueLabel = "${state.fontSizeSp.roundToInt()}sp",
                    value = state.fontSizeSp,
                    onValueChange = onFontSize,
                    minValue = 12f,
                    maxValue = 32f,
                )
                FolioCardDivider()
                StyleSlider(
                    title = "行距",
                    valueLabel = String.format("%.1f×", state.lineHeight),
                    value = state.lineHeight,
                    onValueChange = onLineHeight,
                    minValue = 1.3f,
                    maxValue = 2.4f,
                )
                FolioCardDivider()
                StyleSlider(
                    title = "字距",
                    valueLabel = String.format("%.2fem", state.letterSpacingEm),
                    value = state.letterSpacingEm,
                    onValueChange = onLetterSpacing,
                    minValue = 0f,
                    maxValue = 0.12f,
                )
                FolioCardDivider()
                StyleSlider(
                    title = "段距",
                    valueLabel = String.format("%.1f×", state.paragraphSpacing),
                    value = state.paragraphSpacing,
                    onValueChange = onParagraphSpacing,
                    minValue = 0f,
                    maxValue = 2f,
                )
                FolioCardDivider()
                StyleSwitch(
                    title = "首行缩进",
                    checked = state.firstLineIndent,
                    onCheckedChange = onFirstLineIndent,
                )
                FolioCardDivider()
                StyleSwitch(
                    title = "保持屏幕常亮",
                    checked = state.keepScreenOn,
                    onCheckedChange = onKeepScreenOn,
                )
            }

            StyleSection(title = "字体") {
                CardInset {
                    FolioSegmentedControl(
                        options = listOf("宋体", "黑体"),
                        selectedIndex = if (state.fontFamily == SettingsStore.FONT_SANS) 1 else 0,
                        onSelect = { index ->
                            onFontFamily(
                                if (index == 1) SettingsStore.FONT_SANS else SettingsStore.FONT_SERIF
                            )
                        },
                    )
                }
            }

            StyleSection(title = "底色") {
                CardInset {
                    FolioPaletteSelector(
                        selectedId = state.themePreset,
                        onSelect = onThemePreset,
                    )
                }
            }

            StyleSection(title = "版面") {
                StyleSlider(
                    title = "页边距",
                    valueLabel = "${state.pagePadding}dp",
                    value = state.pagePadding.toFloat(),
                    onValueChange = { onPagePadding(it.roundToInt()) },
                    minValue = 12f,
                    maxValue = 48f,
                )
            }

            StyleSection(title = "自动滚动") {
                CardInset {
                    FolioSegmentedControl(
                        options = listOf("慢", "稳", "快", "疾"),
                        selectedIndex = speedIndex,
                        onSelect = onAutoScrollSpeed,
                    )
                }
                FolioCardDivider()
                BasicComponent(
                    title = "当前速度",
                    rightActions = {
                        Text(
                            text = "${SettingsStore.AUTO_SCROLL_SPEEDS[speedIndex]} px/s",
                            style = MiuixTheme.textStyles.body2,
                            color = scheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    },
                )
            }

            StyleSection(title = "翻页") {
                StyleSlider(
                    title = "屏幕亮度",
                    valueLabel = if (brightnessFollowing) {
                        "跟随系统"
                    } else {
                        "${(brightness * 100).roundToInt()}%"
                    },
                    value = brightness.coerceIn(SettingsStore.BRIGHTNESS_MIN, 1f),
                    onValueChange = onBrightness,
                    minValue = SettingsStore.BRIGHTNESS_MIN,
                    maxValue = 1f,
                )
                FolioCardDivider()
                StyleSwitch(
                    title = "点两侧翻页",
                    summary = "左侧上一页 / 右侧下一页，中间切换工具栏",
                    checked = state.tapToTurn,
                    onCheckedChange = onTapToTurn,
                )
                FolioCardDivider()
                StyleSwitch(
                    title = "音量键翻页",
                    summary = "音量上键上一页、下键下一页",
                    checked = state.volumeKeysTurn,
                    onCheckedChange = onVolumeKeysTurn,
                )
            }
        }
    }
}

/** 一组：小标题 + 一张白卡片（卡片两侧自带 16dp 外边距）。 */
@Composable
private fun StyleSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    FolioSectionHeader(text = title, topGap = 16.dp)
    Spacer(Modifier.height(6.dp))
    FolioGroupCard(content = content)
}

/** 卡片里非「行」的内容（分段控件、试样、底色块）统一在 16dp 内边距里排。 */
@Composable
private fun CardInset(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(RowInset),
        content = content,
    )
}

@Composable
private fun StyleSlider(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    minValue: Float,
    maxValue: Float,
) {
    FolioSliderRow(
        title = title,
        valueLabel = valueLabel,
        value = value,
        onValueChange = onValueChange,
        minValue = minValue,
        maxValue = maxValue,
    )
}

@Composable
private fun StyleSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
) {
    FolioSwitchRow(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onCheckedChange,
    )
}
