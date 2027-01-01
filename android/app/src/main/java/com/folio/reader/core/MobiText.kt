package com.folio.reader.core

import java.nio.charset.Charset

/**
 * 从 MOBI / 未压缩 AZW 抽出正文。
 *
 * 支持 compression 1（无压缩）和 2（PalmDOC）。HUFF/CDIC（17480）与加密书直接失败，
 * 提示改成 EPUB 再导入。抽出来的是纯文本，交给现有文本阅读器。
 */
object MobiText {

    class Unsupported(message: String) : Exception(message)

    fun looksLikeMobi(bytes: ByteArray): Boolean {
        if (bytes.size < 68) return false
        val type = ascii(bytes, 60, 4)
        val creator = ascii(bytes, 64, 4)
        return type == "BOOK" && (creator == "MOBI" || creator == "TEXt")
    }

    fun extract(bytes: ByteArray): String {
        if (!looksLikeMobi(bytes)) throw Unsupported("这不是可识别的 MOBI 文件")
        val records = recordOffsets(bytes)
        if (records.size < 2) throw Unsupported("MOBI 记录表不完整")
        val rec0 = slice(bytes, records[0], records[1])
        if (rec0.size < 16) throw Unsupported("MOBI 头损坏")
        val compression = u16(rec0, 0)
        val textLength = u32(rec0, 4)
        val textRecords = u16(rec0, 8).coerceAtLeast(1)
        val encryption = u16(rec0, 12)
        if (encryption != 0) throw Unsupported("这本 MOBI 有加密，请先转成 EPUB 再导入")
        if (compression == 17480) {
            throw Unsupported("这本是 HUFF/CDIC 压缩的 MOBI，请先转成 EPUB 再导入")
        }
        if (compression != 1 && compression != 2) {
            throw Unsupported("暂不支持这种 MOBI 压缩方式，请转成 EPUB 再导入")
        }
        val encoding = if (rec0.size >= 32 && ascii(rec0, 16, 4) == "MOBI") u32(rec0, 28) else 65001
        val charset = charsetOf(encoding)
        val out = java.io.ByteArrayOutputStream(textLength.coerceAtLeast(1024))
        val last = minOf(records.size - 1, textRecords)
        for (i in 1..last) {
            val start = records[i]
            val end = if (i + 1 < records.size) records[i + 1] else bytes.size
            val chunk = slice(bytes, start, end)
            val decoded = if (compression == 2) decompressPalmDoc(chunk) else chunk
            out.write(decoded)
            if (out.size() >= textLength && textLength > 0) break
        }
        var raw = out.toByteArray()
        if (textLength in 1 until raw.size) raw = raw.copyOf(textLength)
        val text = String(raw, charset)
        return MarkupText.fromHtml(text).ifBlank { text.trim() }
    }

    internal fun decompressPalmDoc(input: ByteArray): ByteArray {
        val output = ArrayList<Byte>(input.size * 2)
        var i = 0
        while (i < input.size) {
            val c = input[i].toInt() and 0xff
            i++
            when {
                c == 0 -> output.add(0)
                c <= 8 -> {
                    repeat(c) {
                        if (i < input.size) {
                            output.add(input[i])
                            i++
                        }
                    }
                }
                c <= 0x7f -> output.add(c.toByte())
                c <= 0xbf -> {
                    if (i >= input.size) break
                    val next = input[i].toInt() and 0xff
                    i++
                    val pair = (c shl 8) or next
                    val distance = (pair shr 3) and 0x7ff
                    val length = (next and 0x07) + 3
                    if (distance <= 0 || distance > output.size) continue
                    repeat(length) {
                        val from = output.size - distance
                        if (from in output.indices) output.add(output[from])
                    }
                }
                else -> {
                    output.add(' '.code.toByte())
                    output.add((c xor 0x80).toByte())
                }
            }
        }
        return ByteArray(output.size) { output[it] }
    }

    private fun recordOffsets(bytes: ByteArray): IntArray {
        val count = u16(bytes, 76)
        if (count <= 0 || 78 + count * 8 > bytes.size) return IntArray(0)
        return IntArray(count) { index -> u32(bytes, 78 + index * 8) }
    }

    private fun slice(bytes: ByteArray, start: Int, end: Int): ByteArray {
        val from = start.coerceIn(0, bytes.size)
        val to = end.coerceIn(from, bytes.size)
        return bytes.copyOfRange(from, to)
    }

    private fun charsetOf(encoding: Int): Charset = when (encoding) {
        1252 -> Charset.forName("windows-1252")
        else -> Charsets.UTF_8
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String {
        if (offset + length > bytes.size) return ""
        return String(bytes, offset, length, Charsets.US_ASCII)
    }

    private fun u16(bytes: ByteArray, offset: Int): Int {
        if (offset + 1 >= bytes.size) return 0
        return ((bytes[offset].toInt() and 0xff) shl 8) or (bytes[offset + 1].toInt() and 0xff)
    }

    private fun u32(bytes: ByteArray, offset: Int): Int {
        if (offset + 3 >= bytes.size) return 0
        return ((bytes[offset].toInt() and 0xff) shl 24) or
            ((bytes[offset + 1].toInt() and 0xff) shl 16) or
            ((bytes[offset + 2].toInt() and 0xff) shl 8) or
            (bytes[offset + 3].toInt() and 0xff)
    }
}
