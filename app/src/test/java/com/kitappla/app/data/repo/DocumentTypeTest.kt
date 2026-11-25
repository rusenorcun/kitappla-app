package com.kitappla.app.data.repo

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

/** Belge türü içerikten belirlenir: sunucu uzantıyı sihirli baytlarla karşılaştırır. */
class DocumentTypeTest {
    @Test
    fun detectsByMagicBytes() {
        assertEquals(DocumentType.PDF, DocumentType.detect("%PDF-1.7".toByteArray()))
        assertEquals(DocumentType.JPG, DocumentType.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        assertEquals(DocumentType.PNG, DocumentType.detect(png))
        assertEquals("png", DocumentType.detect(png)!!.extension)
    }

    @Test
    fun rejectsOtherContent() {
        assertNull(DocumentType.detect("<html>".toByteArray()))
        assertNull(DocumentType.detect(ByteArray(0)))
        assertNull(DocumentType.detect(byteArrayOf(0x25, 0x50)))
    }

    @Test
    fun readsAtMostTheLimit() {
        val data = ByteArray(20_000) { it.toByte() }
        assertEquals(10_001, ByteArrayInputStream(data).readNBytesCompat(10_001).size)
        assertArrayEquals(data, ByteArrayInputStream(data).readNBytesCompat(50_000))
    }
}
