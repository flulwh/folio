package com.folio.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.reader.ui.session.SessionStore
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.extra.SuperArrow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.icons.useful.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 公告中心：独立整页，不再挤在设置页的一个分组里。
 *
 * HyperOS 形态：紧凑顶栏（右上角刷新）+ 一张「全部公告」白卡片，
 * 点一条即标已读，有链接时顺手用浏览器打开。
 * 数据与已读状态来自 [SessionStore.noticeState]；返回书架后首屏横幅会按同一份状态消失。
 */
@Composable
fun NoticeScreen(session: SessionStore, onBack: () -> Unit) {
    val state by session.noticeState.collectAsStateWithLifecycle()
    val scheme = MiuixTheme.colorScheme
    val context = LocalContext.current

    FolioPageScaffold(
        title = "公告",
        modifier = Modifier.fillMaxSize(),
        onBack = onBack,
        actions = {
            if (state.loading) {
                Box(Modifier.size(MinTouchTarget), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
                }
            } else {
                FolioNavIcon(
                    icon = MiuixIcons.Useful.Refresh,
                    description = "刷新公告",
                    onClick = { session.refreshNotices() },
                )
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().folioScroll(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item("notice-list") {
                Reveal(index = 0) {
                    FolioSectionHeader(text = "全部公告")
                    Spacer(Modifier.height(LabelGap))
                    FolioGroupCard {
                        if (state.notices.isEmpty()) {
                            when {
                                state.loading -> FolioLoadingRow(text = "正在读取公告…")
                                state.error.isNotBlank() -> FolioNotice(text = state.error, negative = true)
                                else -> FolioEmptyState(
                                    title = "还没有公告",
                                    message = "恢复网络后点右上角刷新",
                                )
                            }
                        } else {
                            state.notices.forEachIndexed { index, notice ->
                                if (index > 0) FolioCardDivider()
                                NoticeRow(
                                    notice = notice,
                                    read = state.isRead(notice.id),
                                    onClick = {
                                        session.dismissNotice(notice.id)
                                        if (notice.url.isNotBlank()) {
                                            openInBrowser(context, notice.url)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (state.notices.isNotEmpty()) {
                item("notice-actions") {
                    Reveal(index = 1) {
                        Spacer(Modifier.height(SectionGap))
                        FolioGroupCard {
                            SuperArrow(
                                title = "全部已读",
                                summary = if (state.unreadCount > 0) {
                                    "${state.unreadCount} 条未读"
                                } else {
                                    "全部已读"
                                },
                                titleColor = BasicComponentDefaults.titleColor(color = scheme.primary),
                                enabled = state.unreadCount > 0,
                                onClick = { session.markAllNoticesRead() },
                            )
                        }
                    }
                }
            }
        }
    }
}
