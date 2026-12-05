package br.edu.ctforum.web

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.internal.ProblemWriterImpl
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProblemCodesTest {
    @Test
    fun `every status maps to the documented stable code`() {
        val expected =
            mapOf(
                400 to "validation_failed",
                401 to "unauthenticated",
                403 to "forbidden",
                404 to "not_found",
                405 to "method_not_allowed",
                406 to "not_acceptable",
                415 to "unsupported_media_type",
                409 to "client_error",
                500 to "internal_error",
                503 to "internal_error",
            )
        expected.forEach { (status, code) -> assertEquals(code, ProblemWriterImpl.codeFor(status), "status $status") }
        assertTrue(expected.values.all { it in ApiException.CODES })
    }
}
