package br.edu.ctforum.content.attachment

import br.edu.ctforum.content.attachment.internal.AttachmentType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** The rules of each accepted type (plan attachments criteria 11, 12 and 16). */
class AttachmentLimitsTest {
    @Test
    fun `criterion 11 - these seven types are accepted and no other`() {
        val accepted =
            listOf("image/jpeg", "image/png", "image/webp", "image/gif", "application/pdf", "video/mp4", "video/webm")
        assertEquals(accepted, AttachmentType.entries.map { it.contentType })
        listOf("image/svg+xml", "text/html", "application/zip", "video/quicktime", "IMAGE/PNG", "image/png; charset=x", "")
            .forEach { assertEquals(null, AttachmentType.of(it), it) }
    }

    @Test
    fun `criterion 12 - a video may have 100 MiB, an image and a PDF 10 MiB`() {
        AttachmentType.entries.forEach {
            val expected = if (it == AttachmentType.MP4 || it == AttachmentType.WEBM) 104857600L else 10485760L
            assertEquals(expected, it.maxSize, it.contentType)
        }
    }

    @Test
    fun `criterion 16 - only a PDF is sent as a download, under its name`() {
        AttachmentType.entries.filter { it != AttachmentType.PDF }.forEach {
            assertEquals("inline", it.disposition("a.bin"), it.contentType)
        }
        val plain = AttachmentType.PDF.disposition("lista 1.pdf")
        assertEquals(true, plain.startsWith("attachment;"), plain)
        assertEquals(true, "filename*=UTF-8''lista%201.pdf" in plain, plain)
        val accented = AttachmentType.PDF.disposition("relatório \"final\".pdf")
        assertEquals(true, "filename*=UTF-8''relat%C3%B3rio%20%22final%22.pdf" in accented, accented)
        assertEquals(true, accented.all { it.code in 32..126 }, accented)
    }
}
