package br.edu.ctforum.web

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.internal.ApiExceptionHandler
import br.edu.ctforum.shared.internal.ProblemWriterImpl
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.mock.web.MockHttpServletResponse
import tools.jackson.databind.json.JsonMapper
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiExceptionTest {
    private val writer = ProblemWriterImpl(JsonMapper.builder().build())
    private val handler = ApiExceptionHandler(writer)

    @Test
    fun `a domain error keeps its status and its stable code`() {
        val response = handler.domainError(ApiException(HttpStatus.CONFLICT, "content_removed", "The post was removed."))
        assertEquals(409, response.statusCode.value())
        assertEquals("content_removed", response.body?.properties?.get("code"))
        assertEquals("The post was removed.", response.body?.detail)
        assertEquals("Conflict", response.body?.title)
    }

    @Test
    fun `the errors raised in more than one place keep their status, code and detail`() {
        val errors =
            listOf(
                ApiException.validation("what is wrong"),
                ApiException.contentRemoved(),
                ApiException.postNotFound(),
                ApiException.commentNotFound(),
            )

        assertEquals(
            listOf(
                "400 validation_failed what is wrong",
                "409 content_removed This content was deleted or removed.",
                "404 post_not_found Post not found.",
                "404 comment_not_found Comment not found.",
            ),
            errors.map { "${it.status.value()} ${it.code} ${it.detail}" },
        )
    }

    @Test
    fun `a problem written without a title takes the reason phrase of its status`() {
        val response = MockHttpServletResponse()

        writer.write(response, HttpStatus.TOO_MANY_REQUESTS, "slow down", "rate_limited")

        assertEquals(
            "Too Many Requests",
            JsonMapper
                .builder()
                .build()
                .readTree(response.contentAsString)["title"]
                .asString(),
        )
    }

    @Test
    fun `a code missing from the documented list is rejected`() {
        assertFailsWith<IllegalArgumentException> { ApiException(HttpStatus.CONFLICT, "made_up", "x") }
    }
}
