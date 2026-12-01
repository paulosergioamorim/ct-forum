package br.edu.ctforum.shared

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
class ApiExceptionHandler {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(NoResourceFoundException::class)
    fun notFound(): ResponseEntity<ProblemDetail> = problem(HttpStatus.NOT_FOUND, "not_found", "Resource not found")

    @ExceptionHandler(Exception::class)
    fun unexpected(ex: Exception): ResponseEntity<ProblemDetail> {
        log.error("Unhandled exception", ex)
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Unexpected error")
    }

    companion object {
        fun problem(
            status: HttpStatus,
            code: String,
            title: String,
        ): ResponseEntity<ProblemDetail> {
            val body = ProblemDetail.forStatus(status)
            body.title = title
            body.setProperty("code", code)
            return ResponseEntity
                .status(status)
                .contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON)
                .body(body)
        }
    }
}
