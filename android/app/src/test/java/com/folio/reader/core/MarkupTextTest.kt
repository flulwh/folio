package com.folio.reader.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkupTextTest {

    @Test
    fun html抽出正文并去掉脚本() {
        val html = """
            <html><head><script>alert(1)</script><style>p{}</style></head>
            <body><h1>起风了</h1><p>风从江面上来。</p></body></html>
        """.trimIndent()
        val text = MarkupText.fromHtml(html)
        assertTrue(text.contains("起风了"))
        assertTrue(text.contains("风从江面上来。"))
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("<p>"))
    }

    @Test
    fun fb2抽出正文() {
        val xml = """
            <?xml version="1.0"?>
            <FictionBook>
              <body><title><p>第一章</p></title><p>雨点敲在窗上。</p></body>
            </FictionBook>
        """.trimIndent()
        assertTrue(MarkupText.looksLikeFb2(xml))
        val text = MarkupText.fromFb2(xml)
        assertTrue(text.contains("第一章"))
        assertTrue(text.contains("雨点敲在窗上。"))
    }

    @Test
    fun 普通文本不当成html() {
        assertFalse(MarkupText.looksLikeHtml("第一章 起风了\n风从江面上来。"))
    }

    @Test
    fun 实体解码() {
        assertEquals("A & B", MarkupText.fromHtml("A &amp; B"))
    }
}
