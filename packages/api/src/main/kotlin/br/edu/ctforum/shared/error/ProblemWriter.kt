package br.edu.ctforum.shared.error

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/**
 * Single place that builds the RFC 9457 error body with the stable `code` (plan door 3).
 * `type` is omitted: RFC 9457 defines an absent `type` as `about:blank`.
 */
@Component
class ProblemWriter(
    private val mapper: JsonMapper,
) {
    /** A new problem body; a `null` [code] becomes the one of the status. */
    fun problem(
        status: HttpStatus,
        title: String,
        detail: String,
        code: String? = null,
    ): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).also {
            it.title = title
            it.setProperty("code", code ?: codeFor(status.value()))
        }

    /** Completes a body Spring built for a framework exception (405, 406, 415, 400...) with `title`, `detail` and `code`. */
    fun enrich(
        body: ProblemDetail,
        status: HttpStatus,
    ): ProblemDetail {
        if (body.title == null) body.title = status.reasonPhrase
        if (body.detail == null) body.detail = status.reasonPhrase
        body.setProperty("code", codeFor(status.value()))
        return body
    }

    /**
     * Writes the problem to the response, for code outside MVC (security filters), where advices do not apply. A `null`
     * [code] becomes the one of the status, and a `null` [title] its reason phrase.
     */
    fun write(
        response: HttpServletResponse,
        status: HttpStatus,
        detail: String,
        code: String? = null,
        title: String? = null,
    ) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.characterEncoding = "UTF-8"
        response.writer.write(mapper.writeValueAsString(problem(status, title ?: status.reasonPhrase, detail, code)))
    }

    companion object {
        fun codeFor(status: Int): String =
            when (status) {
                400 -> "validation_failed"
                401 -> "unauthenticated"
                403 -> "forbidden"
                404 -> "not_found"
                405 -> "method_not_allowed"
                406 -> "not_acceptable"
                415 -> "unsupported_media_type"
                500 -> "internal_error"
                in 400..499 -> "client_error"
                else -> "internal_error"
            }
    }
}
