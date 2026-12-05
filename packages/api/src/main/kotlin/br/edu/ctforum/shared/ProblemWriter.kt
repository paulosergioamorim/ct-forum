package br.edu.ctforum.shared

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail

/**
 * Single place that builds the RFC 9457 error body with the stable `code` (plan door 3). A `null` [code] becomes the
 * one of the status. `type` is omitted: RFC 9457 defines an absent `type` as `about:blank`.
 */
interface ProblemWriter {
    /** A new problem body. */
    fun problem(
        status: HttpStatus,
        title: String,
        detail: String,
        code: String? = null,
    ): ProblemDetail

    /** Completes a body Spring built for a framework exception (405, 406, 415, 400...) with `title`, `detail` and `code`. */
    fun enrich(
        body: ProblemDetail,
        status: HttpStatus,
    ): ProblemDetail

    /** Writes the problem to the response, for code outside MVC (security filters), where advices do not apply. */
    fun write(
        response: HttpServletResponse,
        status: HttpStatus,
        title: String,
        detail: String,
        code: String? = null,
    )
}
