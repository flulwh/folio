package com.folio.reader.data

import com.folio.reader.core.BookType
import com.folio.reader.core.LocalBook
import com.folio.reader.core.Origin
import com.folio.reader.core.ProgressEntry
import com.folio.reader.net.FolioException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProgressSyncTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val book = LocalBook(
        id = "book",
        title = "测试漫画",
        origin = Origin.LOCAL,
        type = BookType.COMIC,
        format = "cbz",
        hasLocalFile = true,
    )

    private val entry = ProgressEntry(id = book.id, chapter = 1, paraIndex = 0, updatedAt = 1L)

    @Test
    fun 未配置桌面端时推送进度不会崩溃并进入待补写() {
        val library = temp.newFolder("library")
        val books = BookStore(library).apply { upsert(book) }
        val progress = ProgressStore(library)
        val sync = ProgressSync(progress, books) { throw FolioException("先填桌面端地址", 0) }

        assertFalse(sync.push(book, entry))
        assertTrue(progress.readPending().contains(book.id))
    }

    @Test
    fun 未配置桌面端时补写待办不会崩溃() {
        val library = temp.newFolder("library")
        val books = BookStore(library).apply { upsert(book) }
        val progress = ProgressStore(library).apply {
            put(entry)
            writePending(setOf(book.id))
        }
        val sync = ProgressSync(progress, books) { throw FolioException("先填桌面端地址", 0) }

        val outcome = sync.flushPending()

        assertEquals(0, outcome.pushed)
        assertEquals(1, outcome.failed)
        assertTrue(progress.readPending().contains(book.id))
    }

    @Test
    fun 未配置桌面端时双向同步返回不可达() {
        val library = temp.newFolder("library")
        val sync = ProgressSync(ProgressStore(library), BookStore(library)) {
            throw FolioException("先填桌面端地址", 0)
        }

        val report = sync.sync()

        assertFalse(report.reachable)
    }
}
