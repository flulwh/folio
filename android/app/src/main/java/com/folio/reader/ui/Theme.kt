package com.folio.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/* ==========================================================================
   Folio · HyperOS 皮肤（Miuix）
   --------------------------------------------------------------------------
   组件、动效、圆角、字阶全部交给 Miuix（小米澎湃 OS 同款 Compose 组件库，
   KSU / KernelSU 管理器用的就是这套），这里只做两件事：

   1. 把「阅读底色预设」翻译成 Miuix 的语义色板
      background（页面底）/ surface（卡片）/ secondaryContainer（输入框、开关槽）
      / dividerLine（发丝线）/ primary（强调色）
   2. 保留阅读器专属的墨色与纸色

   与 4.x 的 Cupertino 皮肤相比，观感差异是刻意的：
   - 圆角更大更「软」（卡片 16dp，胶囊 50%），不再是 iOS 的 10dp
   - 强调色换成澎湃蓝 #3482FF，不再是 iOS 的 systemBlue
   - 层级靠 surface / surfaceContainer 两档灰阶拉开，不靠阴影
   - 字阶用 HyperOS 的 32 / 24 / 20 / 17 / 16 / 14 / 13 / 11
   ========================================================================== */

/* ------------------------------ 基础色板 ------------------------------ */

/** 主墨色：正文与深色底。 */
val BrandInk = Color(0xFF000000)
/** 主纸色：浅色底与深色底上的文字。 */
val BrandPaper = Color(0xFFFFFFFF)
/** 次级文字灰。 */
val BrandGray = Color(0xFF8C93B0)
/** 浅填充底：输入框、未被选中的胶囊。 */
val BrandFill = Color(0xFFF0F0F0)
/** 强调色：澎湃蓝（HyperOS primary）。 */
val BrandAccent = Color(0xFF3482FF)
/** 夜间底上的强调色要抬亮一档，才够对比。 */
val BrandAccentDark = Color(0xFF5B9BFF)
/** 失败状态：只给「失败 / 内容不一致」这一种语义用。 */
val BrandNegative = Color(0xFFFF4D4F)

/* --------------------------- 沉浸式阅读遮罩 --------------------------- */

/** 漫画 / 图片阅读器顶栏的渐变起色：压住状态栏与返回键，让它们始终可读。 */
val ScrimTop = Color(0xE6000000)
/** 底栏渐变终色，比顶栏更实一点，保证进度条与页码可读。 */
val ScrimBottom = Color(0xF2000000)
/** 没有渐变的提示条底色（翻话失败等）。 */
val ScrimBar = Color(0xCC000000)

/** 模态遮罩：跟 Miuix 的 windowDimming 同源。 */
val ModalScrim = Color(0x4D000000)

/** 阅读底色预设（同时决定阅读器与整个 App 的明暗）。 */
@Immutable
data class ReadingPalette(
    val id: String,
    val label: String,
    val bg: Color,
    val ink: Color,
    val soft: Color,
    val isDark: Boolean,
) {
    val line: Color get() = ink.copy(alpha = if (isDark) 0.24f else 0.14f)
    val lineStrong: Color get() = ink.copy(alpha = if (isDark) 0.42f else 0.28f)
    val accent: Color get() = if (isDark) BrandAccentDark else BrandAccent
    /** 蓝底足够深，上面压白字。 */
    val accentInk: Color get() = BrandPaper
    val accentSoft: Color get() = accent.copy(alpha = if (isDark) 0.24f else 0.12f)

    /**
     * 卡片底。
     *
     * 浅色底上卡片是纯白（页面底 #F7F7F7 压白卡片），纸白底则反过来用微灰卡片，
     * 否则白底 + 白卡就彻底没层级了。夜间底按石墨 / 纯黑两档给两种深灰。
     */
    val card: Color get() = when {
        !isDark && id == "paper" -> Color(0xFFF5F6F8)
        !isDark && id == "cream" -> Color(0xFFFFFDF8)
        !isDark -> BrandPaper
        id == "night" -> Color(0xFF1B1B1B)
        else -> Color(0xFF262626)
    }

    /** 比卡片再高一层：输入框、开关槽、未选中的胶囊。 */
    val fill: Color get() = when {
        isDark -> Color(0xFF3A3A3A)
        id == "cream" -> Color(0xFFF0EAE0)
        else -> BrandFill
    }

    /** 页面底：比卡片低一层。 */
    val page: Color get() = bg
}

private val WHITE_PALETTE = ReadingPalette(
    id = "white",
    label = "浅色",
    bg = Color(0xFFF7F7F7),
    ink = BrandInk,
    soft = Color(0xFF8C8C8C),
    isDark = false,
)

private val PAPER_PALETTE = ReadingPalette(
    id = "paper",
    label = "纸白",
    bg = BrandPaper,
    ink = BrandInk,
    soft = Color(0xFF8C8C8C),
    isDark = false,
)

private val CREAM_PALETTE = ReadingPalette(
    id = "cream",
    label = "米色",
    bg = Color(0xFFF7F3EC),
    ink = Color(0xFF1C1B18),
    soft = Color(0xFF79736A),
    isDark = false,
)

private val GRAPHITE_PALETTE = ReadingPalette(
    id = "graphite",
    label = "石墨",
    bg = Color(0xFF1B1B1B),
    ink = Color(0xFFEDEDED),
    soft = Color(0xFF9A9A9A),
    isDark = true,
)

private val NIGHT_PALETTE = ReadingPalette(
    id = "night",
    label = "夜间",
    bg = BrandInk,
    ink = Color(0xFFE6E6E6),
    soft = Color(0xFF8F8F8F),
    isDark = true,
)

/** 顺序即视觉顺序：从最亮到最暗，排版弹层里横向铺开。 */
val READING_PALETTES: List<ReadingPalette> = listOf(
    WHITE_PALETTE,
    PAPER_PALETTE,
    CREAM_PALETTE,
    GRAPHITE_PALETTE,
    NIGHT_PALETTE,
)

fun readingPalette(id: String?): ReadingPalette =
    READING_PALETTES.firstOrNull { it.id == id } ?: WHITE_PALETTE

/** 当前生效的纸色，组件与阅读器共用。 */
val LocalReadingPalette = staticCompositionLocalOf { WHITE_PALETTE }

/* ------------------------------- 栏与圆角 ------------------------------- */

/**
 * 顶栏底色。
 *
 * Miuix 的 TopAppBar 默认取 background（页面底），滚动后不会变色；
 * 这里显式用卡片白，让「页面灰底 → 卡片白顶栏」的层级和 HyperOS 设置页一致。
 */
@Composable
fun folioTopBarColor(): Color = MiuixTheme.colorScheme.surface

/** 顶栏 / 底栏统一的发丝线。 */
@Composable
fun folioDividerColor(): Color = MiuixTheme.colorScheme.dividerLine

/* --------------------------------- 主题 --------------------------------- */

/**
 * 把纸色预设映射到 Miuix 语义色板。
 *
 * 只覆盖组件真正会读的槽位（卡片、行、开关、输入框、分割线），
 * 其余（disabledXxx、windowDimming 等）沿用 Miuix 自带的一套，
 * 免得几十个槽位各写一遍还互相打架。
 */
fun folioColorScheme(palette: ReadingPalette): Colors {
    val base = if (palette.isDark) darkColorScheme() else lightColorScheme()
    val accent = palette.accent
    val card = palette.card
    val fill = palette.fill
    val ink = palette.ink
    val soft = palette.soft
    return base.copy(
        // 强调色：澎湃蓝
        primary = accent,
        onPrimary = BrandPaper,
        primaryVariant = accent,
        onPrimaryVariant = accent.copy(alpha = 0.38f),
        primaryContainer = accent,
        onPrimaryContainer = BrandPaper,

        // 页面底
        background = palette.page,
        onBackground = ink,
        onBackgroundVariant = soft,

        // 卡片
        surface = card,
        onSurface = ink,
        surfaceVariant = card,
        onSurfaceSecondary = ink.copy(alpha = 0.80f),
        onSurfaceVariantSummary = soft,
        onSurfaceVariantActions = soft.copy(alpha = 0.72f),
        disabledOnSurface = soft.copy(alpha = 0.40f),

        // 分组底（顶栏、底部导航、列表容器）
        surfaceContainer = card,
        onSurfaceContainer = ink,
        onSurfaceContainerVariant = soft,
        surfaceContainerHigh = fill,
        onSurfaceContainerHigh = soft,
        surfaceContainerHighest = fill,
        onSurfaceContainerHighest = ink,

        // 填充：输入框、开关槽、未选中胶囊
        secondary = fill,
        onSecondary = ink,
        secondaryVariant = fill,
        onSecondaryVariant = ink.copy(alpha = 0.72f),
        secondaryContainer = fill,
        onSecondaryContainer = soft,
        secondaryContainerVariant = fill,
        onSecondaryContainerVariant = soft,

        // 选中态底色（分段控件、搜索建议）
        tertiaryContainer = palette.accentSoft,
        onTertiaryContainer = accent,
        tertiaryContainerVariant = palette.accentSoft,

        // 线
        outline = palette.lineStrong,
        dividerLine = palette.line,
        windowDimming = Color.Black.copy(alpha = 0.30f),
    )
}

@Composable
fun FolioTheme(
    preset: String,
    content: @Composable () -> Unit,
) {
    val palette = readingPalette(preset)
    val colors = remember(palette) { folioColorScheme(palette) }
    val textStyles = remember(palette.isDark) { defaultTextStyles() }
    MiuixTheme(colors = colors, textStyles = textStyles) {
        CompositionLocalProvider(LocalReadingPalette provides palette) {
            content()
        }
    }
}

/** 页面最大内容宽度（平板 / 横屏上别把一行拉到 1200dp）。 */
val FolioContentMaxWidth: Dp = 840.dp
