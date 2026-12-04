package com.folio.reader.ui

import com.folio.reader.ui.model.FontsModel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.data.CatalogFont
import com.folio.reader.data.FontStore
import com.folio.reader.data.InstalledFont
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 字体商店（HyperOS / Miuix）。
 *
 * 二级页：紧凑顶栏 + 两张白卡片——「已安装」「字体商店」。
 * 上面那张可切换、可移除；下面那张是目录（同一份 catalog.json，与桌面端共用 id）。
 * 下载进度来自 `FontStoreUiState`，由 ViewModel 里 200ms 节流的回调推送，UI 只管画。
 */
@Composable
fun FontStoreScreen(model: FontsModel, onBack: () -> Unit) {
    val vm = model.session
    val storeState by vm.fontStore.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val scheme = MiuixTheme.colorScheme
    val context = LocalContext.current
    val store = remember { FontStore(context.filesDir) }
    // 已安装字体的 FontFamily 只算一次，别在每张卡片里读 installed.json
    val installedFamilies = remember(storeState.installed) {
        storeState.installed.associate { it.id to FontFamilies.familyOf(store.fileOf(it.id)) }
    }

    LaunchedEffect(Unit) {
        if (storeState.catalog.isEmpty() && storeState.installing.isBlank()) vm.loadFontStore()
    }

    FolioPageScaffold(
        title = "字体",
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .folioScroll()
                .verticalScroll(rememberScrollState())
                .padding(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
        ) {
            Text(
                text = "与桌面端同一份目录 · 装好即用",
                modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 10.dp),
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onBackgroundVariant,
            )

            FontGroup(title = "已安装") {
                // 「系统字体」永远在第一位：选它等于清空商店字体
                SystemFontRow(
                    active = settings.userFontId.isBlank(),
                    systemLabel = if (settings.fontFamily == "sans") "黑体" else "宋体",
                    onClick = { vm.selectUserFont("") },
                )

                if (storeState.installed.isEmpty()) {
                    FolioCardDivider()
                    FolioEmptyState(
                        title = "还没有装字体",
                        message = "下面挑一款下载，装好就能在正文里用。",
                    )
                }

                // 已安装和目录里会出现同一款字体，靠渲染位置区分即可
                storeState.installed.forEach { font ->
                    FolioCardDivider()
                    InstalledFontRow(
                        font = font,
                        family = installedFamilies[font.id],
                        active = settings.userFontId == font.id,
                        onSelect = { vm.selectUserFont(font.id) },
                        onRemove = { vm.removeFont(font.id) },
                    )
                }
            }

            FontGroup(
                title = "字体商店",
                trailing = if (storeState.loading) "刷新中…" else null,
                action = if (storeState.loading) null else "刷新",
                onAction = { vm.loadFontStore(force = true) },
            ) {
                if (storeState.error.isNotBlank()) {
                    Text(
                        text = storeState.error,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = RowInset, vertical = 14.dp),
                        style = MiuixTheme.textStyles.footnote1,
                        color = BrandNegative,
                    )
                }

                if (storeState.catalog.isEmpty() && storeState.loading) {
                    FolioLoadingRow(text = "正在获取字体目录…")
                }

                storeState.catalog.forEachIndexed { index, font ->
                    if (index > 0 || storeState.error.isNotBlank()) FolioCardDivider()
                    val installed = storeState.installed.firstOrNull { it.id == font.id }
                    CatalogFontRow(
                        font = font,
                        installed = installed,
                        family = installedFamilies[font.id],
                        installing = storeState.installing == font.id,
                        received = storeState.bytesReceived,
                        total = storeState.bytesTotal,
                        onInstall = { vm.installFont(font.id) },
                        onSelect = { vm.selectUserFont(font.id) },
                        onRemove = { vm.removeFont(font.id) },
                    )
                }
            }

            Text(
                text = when (storeState.source) {
                    "cache" -> "当前显示的是本地缓存目录，联网后会更新。字体来自各上游开源项目（OFL-1.1），只装在手机本地。"
                    "bundled" -> "当前显示的是安装包自带的目录，联网后「刷新」会更新。字体来自各上游开源项目（OFL-1.1），只装在手机本地。"
                    else -> "字体来自各上游开源项目（OFL-1.1），只装在手机本地，不上传任何数据。"
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin + 4.dp, vertical = 16.dp),
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onBackgroundVariant,
            )
        }
    }
}

/** HyperOS 的一组：小标题 + 白卡片（带可选的分组标题与右侧动作）。 */
@Composable
private fun FontGroup(
    title: String? = null,
    trailing: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) {
            FolioSectionHeader(
                text = title,
                trailing = trailing,
                action = action,
                onAction = onAction,
            )
            Spacer(Modifier.height(LabelGap))
        }
        FolioGroupCard(content = content)
    }
}

@Composable
private fun SystemFontRow(active: Boolean, systemLabel: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RowInset, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "系统字体",
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurface,
            )
            Text(
                text = "跟随设置里的「$systemLabel」",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
            )
        }
        if (active) {
            Text(
                text = "使用中",
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.primary,
            )
        }
    }
}

@Composable
private fun InstalledFontRow(
    font: InstalledFont,
    family: FontFamily?,
    active: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = RowInset, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = font.name,
                style = MiuixTheme.textStyles.body1,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${font.name} 0123 · ${formatSize(font.size)}",
                style = MiuixTheme.textStyles.body1,
                fontFamily = family ?: FontFamily.Serif,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (active) {
            Text(
                text = "使用中",
                modifier = Modifier.padding(horizontal = 6.dp),
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.primary,
            )
        }
        PlainAction(text = "移除", onClick = onRemove)
    }
}

@Composable
private fun CatalogFontRow(
    font: CatalogFont,
    installed: InstalledFont?,
    family: FontFamily?,
    installing: Boolean,
    received: Long,
    total: Long,
    onInstall: () -> Unit,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = RowInset, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = font.name,
                    style = MiuixTheme.textStyles.body1,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${font.family} · ${font.file.format.uppercase()} · ${formatSize(font.file.size)}",
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                installing -> Text(
                    text = progressLabel(received, total),
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.primary,
                )
                installed != null -> PlainAction(text = "移除", onClick = onRemove)
                else -> PlainAction(text = "安装", onClick = onInstall)
            }
        }

        if (font.description.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = font.description,
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
            )
        }

        if (font.preview.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = font.preview,
                // 没装时先用正常字体占位，装完立刻换成真字形
                style = MiuixTheme.textStyles.body1,
                fontFamily = family ?: FontFamily.Default,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when {
            installing -> {
                Spacer(Modifier.height(8.dp))
                DownloadBar(received = received, total = total)
            }
            installed != null -> {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "已安装",
                        style = MiuixTheme.textStyles.footnote1,
                        color = scheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    PlainAction(text = "使用", onClick = onSelect)
                    Spacer(Modifier.weight(1f))
                    if (font.license.spdx.isNotBlank()) {
                        Text(
                            text = font.license.spdx,
                            style = MiuixTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            else -> {
                if (font.license.spdx.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "许可：${font.license.name.ifBlank { font.license.spdx }}",
                        style = MiuixTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

/** 小号文字动作：卡片里的一枚蓝字，不占一整行。 */
@Composable
private fun PlainAction(text: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    TextButton(
        text = text,
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors().copy(
            color = scheme.surface,
            disabledColor = scheme.surface,
            textColor = scheme.primary,
            disabledTextColor = scheme.disabledOnSurface,
        ),
        minWidth = 0.dp,
        minHeight = 0.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun DownloadBar(received: Long, total: Long) {
    val scheme = MiuixTheme.colorScheme
    val fraction = if (total > 0L) (received.toFloat() / total).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(scheme.secondaryContainer),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(3.dp)
                .clip(CircleShape)
                .background(scheme.primary),
        )
    }
}

private fun progressLabel(received: Long, total: Long): String {
    if (total <= 0L) return "下载中…"
    val pct = (received * 100 / total).coerceIn(0L, 100L)
    return "$pct%"
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1048576L -> String.format("%.1f MB", bytes / 1048576.0)
    bytes < 1024L -> "$bytes B"
    else -> "${bytes / 1024} KB"
}
