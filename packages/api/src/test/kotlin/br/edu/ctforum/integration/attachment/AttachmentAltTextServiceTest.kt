package br.edu.ctforum.integration.attachment

import br.edu.ctforum.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.support.StorageIntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The description of an image (plan web-image-preview criteria 1-3): what is stored, read from the row. */
@StorageIntegrationTest
class AttachmentAltTextServiceTest {
    @Autowired
    lateinit var attachments: AttachmentServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private fun altOf(
        contentType: String,
        altText: String?,
    ): String? {
        val owner = UUID.randomUUID()
        val upload = attachments.requestUpload(owner, "arquivo", contentType, 64, isStaff = false)
        attachments.describe(upload.id, owner, altText)
        return jdbc.queryForList("SELECT alt_text FROM attachment WHERE id = ?", String::class.java, upload.id).single()
    }

    @Test
    fun `an image keeps its description`() {
        assertEquals("Gráfico de limites", altOf("image/png", "Gráfico de limites"))
    }

    @Test
    fun `a file that is not an image keeps none`() {
        assertNull(altOf("application/pdf", "Resumo"))
    }

    @Test
    fun `no description is null`() {
        assertNull(altOf("image/png", null))
    }

    @Test
    fun `300 characters are kept`() {
        assertEquals("a".repeat(300), altOf("image/png", "a".repeat(300)))
    }
}
