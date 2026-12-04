package com.folio.reader.core

import com.folio.reader.data.BookFileStore
import com.folio.reader.data.BookStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset

class BookCatalogTest {
    @get:Rule val temporary = TemporaryFolder()
    @Test fun categoriesUseObservedLinksOnly() {
        val links = CatalogParser.categories("""<div class="nav"><a href="/xuanhuanxiaoshuo/">玄幻</a><a href="/paihangbang/">排行</a><a href="https://evil.test/">外站</a></div>""")
        assertEquals(listOf("玄幻", "排行"), links.map { it.title })
    }
    @Test fun ranksKeepCategoryAndThreePeriods() {
        val html = """<div class="layout"><div class="layout-tit"><strong>玄幻</strong></div><ul class="tab-hd"><li>周</li><li>月</li><li>总</li></ul><div class="tab-bd">""" +
            (1..3).joinToString("") { "<ul><li><span class='s1'>$it</span><span class='s2'><a href='/book/$it/'>书$it</a></span><span class='s5'>日期</span></li></ul>" } + "</div></div>"
        val page = CatalogParser.page(html, CatalogParser.ROOT + "paihangbang/")
        assertEquals(listOf("玄幻 · 周", "玄幻 · 月", "玄幻 · 总"), page.groups.map { it.title })
        assertEquals(3, page.groups.flatMap { it.books }.size)
    }
    @Test fun paginationResolvesObservedHref() {
        val page = CatalogParser.page("<a href='/book/12/'>书</a><a href='index_2.html'>下一页</a>", CatalogParser.ROOT + "xuanhuanxiaoshuo/")
        assertEquals(CatalogParser.ROOT + "xuanhuanxiaoshuo/index_2.html", page.next?.url)
        assertEquals("书", page.groups.first().books.first().title)
    }
    @Test fun detailUsesMetadataTitleNotDisposition() {
        val detail = CatalogParser.detail("""<meta property="og:novel:book_name" content="魔女不死于贫穷"><meta property="og:novel:author" content="作者"><a class="btn-dl" href="/modules/article/txtarticle.php?id=433242">下载</a>""", CatalogParser.ROOT + "book/433242/")
        assertEquals("魔女不死于贫穷", detail.title)
        assertEquals(CatalogParser.ROOT + "modules/article/txtarticle.php?id=433242", detail.download)
    }
    @Test fun lyingUtf8HeaderDoesNotCorruptGbk() {
        val text = "《魔女不死于贫穷》\n第一章 测试正文"
        assertEquals(text, CatalogParser.text(text.toByteArray(Charset.forName("GB18030"))))
        assertEquals(text, CatalogParser.text(text.toByteArray()))
    }
    @Test fun htmlSelfRedirectRejected() {
        assertThrows(IllegalArgumentException::class.java) { CatalogParser.text("<script>location.href='/book/'</script>".toByteArray()) }
        assertThrows(IllegalArgumentException::class.java) { CatalogParser.text("<!doctype html><html>验证</html>".toByteArray()) }
    }
    @Test fun linksCannotLeaveFixedHttpsOrigin() {
        listOf("http://www.qishuxia.com/", "https://evil.test/", "https://www.qishuxia.com:8443/", "https://user@www.qishuxia.com/").forEach {
            assertThrows(IllegalArgumentException::class.java) { CatalogParser.url(it) }
        }
    }
    @Test fun safeNameAndContentIdentityPreventCollisions() {
        val name = CatalogParser.filename("../书:名/测试\n")
        assertFalse(name.contains('/'))
        assertFalse(name.contains(':'))
        val root = temporary.newFolder()
        val store = BookStore(root)
        val files = BookFileStore(root)
        val importer = BookImporter(store, files)
        val first = importer.importBytes(name, "第一章\n正文一".toByteArray()) as BookImporter.Outcome.Imported
        val second = importer.importBytes(name, "第一章\n正文二".toByteArray()) as BookImporter.Outcome.Imported
        assertNotEquals(first.book.id, second.book.id)
        assertTrue(first.book.hasLocalFile)
        assertFalse(first.book.isSourceBook)
        assertEquals(Origin.LOCAL, first.book.origin)
        assertNotNull(files.readText(first.book.id))
        assertTrue(importer.importBytes(name, "第一章\n正文一".toByteArray()) is BookImporter.Outcome.Duplicate)
        assertEquals(2, store.read().size)
    }
}
