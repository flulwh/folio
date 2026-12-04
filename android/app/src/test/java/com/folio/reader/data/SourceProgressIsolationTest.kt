package com.folio.reader.data

import com.folio.reader.core.Origin
import com.folio.reader.core.ProgressEntry
import com.folio.reader.core.LocalBook
import com.folio.reader.net.FolioClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SourceProgressIsolationTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun 书源进度不会请求桌面也不会进入待补写() {
        val library = temp.newFolder("library")
        val book = LocalBook(id = "book", title = "测试书", origin = Origin.LOCAL, sourceId = "source")
            .copy(origin = Origin.LOCAL, remoteId = "desktop-id")
        val books = BookStore(library).apply { upsert(book) }
        val progress = ProgressStore(library)
        val sync = ProgressSync(progress, books) { FolioClient("http://127.0.0.1:1", "") }
        val entry = ProgressEntry(book.id, chapter = 1, paraIndex = 3, updatedAt = 1L)

        assertTrue(sync.push(book, entry))
        assertTrue(progress.readPending().isEmpty())
    }

    @Test
    fun 历史待补写里的书源记录会被清除() {
        val library = temp.newFolder("library")
        val book = LocalBook(id = "book", title = "测试书", origin = Origin.LOCAL, sourceId = "source")
        val books = BookStore(library).apply { upsert(book) }
        val progress = ProgressStore(library).apply {
            put(ProgressEntry(book.id, chapter = 1, updatedAt = 1L))
            writePending(setOf(book.id))
        }
        val sync = ProgressSync(progress, books) { FolioClient("http://127.0.0.1:1", "") }

        sync.flushPending()

        assertFalse(progress.readPending().contains(book.id))
        assertTrue(progress.read().containsKey(book.id))
    }
}
