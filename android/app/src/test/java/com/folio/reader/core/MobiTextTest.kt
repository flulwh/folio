package com.folio.reader.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobiTextTest {

    @Test
    fun palmdoc无压缩字面量() {
        val raw = "Hello".toByteArray(Charsets.US_ASCII)
        assertArrayEquals(raw, MobiText.decompressPalmDoc(raw))
    }

    @Test
    fun 未压缩mobi抽出正文() {
        val text = "第一章 起风了\n风从江面上来。"
        val mobi = uncompressedMobi(text)
        assertTrue(MobiText.looksLikeMobi(mobi))
        assertEquals(text, MobiText.extract(mobi))
    }

    private fun uncompressedMobi(text: String): ByteArray {
        val payload = text.toByteArray(Charsets.UTF_8)
        val rec0 = ByteArray(32)
        rec0[1] = 1 // compression = none
        val len = payload.size
        rec0[4] = ((len ushr 24) and 0xff).toByte()
        rec0[5] = ((len ushr 16) and 0xff).toByte()
        rec0[6] = ((len ushr 8) and 0xff).toByte()
        rec0[7] = (len and 0xff).toByte()
        rec0[9] = 1 // one text record
        rec0[11] = 0x10
        rec0[16] = 'M'.code.toByte()
        rec0[17] = 'O'.code.toByte()
        rec0[18] = 'B'.code.toByte()
        rec0[19] = 'I'.code.toByte()
        rec0[31] = 0x01 // utf-8 low byte of 65001 = 0xFDE9, put full encoding
        rec0[28] = 0x00
        rec0[29] = 0x00
        rec0[30] = 0xFD.toByte()
        rec0[31] = 0xE9.toByte()

        val header = 78 + 2 * 8
        val rec0Off = header
        val rec1Off = rec0Off + rec0.size
        val out = ByteArray(rec1Off + payload.size)
        "BOOK".toByteArray().copyInto(out, 60)
        "MOBI".toByteArray().copyInto(out, 64)
        out[77] = 2 // record count
        writeOffset(out, 78, rec0Off)
        writeOffset(out, 86, rec1Off)
        rec0.copyInto(out, rec0Off)
        payload.copyInto(out, rec1Off)
        return out
    }

    private fun writeOffset(out: ByteArray, at: Int, offset: Int) {
        out[at] = ((offset ushr 24) and 0xff).toByte()
        out[at + 1] = ((offset ushr 16) and 0xff).toByte()
        out[at + 2] = ((offset ushr 8) and 0xff).toByte()
        out[at + 3] = (offset and 0xff).toByte()
    }
}
