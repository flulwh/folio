package top.yukonga.miuix.kmp.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 兼容层：页面仍按原来的 Miuix 名字取色和字阶，底层已经换成 Folio 纸色 token。
 * 这样书架、阅读器、设置不用一次改完所有调用点，观感却能跟桌面端对齐。
 */
@Immutable
data class Colors(
    val primary: Color,
    val onPrimary: Color,
    val primaryVariant: Color,
    val onPrimaryVariant: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val background: Color,
    val onBackground: Color,
    val onBackgroundVariant: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceSecondary: Color,
    val onSurfaceVariantSummary: Color,
    val onSurfaceVariantActions: Color,
    val disabledOnSurface: Color,
    val surfaceContainer: Color,
    val onSurfaceContainer: Color,
    val onSurfaceContainerVariant: Color,
    val surfaceContainerHigh: Color,
    val onSurfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurfaceContainerHighest: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryVariant: Color,
    val onSecondaryVariant: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val secondaryContainerVariant: Color,
    val onSecondaryContainerVariant: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val tertiaryContainerVariant: Color,
    val outline: Color,
    val dividerLine: Color,
    val windowDimming: Color,
    val error: Color = Color(0xFF9B2C2C),
    val onError: Color = Color(0xFFFAF7F1),
    val disabledOnPrimaryButton: Color = Color(0x99FAF7F1),
)

@Immutable
data class TextStyles(
    val main: TextStyle,
    val paragraph: TextStyle,
    val body1: TextStyle,
    val body2: TextStyle,
    val button: TextStyle,
    val footnote1: TextStyle,
    val footnote2: TextStyle,
    val headline1: TextStyle,
    val headline2: TextStyle,
    val subtitle: TextStyle,
    val title1: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val title4: TextStyle,
)

fun lightColorScheme(): Colors = Colors(
    primary = Color(0xFF8C4A2F),
    onPrimary = Color(0xFFFAF7F1),
    primaryVariant = Color(0xFF8C4A2F),
    onPrimaryVariant = Color(0x618C4A2F),
    primaryContainer = Color(0xFF8C4A2F),
    onPrimaryContainer = Color(0xFFFAF7F1),
    background = Color(0xFFF3EFE6),
    onBackground = Color(0xFF2A241C),
    onBackgroundVariant = Color(0xFF7A7166),
    surface = Color(0xFFFAF7F1),
    onSurface = Color(0xFF2A241C),
    surfaceVariant = Color(0xFFFAF7F1),
    onSurfaceSecondary = Color(0xCC2A241C),
    onSurfaceVariantSummary = Color(0xFF7A7166),
    onSurfaceVariantActions = Color(0xB87A7166),
    disabledOnSurface = Color(0x667A7166),
    surfaceContainer = Color(0xFFFAF7F1),
    onSurfaceContainer = Color(0xFF2A241C),
    onSurfaceContainerVariant = Color(0xFF7A7166),
    surfaceContainerHigh = Color(0xFFE7E0D2),
    onSurfaceContainerHigh = Color(0xFF7A7166),
    surfaceContainerHighest = Color(0xFFE7E0D2),
    onSurfaceContainerHighest = Color(0xFF2A241C),
    secondary = Color(0xFFE7E0D2),
    onSecondary = Color(0xFF2A241C),
    secondaryVariant = Color(0xFFE7E0D2),
    onSecondaryVariant = Color(0xB82A241C),
    secondaryContainer = Color(0xFFE7E0D2),
    onSecondaryContainer = Color(0xFF7A7166),
    secondaryContainerVariant = Color(0xFFE7E0D2),
    onSecondaryContainerVariant = Color(0xFF7A7166),
    tertiaryContainer = Color(0x1A8C4A2F),
    onTertiaryContainer = Color(0xFF8C4A2F),
    tertiaryContainerVariant = Color(0x1A8C4A2F),
    outline = Color(0x382A241C),
    dividerLine = Color(0x1F2A241C),
    windowDimming = Color(0x572A241C),
)

fun darkColorScheme(): Colors = lightColorScheme().copy(
    primary = Color(0xFFC4A48A),
    onPrimary = Color(0xFF1B1712),
    background = Color(0xFF1B1712),
    onBackground = Color(0xFFEDE6DA),
    onBackgroundVariant = Color(0xFFA3988A),
    surface = Color(0xFF26211B),
    onSurface = Color(0xFFEDE6DA),
    surfaceVariant = Color(0xFF26211B),
    onSurfaceSecondary = Color(0xCCEDE6DA),
    onSurfaceVariantSummary = Color(0xFFA3988A),
    surfaceContainer = Color(0xFF26211B),
    onSurfaceContainer = Color(0xFFEDE6DA),
    surfaceContainerHigh = Color(0xFF3A332B),
    surfaceContainerHighest = Color(0xFF3A332B),
    secondary = Color(0xFF3A332B),
    onSecondary = Color(0xFFEDE6DA),
    secondaryContainer = Color(0xFF3A332B),
    dividerLine = Color(0x3DEDE6DA),
    outline = Color(0x6BEDE6DA),
)

fun defaultTextStyles(): TextStyles = TextStyles(
    main = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    paragraph = TextStyle(fontSize = 15.sp, lineHeight = 24.sp),
    body1 = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    body2 = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    button = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    footnote1 = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    footnote2 = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    headline1 = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headline2 = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    subtitle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    title1 = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    title2 = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    title3 = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    title4 = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
)

private val LocalColors = staticCompositionLocalOf { lightColorScheme() }
private val LocalTextStyles = staticCompositionLocalOf { defaultTextStyles() }

object MiuixTheme {
    val colorScheme: Colors
        @Composable get() = LocalColors.current
    val textStyles: TextStyles
        @Composable get() = LocalTextStyles.current
}

@Composable
fun MiuixTheme(
    colors: Colors = lightColorScheme(),
    textStyles: TextStyles = defaultTextStyles(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalTextStyles provides textStyles,
        content = content,
    )
}
