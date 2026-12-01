package br.edu.ctforum.shared

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/** Single place that builds the RFC 9457 error body with the stable `code` (plan door 3). */
@Component
class ProblemWriter(
    private val mapper: JsonMapper,
) {
    fun problem(
        status: HttpStatus,
        code: String,
        title: String,
    ): ProblemDetail =
        ProblemDetail.forStatus(status).also {
            it.title = title
            it.setProperty("code", code)
        }

    /** For code that runs outside MVC (security filters), where @RestControllerAdvice does not apply. */
    fun write(
        response: HttpServletResponse,
        status: HttpStatus,
        code: String,
        title: String,
    ) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.characterEncoding = "UTF-8"
        response.writer.write(mapper.writeValueAsString(problem(status, code, title)))
    }
}
