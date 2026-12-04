package com.folio.reader.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReaderStreamingBodyWiringTest {
    @Test
    fun 流式正文首段不会被解析出的章标题替换() {
        val src = source()
        val heads = Regex("""val chapterHeads\s*=\s*remember\([^)]*\)\s*\{[\s\S]*?\n\s*\}""")
            .find(src)?.value ?: throw AssertionError("找不到 ReaderScreen.kt 的 chapterHeads")
        assertTrue("流式章节必须跳过本章标题块，否则首段正文会被替换", Regex("""if\s*\(\s*reader\.isStreamed\s*\)\s*emptyMap\(\)""").containsMatchIn(heads))
        assertTrue("书源或云端目录变化时必须重算标题映射", heads.contains("remember(reader.chapters, reader.isStreamed)"))
    }

    private fun source(): String {
        val relative = "src/main/java/com/folio/reader/ui/ReaderScreen.kt"
        val candidates = ArrayList<File>()
        candidates.add(File(relative))
        var dir = File(System.getProperty("user.dir") ?: ".")
        repeat(5) {
            candidates.add(File(dir, relative))
            candidates.add(File(dir, "app/$relative"))
            dir = dir.parentFile ?: return@repeat
        }
        val found = candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("找不到 ReaderScreen.kt，工作目录=${System.getProperty("user.dir")}")
        return found.readText(Charsets.UTF_8)
    }
}
