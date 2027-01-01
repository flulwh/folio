package com.folio.reader.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/* ==========================================================================
   Folio 布局令牌（4dp 间距基数，与桌面端 tokens.css 对齐）
   --------------------------------------------------------------------------
   页面、卡片、控件和阅读器只从这里取尺寸。
   圆角：卡片 10dp、面板 12dp；阴影分封面 / HUD / 面板三档。
   ========================================================================== */

val PageMargin: Dp = 16.dp
val SectionGap: Dp = 24.dp
val LabelGap: Dp = 8.dp
val RowInset: Dp = 16.dp
val GroupRadius: Dp = 10.dp
val SheetPadding: Dp = 16.dp
val SheetRadius: Dp = 12.dp
val SheetDismissDistance: Dp = 96.dp
val HudRadius: Dp = 10.dp

/** 常规页面在平板 / 横屏上的最大内容宽度。 */
val PageContentMaxWidth: Dp = 840.dp
/** 封面墙允许比设置页更宽，但仍避免大屏上封面被无限拉大。 */
val LibraryContentMaxWidth: Dp = 1120.dp
/** 底部面板在宽屏上保持适合阅读和触控的宽度。 */
val SheetContentMaxWidth: Dp = 720.dp
/** 破坏性确认弹窗的最大宽度。 */
val DialogContentMaxWidth: Dp = 360.dp

/** 所有可点图标与主要动作的最小触控边长。 */
val MinTouchTarget: Dp = 44.dp
/** 筛选胶囊与紧凑按钮的统一高度。 */
val ControlHeight: Dp = 40.dp

val CoverElevation: Dp = 2.dp
val HudElevation: Dp = 4.dp
val SheetElevation: Dp = 8.dp

val ReaderColumn: Dp = 680.dp
val ReaderTopInset: Dp = 80.dp
val ReaderBottomInset: Dp = 44.dp
val ReaderControlsBottomInset: Dp = 190.dp
val ReaderErrorBottomInset: Dp = 76.dp
val ReaderErrorWithControlsOffset: Dp = 198.dp
val ReaderPagerTopInset: Dp = 36.dp
val ReaderHudHorizontalInset: Dp = 14.dp
val ReaderHudBottomInset: Dp = 10.dp
val ReaderHudHeight: Dp = 50.dp
val ReaderActionHeight: Dp = 44.dp

val ComicControlsBottomInset: Dp = 190.dp
val ComicErrorBottomInset: Dp = 18.dp
