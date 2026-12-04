package com.folio.reader.ui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import com.folio.reader.R
import com.folio.reader.ui.GroupRadius
import com.folio.reader.ui.MinTouchTarget
import com.folio.reader.ui.PageContentMaxWidth
import com.folio.reader.ui.model.EpubModel
import com.folio.reader.ui.readingPalette
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val EPUB_HOST_TAG = "epub-host"

/**
 * EPUB 阅读页。
 *
 * 正文由 Readium 的 WebView 渲染（`EpubHostFragment` 里），
 * Compose 只负责加载态、失败提示、返回按钮，以及把 Fragment 挂进容器。
 * 这一层是 HyperOS 形态：返回键用 Miuix 的 IconButton（按下有反馈），
 * 标题走 HyperOS 的 17sp 字阶，下面一条发丝线；容器与正文完全不动。
 */
@Composable
fun EpubReaderScreen(model: EpubModel, onBack: () -> Unit) {
    val vm = model.session
    val state by vm.epub.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val palette = readingPalette(settings.themePreset)
    val activity = LocalContext.current as? FragmentActivity

    Column(Modifier.fillMaxSize().background(palette.bg)) {
        Column(
            modifier = Modifier
                .widthIn(max = PageContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .background(palette.bg)
                .statusBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth().height(MinTouchTarget)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart),
                    minWidth = MinTouchTarget,
                    minHeight = MinTouchTarget,
                    cornerRadius = GroupRadius,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Useful.Back,
                        contentDescription = "返回",
                        modifier = Modifier.size(22.dp),
                        tint = palette.accent,
                    )
                }
                Text(
                    text = state.book?.title ?: "EPUB",
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp),
                    style = MiuixTheme.textStyles.headline1,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(color = palette.line)
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = PageContentMaxWidth)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally),
        ) {
            val pageMargins = (settings.pagePadding.toFloat() / maxWidth.value)
                .coerceIn(0.02f, 0.12f)
                .toDouble()
            val book = state.book
            when {
                state.error != null -> EpubError(
                    message = state.error.orEmpty(),
                    onRetry = { book?.let(vm::openEpub) },
                    ink = palette.ink,
                    soft = palette.soft,
                )

                book == null || state.loading || activity == null -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = null,
                        size = 28.dp,
                        strokeWidth = 2.5.dp,
                        colors = ProgressIndicatorDefaults.progressIndicatorColors(
                            foregroundColor = palette.soft,
                            backgroundColor = palette.soft.copy(alpha = 0.16f),
                        ),
                    )
                }

                else -> {
                    AndroidView(
                        factory = { ctx ->
                            FragmentContainerView(ctx).apply {
                                id = R.id.epub_container
                                // post：等视图挂到窗口上再提交事务，否则找不到容器 id
                                post {
                                    installHost(
                                        activity = activity,
                                        bookId = book.id,
                                        dark = palette.isDark,
                                        initialFraction = state.initialFraction,
                                        fontSize = settings.fontSizeSp.toDouble(),
                                        lineHeight = settings.lineHeight.toDouble(),
                                        pageMargins = pageMargins,
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    DisposableEffect(book.id) {
                        onDispose { removeHost(activity) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpubError(
    message: String,
    onRetry: () -> Unit,
    ink: androidx.compose.ui.graphics.Color,
    soft: androidx.compose.ui.graphics.Color,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        // 失败页照 HyperOS 的写法：一行标题 + 一行灰色说明 + 一颗实心蓝按钮，
        // 不做插画，失败原因交给正文。
        Text(
            text = "打不开这本书",
            style = MiuixTheme.textStyles.title4,
            color = ink,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MiuixTheme.textStyles.footnote1,
            color = soft,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onRetry, colors = ButtonDefaults.buttonColorsPrimary()) {
            Text(
                text = "重试",
                style = MiuixTheme.textStyles.button,
                color = MiuixTheme.colorScheme.onPrimary,
            )
        }
    }
}

private fun installHost(
    activity: FragmentActivity,
    bookId: String,
    dark: Boolean,
    initialFraction: Double?,
    fontSize: Double,
    lineHeight: Double,
    pageMargins: Double,
) {
    val fm = activity.supportFragmentManager
    if (fm.isStateSaved || fm.findFragmentByTag(EPUB_HOST_TAG) != null) return
    runCatching {
        fm.commitNow {
            setReorderingAllowed(true)
            add(
                R.id.epub_container,
                EpubHostFragment.newInstance(
                    bookId = bookId,
                    dark = dark,
                    initialFraction = initialFraction,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    pageMargins = pageMargins,
                ),
                EPUB_HOST_TAG,
            )
        }
    }
}

private fun removeHost(activity: FragmentActivity) {
    val fm = activity.supportFragmentManager
    val host = fm.findFragmentByTag(EPUB_HOST_TAG) ?: return
    runCatching { fm.beginTransaction().remove(host).commitNowAllowingStateLoss() }
}
