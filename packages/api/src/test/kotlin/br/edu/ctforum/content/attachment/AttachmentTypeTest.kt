package br.edu.ctforum.content.attachment

import br.edu.ctforum.content.attachment.internal.AttachmentType
import br.edu.ctforum.content.attachment.internal.AttachmentType.GIF
import br.edu.ctforum.content.attachment.internal.AttachmentType.JPEG
import br.edu.ctforum.content.attachment.internal.AttachmentType.MP4
import br.edu.ctforum.content.attachment.internal.AttachmentType.PDF
import br.edu.ctforum.content.attachment.internal.AttachmentType.PNG
import br.edu.ctforum.content.attachment.internal.AttachmentType.WEBM
import br.edu.ctforum.content.attachment.internal.AttachmentType.WEBP
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class AttachmentTypeTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun text(value: String) = value.toByteArray(Charsets.US_ASCII)

    private val heads =
        mapOf(
            JPEG to bytes(0xFF, 0xD8, 0xFF, 0xE0),
            PNG to bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
            WEBP to text("RIFF1234WEBPVP8 "),
            PDF to text("%PDF-1.7"),
            MP4 to bytes(0, 0, 0, 0x18) + text("ftypmp42"),
            WEBM to bytes(0x1A, 0x45, 0xDF, 0xA3),
        )

    @Test
    fun `criterion 2 - each head reads as its type and as no other`() {
        heads.forEach { (type, head) -> assertEquals(listOf(type), AttachmentType.entries.filter { it.matches(head) }) }
        listOf("GIF87a", "GIF89a").forEach { assertEquals(listOf(GIF), AttachmentType.entries.filter { t -> t.matches(text(it)) }) }
    }

    @Test
    fun `criterion 2 - html, an empty file, a cut signature and a RIFF that is not WEBP match nothing`() {
        listOf(text("<html><body>"), ByteArray(0), bytes(0x89, 0x50, 0x4E), text("RIFF1234WAVEfmt "))
            .forEach { head -> assertEquals(emptyList(), AttachmentType.entries.filter { it.matches(head) }) }
    }
}
