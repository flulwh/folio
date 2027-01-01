package com.folio.reader.core

/**
 * 把 HTML / FB2 收成可阅读的纯文本。
 *
 * 只剥标签、解常见实体，不执行脚本、不跟链接。导入进来的标记一律当数据。
 */
object MarkupText {

    private val scriptStyle = Regex("(?is)<(script|style)[^>]*>.*?</\\1>")
    private val tags = Regex("(?is)<[^>]+>")
    private val blockBreak = Regex("(?i)</(p|div|h[1-6]|li|tr|section|article|blockquote)>")
    private val br = Regex("(?i)<br\\s*/?>")
    private val multiBlank = Regex("\n{3,}")
    private val spaces = Regex("[ \\t\\u00a0]+")

    fun looksLikeHtml(text: String): Boolean {
        val head = text.trimStart().take(200).lowercase()
        return head.startsWith("<!doctype html") ||
            head.startsWith("<html") ||
            head.contains("<body") ||
            (head.startsWith("<?xml") && head.contains("<html"))
    }

    fun looksLikeFb2(text: String): Boolean {
        val head = text.trimStart().take(400).lowercase()
        return head.contains("<fictionbook") || head.contains("<fb2")
    }

    fun fromHtml(html: String): String = collapse(strip(html))

    fun fromFb2(xml: String): String {
        val body = Regex("(?is)<body[^>]*>(.*)</body>").find(xml)?.groupValues?.get(1) ?: xml
        val titled = body.replace(Regex("(?is)<title[^>]*>(.*?)</title>")) { match ->
            "\n\n" + strip(match.groupValues[1]).trim() + "\n\n"
        }
        return collapse(strip(titled))
    }

    private fun strip(raw: String): String {
        var text = raw.replace(scriptStyle, " ")
        text = text.replace(br, "\n")
        text = text.replace(blockBreak, "\n\n")
        text = text.replace(tags, "")
        return decodeEntities(text)
    }

    private fun collapse(text: String): String {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .map { spaces.replace(it, " ").trim() }
        return multiBlank.replace(lines.joinToString("\n"), "\n\n").trim()
    }

    private fun decodeEntities(text: String): String {
        var out = text
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { match ->
            match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: match.value
        }
        out = Regex("&#(\\d+);").replace(out) { match ->
            match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
        return out
    }
}
