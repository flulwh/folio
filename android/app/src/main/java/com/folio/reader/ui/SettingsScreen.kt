package com.folio.reader.ui

import com.folio.reader.ui.model.SettingsModel

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.data.ConnectionState
import com.folio.reader.data.SettingsStore
import com.folio.reader.net.Notice
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.extra.SuperArrow
import androidx.compose.ui.graphics.toArgb
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Confirm
import top.yukonga.miuix.kmp.utils.G2RoundedCornerShape
import top.yukonga.miuix.kmp.extra.SuperDropdown
import top.yukonga.miuix.kmp.extra.SuperSwitch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale
import kotlin.math.roundToInt

/** 漫画阅读方向两档。 */
private val DirectionChoices = listOf(
    "竖向" to SettingsStore.COMIC_VERTICAL,
    "横向" to SettingsStore.COMIC_HORIZONTAL,
)

/** 自动滚动速度四档，下标即 `SettingsStore.AUTO_SCROLL_SPEEDS` 的档位。 */
private val AutoScrollChoices = listOf("慢", "稳", "快", "疾")

/**
 * 设置页（HyperOS / Miuix）。
 *
 * 形态是小米澎湃 OS 设置页的那一套：折叠大标题 → 分组小标题 → 白卡片，
 * 卡片里一行一件事（开关行 / 箭头行 / 下拉行 / 滑杆行），行与行之间一条
 * 从左侧 16dp 起的发丝线，一组最后一行下面不画线。
 *
 * 九组：连接 / 同步 / 排版 / 翻页 / 外观 / 本机 / 书籍下载 / 公告 / 作者。
 * 只有「排版预览」「底色选择」「连接动作」「诊断信息」是自绘内容块。
 */
@Composable
fun SettingsScreen(
    model: SettingsModel,
    onBack: (() -> Unit)?,
    onOpenSyncStatus: () -> Unit,
    onOpenFontStore: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenNotices: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
) {
    val vm = model.session
    val state by vm.settingsState.collectAsStateWithLifecycle()
    val shelf by vm.shelf.collectAsStateWithLifecycle()
    val update by vm.updateState.collectAsStateWithLifecycle()
    val notices by vm.noticeState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    var showDiagnostics by remember { mutableStateOf(false) }
    // 主题色面板：点「主题色」那一行打开，选完即关。
    var accentSheet by remember { mutableStateOf(false) }
    val palette = LocalReadingPalette.current

    var urlText by remember { mutableStateOf(state.serverUrl) }
    var tokenText by remember { mutableStateOf(state.token) }
    LaunchedEffect(state.serverUrl) {
        if (state.serverUrl != urlText) urlText = state.serverUrl
    }
    LaunchedEffect(state.token) {
        if (state.token != tokenText) tokenText = state.token
    }

    FolioPageScaffold(
        title = "设置",
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        bottomBar = bottomBar,
        largeTitle = true,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().folioScroll(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            /* ---------------- 连接 ---------------- */
            item("connect") {
                Reveal(index = 0) {
                    FolioSectionHeader(text = "连接")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        TextField(
                            value = urlText,
                            onValueChange = {
                                urlText = it
                                vm.updateServerUrl(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = RowInset, vertical = 6.dp),
                            insideMargin = DpSize(14.dp, 14.dp),
                            cornerRadius = 12.dp,
                            label = "服务器地址",
                            useLabelAsPlaceholder = true,
                            textStyle = MiuixTheme.textStyles.body1,
                            singleLine = true,
                        )
                        TextField(
                            value = tokenText,
                            onValueChange = {
                                tokenText = it
                                vm.updateToken(it)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = RowInset, vertical = 6.dp),
                            insideMargin = DpSize(14.dp, 14.dp),
                            cornerRadius = 12.dp,
                            label = "访问码（桌面端「设置 → 网络」）",
                            useLabelAsPlaceholder = true,
                            textStyle = MiuixTheme.textStyles.body1,
                            singleLine = true,
                        )
                        FolioCardDivider()
                        ConnectionActions(
                            state = state,
                            onTest = { vm.testConnection() },
                            onCancel = { vm.cancelDiscover() },
                            onDisconnect = { vm.disconnect() },
                            onDiscover = { vm.discover { } },
                        )
                        FolioCardDivider()
                        if (state.discovered.isNotEmpty()) {
                            state.discovered.forEach { url ->
                                DiscoveredRow(
                                    url = url,
                                    onClick = {
                                        urlText = url
                                        vm.updateServerUrl(url)
                                    },
                                )
                                FolioCardDivider()
                            }
                        } else {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = RowInset, vertical = 14.dp),
                            ) {
                                Text(
                                    text = "桌面端要开着「局域网面板」；端口在桌面端「设置 → 网络」里。",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = scheme.onSurfaceVariantSummary,
                                )
                            }
                            FolioCardDivider()
                        }
                        SuperArrow(
                            title = "同步状态",
                            summary = "逐本查看",
                            onClick = onOpenSyncStatus,
                        )
                    }
                }
            }

            /* ---------------- 同步 ---------------- */
            item("sync") {
                Reveal(index = 1) {
                    FolioSectionHeader(text = "同步")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        SuperSwitch(
                            title = "自动同步",
                            summary = "连上桌面端时自动对齐书架与进度",
                            checked = state.autoSync,
                            onCheckedChange = vm::updateAutoSync,
                        )
                        FolioCardDivider()
                        SuperSwitch(
                            title = "自动上传 20MB 以内的书",
                            summary = "更大的书等你点「下载到手机」",
                            checked = state.autoTransferUnder20MB,
                            onCheckedChange = vm::updateAutoTransfer,
                        )
                        FolioCardDivider()
                        SuperSwitch(
                            title = "仅在 Wi-Fi 下传输",
                            summary = "按流量计费的网络里打开它",
                            checked = state.wifiOnly,
                            onCheckedChange = vm::updateWifiOnly,
                        )
                        FolioCardDivider()
                        SuperSwitch(
                            title = "未连接时隐藏在线书",
                            summary = "免得点进去只看到一句报错",
                            checked = state.hideRemoteWhenOffline,
                            onCheckedChange = vm::updateHideRemote,
                        )
                        FolioCardDivider()
                        SuperArrow(
                            title = if (shelf.syncing) "同步中…" else "立即同步",
                            summary = lastSyncLabel(state.lastSyncAt),
                            enabled = !shelf.syncing,
                            onClick = { if (!shelf.syncing) vm.syncNow() },
                        )
                        if (state.conflictCount > 0) {
                            FolioCardDivider()
                            SuperArrow(
                                title = "${state.conflictCount} 处冲突",
                                summary = "同名不同内容，需要你选保留哪一版",
                                titleColor = BasicComponentDefaults.titleColor(color = scheme.primary),
                                onClick = onOpenSyncStatus,
                            )
                        }
                    }
                }
            }

            /* ---------------- 排版 ---------------- */
            item("typeset") {
                Reveal(index = 2) {
                    FolioSectionHeader(text = "排版")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = RowInset, vertical = 14.dp),
                        ) {
                            ReadingPreview(state)
                        }
                        FolioCardDivider()
                        FolioSliderRow(
                            title = "字号",
                            valueLabel = "${state.fontSizeSp.roundToInt()}sp",
                            value = state.fontSizeSp.coerceIn(12f, 32f),
                            onValueChange = vm::updateFontSize,
                            minValue = 12f,
                            maxValue = 32f,
                        )
                        FolioCardDivider()
                        FolioSliderRow(
                            title = "行距",
                            valueLabel = String.format(Locale.US, "%.2f×", state.lineHeight),
                            value = state.lineHeight.coerceIn(1.3f, 2.4f),
                            onValueChange = vm::updateLineHeight,
                            minValue = 1.3f,
                            maxValue = 2.4f,
                        )
                        FolioCardDivider()
                        FolioSliderRow(
                            title = "字距",
                            valueLabel = String.format(Locale.US, "%.3f em", state.letterSpacingEm),
                            value = state.letterSpacingEm.coerceIn(0f, 0.12f),
                            onValueChange = vm::updateLetterSpacing,
                            minValue = 0f,
                            maxValue = 0.12f,
                        )
                        FolioCardDivider()
                        FolioSliderRow(
                            title = "段距",
                            valueLabel = String.format(Locale.US, "%.2f×", state.paragraphSpacing),
                            value = state.paragraphSpacing.coerceIn(0f, 2f),
                            onValueChange = vm::updateParagraphSpacing,
                            minValue = 0f,
                            maxValue = 2f,
                        )
                        FolioCardDivider()
                        FolioSliderRow(
                            title = "页边距",
                            valueLabel = "${state.pagePadding}dp",
                            value = state.pagePadding.toFloat().coerceIn(12f, 48f),
                            onValueChange = { vm.updatePagePadding(it.roundToInt()) },
                            minValue = 12f,
                            maxValue = 48f,
                        )
                        FolioCardDivider()
                        SuperSwitch(
                            title = "首行缩进",
                            summary = "每段首行缩进两个字符",
                            checked = state.firstLineIndent,
                            onCheckedChange = vm::updateFirstLineIndent,
                        )
                        FolioCardDivider()
                        SuperDropdown(
                            items = listOf("宋体", "黑体"),
                            selectedIndex = if (state.fontFamily == SettingsStore.FONT_SANS) 1 else 0,
                            title = "系统字体",
                            onSelectedIndexChange = { index ->
                                vm.selectUserFont("")
                                vm.updateFontFamily(
                                    if (index == 1) SettingsStore.FONT_SANS else SettingsStore.FONT_SERIF
                                )
                            },
                        )
                        FolioCardDivider()
                        SuperArrow(
                            title = "字体商店",
                            summary = "开源中文字体，与桌面端同一份目录",
                            onClick = onOpenFontStore,
                        )
                    }
                }
            }

            /* ---------------- 翻页 ---------------- */
            item("paging") {
                Reveal(index = 3) {
                    FolioSectionHeader(text = "翻页")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        SuperDropdown(
                            items = listOf("上下滚动", "左右翻页"),
                            selectedIndex = if (state.readingMode == SettingsStore.MODE_PAGED) 1 else 0,
                            title = "阅读方式",
                            onSelectedIndexChange = {
                                vm.updateReadingMode(
                                    if (it == 1) SettingsStore.MODE_PAGED else SettingsStore.MODE_SCROLL
                                )
                            },
                        )
                        FolioCardDivider()
                        SuperDropdown(
                            items = AutoScrollChoices,
                            selectedIndex = state.autoScrollSpeed.coerceIn(0, AutoScrollChoices.lastIndex),
                            title = "自动滚动",
                            onSelectedIndexChange = vm::updateAutoScrollSpeed,
                        )
                        FolioCardDivider()
                        SuperDropdown(
                            items = DirectionChoices.map { it.first },
                            selectedIndex = DirectionChoices
                                .indexOfFirst { it.second == state.comicDirection }
                                .coerceAtLeast(0),
                            title = "漫画方向",
                            onSelectedIndexChange = { index ->
                                vm.updateComicDirection(DirectionChoices[index].second)
                            },
                        )
                        FolioCardDivider()
                        SuperSwitch(
                            title = "保持常亮",
                            summary = "阅读时不熄屏",
                            checked = state.keepScreenOn,
                            onCheckedChange = vm::updateKeepScreenOn,
                        )
                    }
                }
            }

            /* ---------------- 外观 ---------------- */
            item("appearance") {
                Reveal(index = 4) {
                    FolioSectionHeader(text = "外观")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = RowInset, vertical = 16.dp),
                        ) {
                            FolioPaletteSelector(
                                selectedId = state.themePreset,
                                onSelect = vm::updateThemePreset,
                            )
                        }
                        FolioCardDivider()
                        SuperArrow(
                            title = "主题色",
                            summary = "按钮、开关、进度条的强调色",
                            rightText = accentLabel(state.accent, palette),
                            onClick = { accentSheet = true },
                        )
                    }
                }
            }

            /* ---------------- 本机 ---------------- */
            item("local") {
                Reveal(index = 5) {
                    FolioSectionHeader(text = "本机")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        ValueRow(title = "本机正文", value = formatSize(state.localBytes))
                        FolioCardDivider()
                        ValueRow(title = "内存缓存", value = formatSize(state.memoryBytes))
                        FolioCardDivider()
                        ValueRow(
                            title = "磁盘缓存",
                            value = if (state.cacheIsZero) "0 B ✓" else formatSize(state.cacheBytes),
                            valueColor = if (state.cacheIsZero) scheme.primary else null,
                        )
                        FolioCardDivider()
                        SuperArrow(
                            title = "清空内存缓存",
                            summary = "3.0 起正文不留磁盘副本",
                            onClick = { vm.clearMemoryCache() },
                        )
                        FolioCardDivider()
                        ValueRow(title = "本机版本", value = state.appVersion)
                        FolioCardDivider()
                        SuperArrow(
                            title = if (update.checking) "检查中…" else "检查更新",
                            summary = updateCaptionOf(update),
                            summaryColor = if (update.error.isNotBlank()) {
                                BasicComponentDefaults.summaryColor(color = BrandNegative)
                            } else {
                                BasicComponentDefaults.summaryColor()
                            },
                            enabled = !update.checking,
                            onClick = { vm.checkUpdate() },
                        )
                        if (update.hasUpdate) {
                            val downloadUrl = update.apkUrl.ifBlank { update.releaseUrl }
                            FolioCardDivider()
                            SuperArrow(
                                title = "下载 v${update.latestVersion}",
                                summary = update.notes.lineSequence()
                                    .firstOrNull { it.isNotBlank() }
                                    ?.trim()
                                    ?.take(60)
                                    .orEmpty(),
                                titleColor = BasicComponentDefaults.titleColor(color = scheme.primary),
                                enabled = downloadUrl.isNotBlank(),
                                onClick = { openInBrowser(context, downloadUrl) },
                            )
                        }
                        FolioCardDivider()
                        ValueRow(
                            title = "桌面端",
                            value = state.serverVersion.ifBlank { "未连接" },
                        )
                        FolioCardDivider()
                        SuperArrow(
                            title = "诊断信息",
                            summary = state.connectionDetail.ifBlank { "还没有连过桌面端" },
                            rightText = if (showDiagnostics) "收起" else "展开",
                            onClick = { showDiagnostics = !showDiagnostics },
                        )
                        if (showDiagnostics) {
                            FolioCardDivider()
                            DiagnosticsRow(state)
                        }
                    }
                    val message = state.message ?: shelf.message
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(LabelGap))
                        FolioNotice(text = message, negative = false)
                    }
                }
            }

            /* ---------------- 书籍下载 ---------------- */
            item("sources") {
                Reveal(index = 6) {
                    FolioSectionHeader(text = "书籍下载")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        SuperArrow(
                            title = "书籍下载",
                            summary = "奇书网公开 TXT，下载到本机离线阅读",
                            onClick = onOpenSources,
                        )
                    }
                }
            }

            /* ---------------- 公告 ---------------- */
            item("notices") {
                Reveal(index = 7) {
                    FolioSectionHeader(text = "公告")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        SuperArrow(
                            title = "公告中心",
                            summary = when {
                                notices.loading -> "正在读取公告…"
                                notices.error.isNotBlank() -> notices.error
                                notices.notices.isEmpty() -> "暂时没有公告"
                                notices.unreadCount > 0 ->
                                    "${notices.unreadCount} 条未读 · 共 ${notices.notices.size} 条"

                                else -> "全部已读 · 共 ${notices.notices.size} 条"
                            },
                            onClick = onOpenNotices,
                        )
                        if (notices.unreadCount > 0) {
                            FolioCardDivider()
                            SuperArrow(
                                title = "全部已读",
                                summary = "把当前公告全部标为已读",
                                titleColor = BasicComponentDefaults.titleColor(color = scheme.primary),
                                onClick = { vm.markAllNoticesRead() },
                            )
                        }
                    }
                }
            }

            /* ---------------- 作者 ---------------- */
            item("author") {
                Reveal(index = 8) {
                    FolioSectionHeader(text = "作者")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        ValueRow(title = "作者", value = "flulwh")
                        FolioCardDivider()
                        ValueRow(title = "贡献者", value = "Folio contributors")
                        FolioCardDivider()
                        SuperArrow(
                            title = "GitHub 主页",
                            summary = "github.com/flulwh",
                            titleColor = BasicComponentDefaults.titleColor(color = scheme.primary),
                            onClick = { openInBrowser(context, "https://github.com/flulwh") },
                        )
                        FolioCardDivider()
                        SuperArrow(
                            title = "项目仓库",
                            summary = "github.com/flulwh/folio",
                            titleColor = BasicComponentDefaults.titleColor(color = scheme.primary),
                            onClick = { openInBrowser(context, "https://github.com/flulwh/folio") },
                        )
                        FolioCardDivider()
                        ValueRow(title = "开源许可", value = "MIT")
                    }
                    Spacer(Modifier.height(SectionGap))
                }
            }
        }
    }

    if (accentSheet) {
        AccentSheet(
            current = state.accent,
            onPick = vm::updateAccent,
            onDismiss = { accentSheet = false },
        )
    }
}

/* ---------------- 主题色面板 ---------------- */

/**
 * 主题色选择：六个预设 + 「跟随纸色」。
 *
 * 存档里只存浅色版的 ARGB（见 `ReadingPalette.accent`），夜间底上自动换同色相的
 * 亮一档变体，所以这里展示用 `preset.color(isDark)`、回写用 `preset.light`。
 */
@Composable
private fun AccentSheet(current: Long, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val palette = LocalReadingPalette.current
    val scheme = MiuixTheme.colorScheme
    val stored = customAccentColor(current)
    FolioSheet(onDismiss = onDismiss, title = "主题色", subtitle = "只影响这个 App，不改系统设置") {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SheetPadding, vertical = 6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ACCENT_PRESETS.forEach { preset ->
                    val selected = stored == preset.light
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(G2RoundedCornerShape(12.dp))
                            .clickable {
                                onPick(preset.light.toArgb())
                                onDismiss()
                            }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // 选中环用色自身 + 一圈外扩白隙（双描边），HyperOS 设置页的样式；
                        // 未选中的圆底保留一层极淡描边压住浅色底。
                        Box(
                            Modifier
                                .size(38.dp)
                                .border(
                                    width = if (selected) 2.dp else 0.5.dp,
                                    color = if (selected) preset.color(palette.isDark) else scheme.dividerLine,
                                    shape = CircleShape,
                                )
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(preset.color(palette.isDark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = MiuixIcons.Useful.Confirm,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = Color.White,
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = preset.label,
                            style = MiuixTheme.textStyles.footnote2,
                            color = if (selected) scheme.primary else scheme.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            TextButton(
                text = "跟随纸色（澎湃蓝）",
                onClick = {
                    onPick(LegacyAccentArgb.toInt())
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = stored != null,
            )
        }
    }
}

/* ---------------- 卡片内的自定义行 ---------------- */

/** 只读的「标题 — 值」行：右侧一行灰字，不画箭头。 */
@Composable
private fun ValueRow(title: String, value: String, valueColor: Color? = null) {
    val scheme = MiuixTheme.colorScheme
    BasicComponent(
        title = title,
        titleColor = BasicComponentDefaults.titleColor(color = scheme.onSurface),
        rightActions = {
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = valueColor ?: scheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/**
 * 连接动作行：测试连接 / 取消或断开 + 「搜索桌面端」文字链，下面一行状态灯 + 详情。
 *
 * 一整行塞了三个动作，Miuix 的 SuperArrow / SuperSwitch 表达不了，所以自绘。
 */
@Composable
private fun ConnectionActions(
    state: SettingsUiState,
    onTest: () -> Unit,
    onCancel: () -> Unit,
    onDisconnect: () -> Unit,
    onDiscover: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val testing = !state.searching
    Column(Modifier.fillMaxWidth().padding(horizontal = RowInset, vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onTest,
                enabled = testing,
                colors = ButtonDefaults.buttonColorsPrimary(),
                minWidth = 0.dp,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "测试连接",
                    style = MiuixTheme.textStyles.button,
                    color = if (testing) scheme.onPrimary else scheme.disabledOnPrimaryButton,
                )
            }
            if (state.searching) {
                TextButton(
                    text = "取消",
                    onClick = onCancel,
                    minWidth = 0.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                )
            } else if (state.connection != ConnectionState.UNKNOWN) {
                TextButton(
                    text = "断开",
                    onClick = onDisconnect,
                    minWidth = 0.dp,
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (state.searching) "搜索中…" else "搜索桌面端",
                modifier = Modifier
                    .clickable(enabled = !state.searching, onClick = onDiscover)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                style = MiuixTheme.textStyles.body2,
                color = if (state.searching) scheme.disabledOnSurface else scheme.primary,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val dotColor by animateColorAsState(
                targetValue = if (state.connection.healthy) scheme.primary else scheme.onSurfaceVariantSummary,
                animationSpec = tween(FolioMotion.Normal, easing = FolioMotion.Easing),
                label = "connection-dot",
            )
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (state.connection.healthy) {
                    state.connectionDetail.ifBlank { state.connection.label }
                } else {
                    state.connection.label
                },
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 扫描到的桌面端：等宽地址 + 右侧「填入」。 */
@Composable
private fun DiscoveredRow(url: String, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RowInset, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = url,
            modifier = Modifier.weight(1f),
            style = MiuixTheme.textStyles.footnote1,
            fontFamily = FontFamily.Monospace,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "填入",
            style = MiuixTheme.textStyles.footnote1,
            color = scheme.primary,
            maxLines = 1,
        )
    }
}

/** 诊断信息展开后的两行等宽正文。 */
@Composable
private fun DiagnosticsRow(state: SettingsUiState) {
    val scheme = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = RowInset, vertical = 14.dp)) {
        Text(
            text = state.connectionDetail.ifBlank { "还没有连过桌面端" },
            modifier = Modifier.fillMaxWidth(),
            style = MiuixTheme.textStyles.footnote1,
            fontFamily = FontFamily.Monospace,
            color = scheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "连接状态：${state.connection.label}",
            modifier = Modifier.fillMaxWidth(),
            style = MiuixTheme.textStyles.footnote1,
            fontFamily = FontFamily.Monospace,
            color = scheme.onSurfaceVariantSummary,
        )
    }
}

/**
 * 排版实时预览：显示当前底色与字号 / 行距 / 段距下的两行正文。
 * 字号上限压到 20sp，避免预览把设置项挤走。
 */
@Composable
private fun ReadingPreview(state: SettingsUiState) {
    val preset = readingPalette(state.themePreset)
    val fontScale = state.fontSizeSp.coerceIn(12f, 20f)
    val style = TextStyle(
        fontFamily = if (state.fontFamily == SettingsStore.FONT_SANS) {
            FontFamily.SansSerif
        } else {
            FontFamily.Serif
        },
        fontSize = fontScale.sp,
        lineHeight = (fontScale * state.lineHeight).sp,
        letterSpacing = state.letterSpacingEm.em,
        textIndent = if (state.firstLineIndent) TextIndent(firstLine = 2.em) else TextIndent.None,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GroupRadius))
            .background(preset.bg)
            .border(0.5.dp, preset.line, RoundedCornerShape(GroupRadius))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = "山色空蒙雨亦奇",
            style = style,
            color = preset.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height((fontScale * state.paragraphSpacing).dp))
        Text(
            text = "水光潋滟晴方好，淡妆浓抹总相宜。",
            style = style,
            color = preset.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "${state.fontSizeSp.roundToInt()}sp · 行距 " +
                String.format(Locale.US, "%.2f", state.lineHeight) + " · 段距 " +
                String.format(Locale.US, "%.2f", state.paragraphSpacing),
            style = MiuixTheme.textStyles.footnote2,
            fontFamily = FontFamily.Monospace,
            color = preset.soft,
            maxLines = 1,
        )
    }
}

/** 「上次同步 3 分钟前」；从没同步过就直说。 */
private fun lastSyncLabel(at: Long): String {
    if (at <= 0L) return "还没同步过"
    val delta = System.currentTimeMillis() - at
    return when {
        delta < 60_000L -> "上次同步 刚刚"
        delta < 3_600_000L -> "上次同步 ${delta / 60_000L} 分钟前"
        delta < 86_400_000L -> "上次同步 ${delta / 3_600_000L} 小时前"
        else -> "上次同步 ${delta / 86_400_000L} 天前"
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

/* ---------------- 检查更新 / 公告 ---------------- */

/** 「检查更新」行的副标题：当前版本 + 一句状态，失败时只给短原因。 */
private fun updateCaptionOf(state: UpdateUiState): String = when {
    state.checking -> "正在检查…"
    state.error.isNotBlank() -> state.error
    state.hasUpdate -> "发现新版本 v${state.latestVersion}（当前 v${state.currentVersion}）"
    state.checked -> "已是最新（v${state.currentVersion}）"
    else -> "当前版本 v${state.currentVersion}"
}

/** 公告一行：标题 + 日期 + 正文；未读的标题加粗并带一个蓝点。 */
@Composable
internal fun NoticeRow(notice: Notice, read: Boolean, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RowInset, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!read) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(scheme.primary)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = notice.title,
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.body1,
                fontWeight = if (read) FontWeight.Normal else FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (notice.date.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = notice.date,
                    style = MiuixTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
        }
        if (notice.body.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = notice.body,
                modifier = Modifier.fillMaxWidth(),
                style = MiuixTheme.textStyles.footnote1,
                color = scheme.onSurfaceVariantSummary,
            )
        }
        if (!read) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点按标记已读",
                style = MiuixTheme.textStyles.footnote2,
                color = scheme.primary,
            )
        }
    }
}

/** 用浏览器打开下载页 / 公告链接；没有浏览器时静默失败，不打断设置页。 */
internal fun openInBrowser(context: Context, url: String) {
    if (url.isBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
