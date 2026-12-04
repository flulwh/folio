package com.folio.reader.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape

/* ==========================================================================
   底部面板宿主
   --------------------------------------------------------------------------
   面板本体（圆角、卡片底、拖拽条）按 HyperOS 的 ModalBottomSheet 形态自己拼：
   Miuix 0.5.x 还没有对外暴露 SuperBottomSheet，而四个面板（目录 / 搜索 /
   书签 / 排版）都需要同一套：下拉关闭、遮罩渐入、底部安全区。

   用 Dialog 而不是 Popup：阅读页里要盖住阅读器 HUD，而且需要吃掉返回键。
   ========================================================================== */

/** 面板最大高度：屏幕的 86%，再多就该整页了。 */
@Composable
private fun sheetMaxHeight(): Dp =
    (LocalConfiguration.current.screenHeightDp * 0.86f).dp

@Composable
fun FolioSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String? = null,
    headerActions: @Composable RowScope.() -> Unit = {},
    contentMaxWidth: Dp = SheetContentMaxWidth,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val scope = rememberCoroutineScope()
        val progress = remember { Animatable(1f) }
        var drag by remember { mutableFloatStateOf(0f) }
        val density = LocalDensity.current
        val scheme = MiuixTheme.colorScheme
        val maxH = sheetMaxHeight()

        LaunchedEffect(Unit) {
            progress.animateTo(
                0f,
                spring(
                    dampingRatio = FolioMotion.SheetDampingRatio,
                    stiffness = FolioMotion.SheetStiffness,
                ),
            )
        }
        val scrimAlpha = (1f - progress.value) * 0.32f

        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxH)
                    .graphicsLayer {
                        translationY = with(density) {
                            (maxH.toPx() * progress.value + drag).toInt().toFloat()
                        }
                    },
                shape = G2RoundedCornerShape(
                    topStart = SheetRadius,
                    topEnd = SheetRadius,
                ),
                color = scheme.surface,
                contentColor = scheme.onSurface,
            ) {
                Column(
                    Modifier
                        .navigationBarsPadding()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (drag > with(density) { SheetDismissDistance.toPx() }) {
                                        onDismiss()
                                    } else {
                                        scope.launch {
                                            progress.animateTo(
                                                0f,
                                                spring(stiffness = FolioMotion.SheetSnapStiffness),
                                            )
                                        }
                                        drag = 0f
                                    }
                                },
                                onDragCancel = { drag = 0f },
                                onVerticalDrag = { _, delta ->
                                    drag = (drag + delta).coerceAtLeast(0f)
                                },
                            )
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(scheme.dividerLine)
                        )
                    }
                    if (title != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MiuixTheme.textStyles.title4,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (subtitle != null) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = scheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            headerActions()
                        }
                    }
                    content()
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}
