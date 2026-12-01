package br.edu.ctforum.shared

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
class ApiExceptionHandler(
    private val problems: ProblemWriter,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(NoResourceFoundException::class)
    fun notFound() = respond(HttpStatus.NOT_FOUND, "not_found", "Resource not found")

    // Rethrown so Spring Security's handlers produce the 401/403 problem.
    @ExceptionHandler(AccessDeniedException::class)
    fun accessDenied(ex: AccessDeniedException): Nothing = throw ex

    @ExceptionHandler(Exception::class)
    fun unexpected(ex: Exception): ResponseEntity<ProblemDetail> {
        log.error("Unhandled exception", ex)
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Unexpected error")
    }

    private fun respond(
        status: HttpStatus,
        code: String,
        title: String,
    ): ResponseEntity<ProblemDetail> =
        ResponseEntity
            .status(status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problems.problem(status, code, title))
}
