package br.edu.ctforum.attachment

import br.edu.ctforum.attachment.internal.UpdateAttachmentRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UpdateAttachmentRequestTest {
    private fun requestWith(altText: String?) = UpdateAttachmentRequest(altText)

    @Test
    fun `the description is trimmed`() {
        assertEquals("texto", requestWith("  texto  ").altText)
    }

    @Test
    fun `a blank description is none`() {
        assertNull(requestWith("   ").altText)
        assertNull(requestWith("").altText)
    }
}
