package com.folio.reader.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.Charset

data class CatalogLink(val title: String, val url: String)
data class CatalogGroup(val title: String, val books: List<CatalogLink>)
data class CatalogPage(val groups: List<CatalogGroup>, val next: CatalogLink? = null)
data class CatalogDetail(val title: String, val author: String, val category: String, val status: String, val description: String, val url: String, val download: String)

/** Fixed public catalog. Never evaluates site scripts or user-supplied source rules. */
object CatalogParser {
    const val ROOT = "https://www.qishuxia.com/"
    fun url(value: String, base: String = ROOT): String {
        val uri = URI(base).resolve(value).normalize()
        require(uri.scheme == "https" && uri.host == "www.qishuxia.com" && uri.port in listOf(-1, 443) && uri.userInfo == null) { "网站链接不受支持" }
        return uri.toASCIIString()
    }
    private fun link(title: String, href: String, base: String): CatalogLink? = runCatching {
        CatalogLink(title.trim(), url(href, base)).takeIf { it.title.isNotBlank() }
    }.getOrNull()
    fun categories(html: String): List<CatalogLink> = Jsoup.parse(html, ROOT).select(".nav a[href]")
        .mapNotNull { link(it.text(), it.attr("href"), ROOT) }
        .filter { URI(it.url).path in setOf("/xuanhuanxiaoshuo/", "/xiuzhenxiaoshuo/", "/dushixiaoshuo/", "/lishixiaoshuo/", "/kehuanxiaoshuo/", "/wangyouxiaoshuo/", "/nvshengxiaoshuo/", "/paihangbang/", "/collect/", "/wanbenxiaoshuo/") }.distinctBy { it.url }
    fun page(html: String, base: String): CatalogPage {
        val doc = Jsoup.parse(html, base)
        fun books(element: org.jsoup.nodes.Element) = element.select(".s2 a[href], a[href^=/book/]")
            .mapNotNull { link(it.text(), it.attr("href"), base) }
            .filter { URI(it.url).path.matches(Regex("/book/\\d+/?")) }.distinctBy { it.url }
        val groups = doc.select(".layout").flatMap { layout ->
            val title = layout.selectFirst(".layout-tit strong")?.text().orEmpty()
            val tabs = layout.select(".tab-hd li").map { it.text() }
            val lists = layout.select(".tab-bd > ul")
            if (lists.isEmpty()) listOf(CatalogGroup(title, books(layout)))
            else lists.mapIndexed { index, ul -> CatalogGroup("$title · ${tabs.getOrElse(index) { "榜单" }}", books(ul)) }
        }.filter { it.books.isNotEmpty() }.ifEmpty { listOf(CatalogGroup("书籍", books(doc))) }
        val next = doc.select("a[href]").firstOrNull { it.text().trim() in listOf("下一页", "下页", "下一页>", "下一页 »") }
            ?.let { link(it.text(), it.attr("href"), base) }?.takeIf { it.url != base && !URI(it.url).path.startsWith("/book/") }
        return CatalogPage(groups, next)
    }
    fun detail(html: String, base: String): CatalogDetail {
        val doc = Jsoup.parse(html, base)
        fun meta(key: String) = doc.selectFirst("meta[property=\"$key\"], meta[name=\"$key\"]")?.attr("content").orEmpty()
        val title = meta("og:novel:book_name").ifBlank { doc.selectFirst(".info h1")?.text().orEmpty() }
        require(title.isNotBlank()) { "详情页未提供书名，可能需要网站验证" }
        val download = doc.selectFirst("a.btn-dl[href]")?.attr("href") ?: error("网站未提供 TXT 下载")
        return CatalogDetail(title, meta("og:novel:author"), meta("og:novel:category"), meta("og:novel:status"), meta("og:description"), base, url(download, base))
    }
    fun filename(title: String): String = title.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_").trim(' ', '.').take(120).ifBlank { "未命名" } + ".txt"
    fun text(bytes: ByteArray): String {
        require(bytes.isNotEmpty() && !TextDecoder.looksBinary(bytes)) { "下载不是可读 TXT" }
        fun decode(charset: Charset) = charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        val text = try { decode(Charsets.UTF_8) } catch (_: java.nio.charset.CharacterCodingException) { decode(Charset.forName("GB18030")) }
        require(text.isNotBlank() && !Regex("(?is)<(?:!doctype|html|head|body|script|meta|title|div|form)\\b").containsMatchIn(text.take(8192))) { "网站返回验证或错误网页，未导入；请稍后重试" }
        return text.removePrefix("\uFEFF")
    }
}

class BookCatalog {
    private val cache = object : LinkedHashMap<String, String>(8, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 8
    }
    suspend fun html(url: String, fresh: Boolean = false): String {
        if (!fresh) synchronized(cache) { cache[url] }?.let { return it }
        val value = String(fetch(url, CatalogParser.ROOT, 2 * 1024 * 1024), Charsets.UTF_8)
        synchronized(cache) { cache[url] = value }
        return value
    }
    suspend fun download(detail: CatalogDetail): ByteArray = CatalogParser.text(fetch(detail.download, detail.url, 30 * 1024 * 1024)).toByteArray(Charsets.UTF_8).also {
        require(it.size <= 30 * 1024 * 1024) { "TXT 超过 30 MiB，无法导入" }
    }
    private suspend fun fetch(input: String, referer: String, limit: Int): ByteArray = withContext(Dispatchers.IO) {
        var target = CatalogParser.url(input)
        val deadline = System.nanoTime() + 60_000_000_000L
        repeat(5) {
            currentCoroutineContext().ensureActive()
            val connection = URI(target).toURL().openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Folio")
                connection.setRequestProperty("Referer", CatalogParser.url(referer))
                val status = connection.responseCode
                if (status in 300..399) {
                    target = CatalogParser.url(connection.getHeaderField("Location") ?: error("重定向缺少地址"), target)
                } else {
                    require(status == 200) { "网站返回 HTTP $status，请稍后重试" }
                    require(connection.contentLengthLong <= limit) { "文件超过下载上限" }
                    return@withContext connection.inputStream.use { stream ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            require(System.nanoTime() < deadline) { "下载超时，请重试" }
                            val n = stream.read(buffer)
                            if (n < 0) break
                            require(output.size() + n <= limit) { "文件超过下载上限" }
                            output.write(buffer, 0, n)
                        }
                        output.toByteArray()
                    }
                }
            } finally { connection.disconnect() }
        }
        error("网站重定向次数过多")
    }
}
