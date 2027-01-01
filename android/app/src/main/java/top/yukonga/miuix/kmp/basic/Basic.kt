package top.yukonga.miuix.kmp.basic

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider as MaterialDivider
import androidx.compose.material3.LinearProgressIndicator as MaterialLinear
import androidx.compose.material3.Slider as MaterialSlider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.VerticalDivider as MaterialVerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

class ScrollBehavior(
    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {},
)

fun MiuixScrollBehavior(): ScrollBehavior = ScrollBehavior()

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = MiuixTheme.textStyles.body1,
) {
    MaterialText(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        maxLines = maxLines,
        style = style,
    )
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = MiuixTheme.textStyles.body1,
) {
    MaterialText(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        maxLines = maxLines,
        style = style,
    )
}

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MiuixTheme.colorScheme.onSurface,
) {
    androidx.compose.material3.Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minWidth: Dp = 44.dp,
    minHeight: Dp = 44.dp,
    cornerRadius: Dp = 10.dp,
    backgroundColor: Color = Color.Transparent,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(width = minWidth, height = minHeight)
            .clip(RoundedCornerShape(cornerRadius))
            .background(backgroundColor)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

data class ButtonColors(
    val color: Color,
    val disabledColor: Color,
    val textColor: Color,
    val disabledTextColor: Color,
)

object ButtonDefaults {
    @Composable
    fun buttonColorsPrimary() = ButtonColors(
        color = MiuixTheme.colorScheme.primary,
        disabledColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.38f),
        textColor = MiuixTheme.colorScheme.onPrimary,
        disabledTextColor = MiuixTheme.colorScheme.onPrimary.copy(alpha = 0.6f),
    )

    @Composable
    fun buttonColors(
        color: Color = MiuixTheme.colorScheme.secondaryContainer,
        disabledColor: Color = color.copy(alpha = 0.38f),
        textColor: Color = MiuixTheme.colorScheme.onSurface,
        disabledTextColor: Color = textColor.copy(alpha = 0.38f),
    ) = ButtonColors(color, disabledColor, textColor, disabledTextColor)

    @Composable
    fun textButtonColors(
        color: Color = Color.Transparent,
        disabledColor: Color = Color.Transparent,
        textColor: Color = MiuixTheme.colorScheme.primary,
        disabledTextColor: Color = textColor.copy(alpha = 0.38f),
    ) = ButtonColors(color, disabledColor, textColor, disabledTextColor)
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColorsPrimary(),
    cornerRadius: Dp = 10.dp,
    minWidth: Dp = 64.dp,
    minHeight: Dp = 40.dp,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val bg = if (enabled) colors.color else colors.disabledColor
    Row(
        modifier
            .heightIn(min = minHeight)
            .widthIn(min = minWidth)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(insideMargin),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun TextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    cornerRadius: Dp = 10.dp,
    minWidth: Dp = 40.dp,
    minHeight: Dp = 40.dp,
    insideMargin: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
) {
    val tint = if (enabled) colors.textColor else colors.disabledTextColor
    Box(
        modifier
            .heightIn(min = minHeight)
            .widthIn(min = minWidth)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (enabled) colors.color else colors.disabledColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(insideMargin),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = tint, style = MiuixTheme.textStyles.button)
    }
}

object CardDefaults {
    @Composable
    fun defaultColors(color: Color = MiuixTheme.colorScheme.surface) = color
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    colors: Color = CardDefaults.defaultColors(),
    pressFeedbackType: PressFeedbackType = PressFeedbackType.None,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier
            .clip(shape)
            .background(colors)
            .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(insideMargin),
        content = content,
    )
}

@Composable
fun Surface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(0.dp),
    color: Color = MiuixTheme.colorScheme.surface,
    contentColor: Color = MiuixTheme.colorScheme.onSurface,
    border: BorderStroke? = null,
    shadowElevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .shadow(shadowElevation, shape)
            .clip(shape)
            .background(color)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) { content() }
}

@Composable
fun Scaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    containerColor: Color = MiuixTheme.colorScheme.background,
    content: @Composable (PaddingValues) -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(containerColor)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        topBar()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content(PaddingValues(0.dp))
        }
        Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            bottomBar()
        }
    }
}

@Composable
fun TopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    color: Color = MiuixTheme.colorScheme.surface,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: ScrollBehavior? = null,
) {
    Column(modifier.fillMaxWidth().background(color)) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigationIcon()
            Box(Modifier.weight(1f))
            actions()
        }
        Text(
            text = largeTitle,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            style = MiuixTheme.textStyles.title1,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SmallTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.surface,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().background(color).height(48.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigationIcon()
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MiuixTheme.textStyles.title3,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun SmallTitle(
    text: String,
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp),
) {
    Text(
        text = text,
        modifier = modifier.padding(insideMargin),
        style = MiuixTheme.textStyles.footnote1,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
fun HorizontalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 0.5.dp,
    color: Color = MiuixTheme.colorScheme.dividerLine,
) {
    MaterialDivider(modifier = modifier, thickness = thickness, color = color)
}

@Composable
fun VerticalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = 0.5.dp,
    color: Color = MiuixTheme.colorScheme.dividerLine,
) {
    MaterialVerticalDivider(modifier = modifier, thickness = thickness, color = color)
}

@Composable
fun CircularProgressIndicator(
    progress: Float? = null,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Dp = 2.dp,
    colors: ProgressIndicatorColors = ProgressIndicatorDefaults.progressIndicatorColors(),
) {
    if (progress == null) {
        androidx.compose.material3.CircularProgressIndicator(
            modifier = modifier.size(size),
            color = colors.foregroundColor,
            strokeWidth = strokeWidth,
            trackColor = colors.backgroundColor,
        )
    } else {
        androidx.compose.material3.CircularProgressIndicator(
            progress = { progress },
            modifier = modifier.size(size),
            color = colors.foregroundColor,
            strokeWidth = strokeWidth,
            trackColor = colors.backgroundColor,
        )
    }
}

data class ProgressIndicatorColors(
    val foregroundColor: Color,
    val backgroundColor: Color,
)

object ProgressIndicatorDefaults {
    @Composable
    fun progressIndicatorColors(
        foregroundColor: Color = MiuixTheme.colorScheme.primary,
        backgroundColor: Color = foregroundColor.copy(alpha = 0.16f),
    ) = ProgressIndicatorColors(foregroundColor, backgroundColor)
}

@Composable
fun LinearProgressIndicator(
    progress: Float? = null,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    colors: ProgressIndicatorColors = ProgressIndicatorDefaults.progressIndicatorColors(),
) {
    if (progress == null) {
        MaterialLinear(
            modifier = modifier.height(height),
            color = colors.foregroundColor,
            trackColor = colors.backgroundColor,
        )
    } else {
        MaterialLinear(
            progress = { progress },
            modifier = modifier.height(height),
            color = colors.foregroundColor,
            trackColor = colors.backgroundColor,
        )
    }
}

data class SliderColors(
    val foregroundColor: Color,
    val backgroundColor: Color,
)

object SliderDefaults {
    @Composable
    fun sliderColors(
        foregroundColor: Color = MiuixTheme.colorScheme.primary,
        backgroundColor: Color = MiuixTheme.colorScheme.secondaryContainer,
    ) = SliderColors(foregroundColor, backgroundColor)
}

@Composable
fun Slider(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    minValue: Float = 0f,
    maxValue: Float = 1f,
    colors: SliderColors = SliderDefaults.sliderColors(),
) {
    val span = (maxValue - minValue).takeIf { it != 0f } ?: 1f
    val fraction = ((progress - minValue) / span).coerceIn(0f, 1f)
    MaterialSlider(
        value = fraction,
        onValueChange = { onProgressChange(minValue + it * span) },
        modifier = modifier,
        colors = androidx.compose.material3.SliderDefaults.colors(
            thumbColor = colors.foregroundColor,
            activeTrackColor = colors.foregroundColor,
            inactiveTrackColor = colors.backgroundColor,
        ),
    )
}

@Composable
fun TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    labelColor: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    useLabelAsPlaceholder: Boolean = false,
    singleLine: Boolean = false,
    minLines: Int = 1,
    cornerRadius: Dp = 10.dp,
    insideMargin: DpSize = DpSize(12.dp, 12.dp),
    textStyle: TextStyle = MiuixTheme.textStyles.body1,
    leadingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(scheme.secondaryContainer)
            .padding(horizontal = insideMargin.width, vertical = insideMargin.height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingIcon?.invoke()
        Box(Modifier.weight(1f)) {
            if (value.isEmpty() && label.isNotEmpty()) {
                Text(text = label, color = labelColor, style = textStyle)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = singleLine,
                minLines = if (singleLine) 1 else minLines,
                textStyle = textStyle.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = keyboardOptions,
                visualTransformation = visualTransformation,
            )
        }
    }
}

data class TitleTint(val color: Color)

object BasicComponentDefaults {
    @Composable
    fun titleColor(color: Color = MiuixTheme.colorScheme.onSurface) = TitleTint(color)

    @Composable
    fun summaryColor(color: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary) = TitleTint(color)
}

@Composable
fun BasicComponent(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    titleColor: TitleTint = BasicComponentDefaults.titleColor(),
    summaryColor: TitleTint = BasicComponentDefaults.summaryColor(),
    leftAction: @Composable (() -> Unit)? = null,
    rightActions: @Composable (RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leftAction != null) {
            leftAction()
            Box(Modifier.size(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text = title, color = titleColor.color, style = MiuixTheme.textStyles.body1)
            if (!summary.isNullOrBlank()) {
                Text(text = summary, color = summaryColor.color, style = MiuixTheme.textStyles.footnote1)
            }
        }
        rightActions?.invoke(this)
    }
}

@Composable
fun ListPopup(
    show: MutableState<Boolean>,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!show.value) return
    Popup(onDismissRequest = {
        show.value = false
        onDismissRequest()
    }) {
        Column(
            Modifier
                .widthIn(min = 180.dp, max = 280.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MiuixTheme.colorScheme.surface)
                .border(0.5.dp, MiuixTheme.colorScheme.dividerLine, RoundedCornerShape(10.dp))
                .padding(vertical = 4.dp),
            content = content,
        )
    }
}

@Composable
fun ListPopupColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    topAppBarScrollBehavior: ScrollBehavior? = null,
    color: Color = MiuixTheme.colorScheme.primary,
    refreshTexts: List<String> = emptyList(),
    refreshTextStyle: TextStyle = MiuixTheme.textStyles.footnote2,
    content: @Composable () -> Unit,
) {
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.padding(contentPadding),
    ) { content() }
}

data class NavigationItem(
    val label: String,
    val icon: ImageVector,
)

@Composable
fun NavigationBar(
    items: List<NavigationItem>,
    selected: Int,
    onClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.surface)
            .padding(top = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { index, item ->
            val active = index == selected
            val tint = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary
            Column(
                Modifier
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onClick(index) },
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(22.dp), tint = tint)
                Text(text = item.label, color = tint, style = MiuixTheme.textStyles.footnote2)
            }
        }
    }
}

@Composable
fun DropdownMenuHost(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        items.forEachIndexed { index, label ->
            DropdownMenuItem(
                text = { Text(text = label) },
                onClick = { onSelect(index) },
            )
        }
    }
}

@Composable
fun TabRowWithContour(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.secondaryContainer)
            .padding(3.dp),
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedTabIndex
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MiuixTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onTabSelected(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = MiuixTheme.textStyles.footnote1,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                )
            }
        }
    }
}
