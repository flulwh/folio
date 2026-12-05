package com.folio.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Back
import top.yukonga.miuix.kmp.icon.icons.useful.Confirm
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape

/* ==========================================================================
   Folio 通用组件（HyperOS / Miuix 版）
   --------------------------------------------------------------------------
   这一层只做「Folio 的页面骨架」：顶栏、分组卡片、分组小标题、分段控件、
   空态、提示条、筛选胶囊。具体的行（开关行、箭头行、下拉行）直接用 Miuix 的
   SuperSwitch / SuperArrow / SuperDropdown，不再包一层。

   页面结构遵循 HyperOS 设置页的固定形态：
       大标题顶栏 → 小标题 → 白卡片（内含若干行，行间一条缩进发丝线）→ 下一组
   ========================================================================== */

/**
 * 顶栏的滚动行为。
 *
 * Miuix 的大标题折叠靠 `Modifier.nestedScroll(behavior.nestedScrollConnection)`，
 * 而这条 modifier 要挂在页面自己的 LazyColumn 上。页面里拿不到顶栏内部创建的
 * behavior，所以这里用 CompositionLocal 传下去，页面只要写 `Modifier.folioScroll()`。
 */
val LocalFolioScrollBehavior = staticCompositionLocalOf<ScrollBehavior?> { null }

/** 把页面滚动接到顶栏折叠上（大标题才会跟着收起）。 */
@Composable
fun Modifier.folioScroll(): Modifier {
    val behavior = LocalFolioScrollBehavior.current ?: return this
    return nestedScroll(behavior.nestedScrollConnection)
}

/**
 * 页面骨架：Miuix Scaffold + 顶栏 + 底部栏 + 内容宽度限制。
 *
 * @param largeTitle true 时用 HyperOS 的折叠大标题（根页面），false 时用紧凑标题（二级页）。
 */
@Composable
fun FolioPageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    containerColor: Color = MiuixTheme.colorScheme.background,
    contentMaxWidth: Dp = PageContentMaxWidth,
    largeTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val behavior = MiuixScrollBehavior()
    Scaffold(
        modifier = modifier,
        topBar = {
            val nav: @Composable () -> Unit = {
                if (onBack != null) FolioBackButton(onBack)
            }
            if (largeTitle) {
                TopAppBar(
                    title = title,
                    largeTitle = title,
                    color = MiuixTheme.colorScheme.surface,
                    navigationIcon = nav,
                    actions = actions,
                    scrollBehavior = behavior,
                )
            } else {
                SmallTopAppBar(
                    title = title,
                    color = MiuixTheme.colorScheme.surface,
                    navigationIcon = nav,
                    actions = actions,
                )
            }
        },
        bottomBar = bottomBar,
        containerColor = containerColor,
    ) { padding ->
        androidx.compose.runtime.CompositionLocalProvider(LocalFolioScrollBehavior provides behavior) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()) {
                    content(padding)
                }
            }
        }
    }
}

/** 单独的顶栏（少数页面自己拼 Scaffold 时用）。 */
@Composable
fun FolioTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    largeTitle: String? = null,
    scrollBehavior: ScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val nav: @Composable () -> Unit = { if (onBack != null) FolioBackButton(onBack) }
    if (largeTitle != null) {
        TopAppBar(
            title = title,
            largeTitle = largeTitle,
            color = MiuixTheme.colorScheme.surface,
            navigationIcon = nav,
            actions = actions,
            scrollBehavior = scrollBehavior,
        )
    } else {
        SmallTopAppBar(
            title = title,
            color = MiuixTheme.colorScheme.surface,
            navigationIcon = nav,
            actions = actions,
        )
    }
}

@Composable
fun FolioBackButton(onBack: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .padding(start = 8.dp)
            .pressScale(source, pressedScale = 0.94f)
            .size(MinTouchTarget)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MiuixIcons.Useful.Back,
            contentDescription = "返回",
            modifier = Modifier.size(24.dp),
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun FolioNavIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.primary,
    showDot: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(source, pressedScale = 0.90f)
            .size(MinTouchTarget)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(22.dp),
            tint = tint,
        )
        if (showDot) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.primary),
            )
        }
    }
}

/** 顶栏上的文字按钮（「全部已读」「完成」这类）。 */
@Composable
fun FolioTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier.padding(end = 6.dp),
        enabled = enabled,
        minWidth = 0.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** 一张分组卡片：白底、16dp 圆角、两侧 16dp 外边距。 */
@Composable
fun FolioGroupCard(
    modifier: Modifier = Modifier.padding(horizontal = PageMargin),
    cornerRadius: Dp = GroupRadius,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = cornerRadius,
        insideMargin = PaddingValues(0.dp),
    ) {
        content()
    }
}

/**
 * 分组小标题。
 *
 * 直接用 Miuix 的 SmallTitle（13sp、onBackgroundVariant、28dp 左内边距），
 * 这是 HyperOS 设置页的原生形态；右侧可以挂一个数字或文字动作。
 */
@Composable
fun FolioSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    inset: Dp = PageMargin,
    topGap: Dp = SectionGap,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = inset, end = inset, top = topGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallTitle(
            text = text,
            modifier = Modifier.weight(1f),
            insideMargin = PaddingValues(0.dp),
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                maxLines = 1,
            )
        }
        if (action != null) {
            TextButton(
                text = action,
                onClick = onAction,
                minWidth = 0.dp,
                insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun FolioSectionTitle(text: String) {
    SmallTitle(text = text)
}

/** 卡片内的缩进发丝线（HyperOS 的行间分割线从左侧 16dp 起）。 */
@Composable
fun FolioCardDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth().padding(start = RowInset),
        color = MiuixTheme.colorScheme.dividerLine,
    )
}

/** 筛选胶囊：选中态用主题蓝的浅底 + 细边，未选中用填充灰。 */
@Composable
fun FolioFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val shape = G2RoundedCornerShape(ControlHeight / 2)
    Surface(
        modifier = modifier.heightIn(min = ControlHeight - 6.dp),
        shape = shape,
        color = if (selected) scheme.tertiaryContainer else scheme.secondaryContainer,
    ) {
        Box(
            Modifier
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.body2,
                color = if (selected) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun FolioLoadingRow(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = PageMargin)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
        Spacer(Modifier.size(10.dp))
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** 提示条：一行说明，负向（失败）用红，其余用主题蓝。 */
@Composable
fun FolioNotice(text: String, negative: Boolean, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    val tint = if (negative) BrandNegative else scheme.primary
    Surface(
        modifier = modifier.padding(horizontal = PageMargin).fillMaxWidth(),
        shape = G2RoundedCornerShape(GroupRadius),
        color = tint.copy(alpha = 0.10f),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(RowInset),
            style = MiuixTheme.textStyles.footnote1,
            color = tint,
        )
    }
}

@Composable
fun FolioEmptyState(
    title: String,
    message: String = "",
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val scheme = MiuixTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                    tint = scheme.primary,
                )
            }
            Spacer(Modifier.size(18.dp))
        }
        Text(
            text = title,
            style = MiuixTheme.textStyles.title4,
            color = scheme.onBackground,
        )
        if (message.isNotBlank()) {
            Spacer(Modifier.size(6.dp))
            Text(
                text = message,
                style = MiuixTheme.textStyles.body2,
                color = scheme.onBackgroundVariant,
            )
        }
        if (actionLabel != null) {
            Spacer(Modifier.size(20.dp))
            Button(onClick = onAction) {
                Text(text = actionLabel, color = scheme.onPrimary)
            }
        }
    }
}

/**
 * 分段控件。
 *
 * HyperOS 的分段控件是有轮廓（contour）的那一版：整体一颗胶囊，
 * 选中的那一段自己再变成一颗白胶囊。三档以上用它，两档也可以。
 */
@Composable
fun FolioSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    TabRowWithContour(
        tabs = options,
        selectedTabIndex = selectedIndex,
        modifier = modifier.fillMaxWidth(),
        onTabSelected = onSelect,
    )
}

/**
 * 阅读底色选择器：五个「迷你书页」方块。
 *
 * 每块内画一个用该底色正文色渲染的「文」字试样——选底色选的是正文观感，
 * 直接把观感摆出来比色块更直观；选中时右上角挂一颗主题蓝对勾角标，
 * 与书架多选的勾选徽标同一套语言。
 */
@Composable
fun FolioPaletteSelector(selectedId: String, onSelect: (String) -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        READING_PALETTES.forEach { palette ->
            val selected = selectedId == palette.id
            val shape = G2RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .clickable { onSelect(palette.id) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(shape)
                        .background(palette.bg)
                        .border(
                            width = if (selected) 2.dp else 0.5.dp,
                            color = if (selected) scheme.primary else scheme.dividerLine,
                            shape = shape,
                        ),
                ) {
                    Text(
                        text = "文",
                        modifier = Modifier.align(Alignment.Center),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1,
                    )
                    if (selected) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(scheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Useful.Confirm,
                                contentDescription = null,
                                modifier = Modifier.size(9.dp),
                                tint = scheme.onPrimary,
                            )
                        }
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = palette.label,
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
        }
    }
}

/* ------------------------------ 卡片内的行 ------------------------------ */

/** 开关行（HyperOS 的开关行右侧是开关本体，左边标题 + 说明）。 */
@Composable
fun FolioSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
) {
    SuperSwitch(
        title = title,
        summary = summary,
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
    )
}

/** 滑杆行：标题 + 右侧当前值 + 一条 HyperOS 滑杆。 */
@Composable
fun FolioSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    minValue: Float,
    maxValue: Float,
    steps: Int = 0,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = RowInset, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = valueLabel,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Slider(
            progress = value,
            onProgressChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            minValue = minValue,
            maxValue = maxValue,
        )
    }
}
