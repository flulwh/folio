package com.folio.reader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme as materialDark
import androidx.compose.material3.lightColorScheme as materialLight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.defaultTextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/* ==========================================================================
   Folio · 纸色主题
   --------------------------------------------------------------------------
   与桌面端 tokens.css 同一套：暖纸、墨色、一个皮革强调色。
   间距 4dp 基数，字阶 28 / 22 / 17 / 15 / 14 / 13 / 12 / 11，圆角 10dp。
   ========================================================================== */

/* ------------------------------ 基础色板 ------------------------------ */

/** 主墨色：正文与深色底。 */
val BrandInk = Color(0xFF2A241C)
/** 主纸色：浅色底与深色底上的文字。 */
val BrandPaper = Color(0xFFFAF7F1)
/** 次级文字灰。 */
val BrandGray = Color(0xFF7A7166)
/** 浅填充底：输入框、未被选中的胶囊。 */
val BrandFill = Color(0xFFE7E0D2)
/** 强调色：皮革棕，与桌面端 paper 主题一致。 */
val BrandAccent = Color(0xFF8C4A2F)
/** 夜间底上的强调色要抬亮一档，才够对比。 */
val BrandAccentDark = Color(0xFFC4A48A)
/** 失败状态：只给「失败 / 内容不一致」这一种语义用。 */
val BrandNegative = Color(0xFF9B2C2C)

/* --------------------------- 沉浸式阅读遮罩 --------------------------- */

/**
 * 阅读器浮层的底色。
 *
 * 4.11 之前这里是三段：顶部渐变、底部渐变各一个常量。漫画阅读器的顶栏改成
 * 和小说一致的浮动圆角卡片之后，两个渐变常量就没有使用者了，只留这一个实色底。
 */
val ScrimBar = Color(0xCC000000)

/** 阅读底色预设（同时决定阅读器与整个 App 的明暗）。 */
@Immutable
data class ReadingPalette(
    val id: String,
    val label: String,
    val bg: Color,
    val ink: Color,
    val soft: Color,
    val isDark: Boolean,
    /** 用户自选的主题色；null = 用这套纸色自带的澎湃蓝。 */
    val accentOverride: Color? = null,
) {
    val line: Color get() = ink.copy(alpha = if (isDark) 0.24f else 0.14f)
    val lineStrong: Color get() = ink.copy(alpha = if (isDark) 0.42f else 0.28f)

    /**
     * 强调色。
     *
     * 存档里只存「浅色版」的一个 ARGB：夜间底上要抬亮一档，所以命中预设时
     * 换成同一个色相的 dark 变体，而不是直接把浅色糊到深灰卡片上。
     */
    val accent: Color
        get() {
            val override = accentOverride ?: return if (isDark) BrandAccentDark else BrandAccent
            if (!isDark) return override
            return ACCENT_PRESETS.firstOrNull { it.light == override }?.dark ?: override
        }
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
        !isDark && id == "paper" -> Color(0xFFF3EFE6)
        !isDark && id == "cream" -> Color(0xFFFFFDF8)
        !isDark -> BrandPaper
        id == "night" -> Color(0xFF1B1712)
        else -> Color(0xFF26211B)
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
    bg = Color(0xFFF3EFE6),
    ink = BrandInk,
    soft = Color(0xFF7A7166),
    isDark = false,
)

private val PAPER_PALETTE = ReadingPalette(
    id = "paper",
    label = "纸白",
    bg = BrandPaper,
    ink = BrandInk,
    soft = Color(0xFF7A7166),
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

/* --------------------------------- 主题色 --------------------------------- */

/**
 * 主题色预设。
 *
 * `light` / `dark` 分开给：同一个色相在夜间底上要抬亮一档，否则压在深灰卡片上
 * 对比度不够（澎湃蓝就是这么给的 #3482FF / #5B9BFF）。
 */
@Immutable
data class AccentPreset(
    val id: String,
    val label: String,
    val light: Color,
    val dark: Color,
) {
    fun color(isDark: Boolean): Color = if (isDark) dark else light
}

val ACCENT_PRESETS: List<AccentPreset> = listOf(
    AccentPreset("blue", "皮革", BrandAccent, BrandAccentDark),
    AccentPreset("teal", "青碧", Color(0xFF00A9A5), Color(0xFF3FC9C4)),
    AccentPreset("green", "苍绿", Color(0xFF2E9E5B), Color(0xFF54C77F)),
    AccentPreset("purple", "云紫", Color(0xFF7A5AF8), Color(0xFF9B84FF)),
    AccentPreset("orange", "琥珀", Color(0xFFE87D2B), Color(0xFFF2A05B)),
    AccentPreset("rose", "绯红", Color(0xFFE0455E), Color(0xFFF2727F)),
)

/**
 * 4.10 及更早存下来的主题色默认值（一个暗红），只在同步给桌面端时用过。
 *
 * 用户从没主动选过主题色的人，`accent` 就是这个值；不能拿它当真去染界面，
 * 否则升级上来的人会突然看到一个红色的 App。
 */
const val LegacyAccentArgb: Long = 0xFFC4251CL

/** 把存档里的 ARGB 翻译成实际要用的强调色；null = 跟随纸色自带的澎湃蓝。 */
fun customAccentColor(argb: Long): Color? {
    val value = argb and 0xFFFFFFFFL
    if (value == 0L || value == LegacyAccentArgb) return null
    return Color(value.toInt())
}

/** 当前主题色在界面上显示的名字（设置页那一行右侧的文字）。 */
fun accentLabel(argb: Long, palette: ReadingPalette): String {
    val custom = customAccentColor(argb) ?: return "跟随纸色"
    val hit = ACCENT_PRESETS.firstOrNull {
        it.light == custom || it.dark == custom
    }
    return hit?.label ?: "自定义"
}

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
    accentArgb: Long = LegacyAccentArgb,
    content: @Composable () -> Unit,
) {
    val base = readingPalette(preset)
    val override = remember(accentArgb) { customAccentColor(accentArgb) }
    val palette = remember(base, override) { base.copy(accentOverride = override) }
    val colors = remember(palette) { folioColorScheme(palette) }
    val textStyles = remember(palette.isDark) { defaultTextStyles() }
    val material = if (palette.isDark) {
        materialDark(
            primary = palette.accent,
            onPrimary = BrandInk,
            background = palette.page,
            surface = palette.card,
            onBackground = palette.ink,
            onSurface = palette.ink,
        )
    } else {
        materialLight(
            primary = palette.accent,
            onPrimary = BrandPaper,
            background = palette.page,
            surface = palette.card,
            onBackground = palette.ink,
            onSurface = palette.ink,
        )
    }
    MaterialTheme(colorScheme = material) {
        MiuixTheme(colors = colors, textStyles = textStyles) {
            CompositionLocalProvider(LocalReadingPalette provides palette) {
                content()
            }
        }
    }
}
