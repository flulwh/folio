package com.folio.reader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape

/**
 * 「删掉手机上的唯一副本」确认框（T11）。
 *
 * 由 `MainActivity` 挂在导航之上，阅读器 / 漫画 / 设置页里都能弹出来。
 * 只会在 `remove-book{unique:true}` 时出现：删掉之后两端都没有这本书了，
 * 所以文案必须把后果说清楚，危险按钮用 `BrandNegative`。
 *
 * 形态是 HyperOS 的确认弹窗：28dp 圆角的白色卡片、标题 title4、说明 body2、
 * 底部一行「取消 / 删除」。
 *
 * 为什么不用 Miuix 自带的弹窗组件：它走「注册 → 宿主渲染」那套机制（0.5.2 里相关
 * 内部件还是 internal），而宿主只挂在 Scaffold 的 `popupHost` 上；本组件挂在
 * `MainActivity` 的 `Box { FolioNav(); DeviceConfirmDialog() }` 里、在 Scaffold **之外**，
 * 宿主覆盖不到它 —— 阅读页更是根本没有 Scaffold。
 * 所以这里自绘窗口级 [Dialog]：任何路由下都弹得出来，也不会被页面里的宿主画第二遍。
 */
@Composable
fun DeviceConfirmDialog(
    state: DeleteConfirmState?,
    onAnswer: (Boolean) -> Unit,
) {
    // 没有待确认请求就不组合弹窗：和原来一样，不占位、不拦返回键。
    val request = state ?: return
    val scheme = MiuixTheme.colorScheme

    Dialog(
        // 点遮罩 / 返回键都等同「取消」，不会误删。
        onDismissRequest = { onAnswer(false) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier
                    .widthIn(max = DialogContentMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                shape = G2RoundedCornerShape(28.dp),
                color = scheme.surface,
            ) {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
                    Text(
                        text = "把《${request.book.title}》从手机上删掉？",
                        style = MiuixTheme.textStyles.title4,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "手机上是唯一副本，删掉之后两端都没有这本书了。手机端会再问你一次。",
                        style = MiuixTheme.textStyles.body2,
                        color = scheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TextButton(
                            text = "取消",
                            onClick = { onAnswer(false) },
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { onAnswer(true) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(color = BrandNegative),
                        ) {
                            Text(
                                text = "删除",
                                style = MiuixTheme.textStyles.button,
                                color = scheme.onPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
