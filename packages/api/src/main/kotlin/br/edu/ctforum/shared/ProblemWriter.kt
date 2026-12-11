package br.edu.ctforum.shared

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus

/**
 * Writes the RFC 9457 error body with the stable `code`. A `null` [code] becomes the one of the status, and a `null`
 * title its reason phrase.
 */
interface ProblemWriter {
    /** Writes the problem to the response, for code outside MVC (security filters), where advices do not apply. */
    fun write(
        response: HttpServletResponse,
        status: HttpStatus,
        detail: String,
        code: String? = null,
        title: String? = null,
    )
}
