package br.edu.ctforum.web

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.internal.ApiExceptionHandler
import br.edu.ctforum.shared.internal.ProblemWriterImpl
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import tools.jackson.databind.json.JsonMapper
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiExceptionTest {
    private val handler = ApiExceptionHandler(ProblemWriterImpl(JsonMapper.builder().build()))

    @Test
    fun `a domain error keeps its status and its stable code`() {
        val response = handler.domainError(ApiException(HttpStatus.CONFLICT, "content_removed", "The post was removed."))
        assertEquals(409, response.statusCode.value())
        assertEquals("content_removed", response.body?.properties?.get("code"))
        assertEquals("The post was removed.", response.body?.detail)
        assertEquals("Conflict", response.body?.title)
    }

    @Test
    fun `a code missing from the documented list is rejected`() {
        assertFailsWith<IllegalArgumentException> { ApiException(HttpStatus.CONFLICT, "made_up", "x") }
    }
}
