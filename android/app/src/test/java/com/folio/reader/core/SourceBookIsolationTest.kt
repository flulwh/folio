package com.folio.reader.core

import com.folio.reader.data.ConnectionState
import com.folio.reader.data.SyncDiff
import com.folio.reader.net.RemoteBook
import com.folio.reader.ui.BookBadge
import com.folio.reader.ui.ShelfUiState
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceBookIsolationTest {

    private fun sourceBook() = LocalBook(
        id = "sb-test",
        sourceId = "source-test",
        sourceName = "测试书源",
        sourceBookUrl = "https://example.test/book/1",
        title = "书源书",
        origin = Origin.LOCAL, remoteKind = BookKind.LOCAL, syncState = SyncState.EXCLUDED,
    )

    @Test
    fun 加书架始终是本机独立书() {
        val book = sourceBook()

        assertEquals(Origin.LOCAL, book.origin)
        assertEquals(BookKind.LOCAL, book.remoteKind)
        assertEquals(SyncState.EXCLUDED, book.syncState)
        assertFalse(book.hasLocalFile)
        assertFalse(book.isCloud)
        assertTrue(book.isSourceBook)
    }

    @Test
    fun 旧书源记录即使带云端标记也会纠正() {
        val json = sourceBook().toJson()
            .put("remoteKind", BookKind.CLOUD)
            .put("remoteId", "desktop-book")
            .put("syncState", SyncState.SYNCED.wire)
            .put("hasLocalFile", true)

        val restored = LocalBook.fromJson(json)!!

        assertEquals(BookKind.LOCAL, restored.remoteKind)
        assertEquals(SyncState.EXCLUDED, restored.syncState)
        assertFalse(restored.isCloud)
        assertTrue(restored.isSourceBook)
    }

    @Test
    fun 桌面清单不能伪装成书源书() {
        val json = sourceBook().toJson()
            .put("origin", "desktop")
            .put("remoteKind", BookKind.CLOUD)

        val restored = LocalBook.fromJson(json)!!

        assertFalse(restored.isSourceBook)
        assertTrue(restored.isCloud)
        assertNull(restored.sourceId)
    }

    @Test
    fun 差集规划无条件排除书源书() {
        val hash = "a".repeat(40)
        val book = sourceBook().copy(
            contentHash = hash,
            size = 1024L,
            hasLocalFile = true,
        )
        val remote = RemoteBook(book.copy(sourceId = null), true, null)

        val plan = SyncDiff.plan(listOf(book), listOf(remote))

        assertTrue(plan.toPush.isEmpty())
        assertTrue(plan.both.isEmpty())
        assertTrue(plan.conflicts.isEmpty())
        assertEquals(listOf(book), plan.excluded)
    }

    @Test
    fun 离线书架仍显示书源书并使用书源徽标() {
        val book = sourceBook()
        val state = ShelfUiState(
            books = listOf(book),
            connection = ConnectionState.UNREACHABLE,
            hideRemoteWhenOffline = true,
        )

        assertEquals(listOf(book), state.visibleBooks)
        assertFalse(state.readable(book))
        assertEquals(BookBadge.SOURCE, state.badgeOf(book))
        assertEquals(listOf("sources"), state.sections.map { it.key })
    }
}
