package br.edu.ctforum.shared

import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * Framework client errors (404, 405, 406, 415, 400...) keep their own status through
 * [ResponseEntityExceptionHandler]; only genuinely unhandled exceptions become 500.
 */
@RestControllerAdvice
class ApiExceptionHandler(
    private val problems: ProblemWriter,
) : ResponseEntityExceptionHandler() {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun handleExceptionInternal(
        ex: Exception,
        body: Any?,
        headers: HttpHeaders,
        statusCode: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val problem = body as? ProblemDetail ?: ProblemDetail.forStatus(statusCode)
        problems.enrich(problem, HttpStatus.valueOf(statusCode.value()))
        val responseHeaders = HttpHeaders()
        responseHeaders.addAll(headers)
        responseHeaders.contentType = MediaType.APPLICATION_PROBLEM_JSON
        return ResponseEntity.status(statusCode).headers(responseHeaders).body(problem)
    }

    // Rethrown so Spring Security's handlers produce the 401/403 problem.
    @ExceptionHandler(AccessDeniedException::class)
    fun accessDenied(ex: AccessDeniedException): Nothing = throw ex

    @ExceptionHandler(ApiException::class)
    fun domainError(ex: ApiException): ResponseEntity<ProblemDetail> =
        ResponseEntity
            .status(ex.status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problems.problem(ex.status, ex.status.reasonPhrase, ex.detail, ex.code))

    @ExceptionHandler(Exception::class)
    fun unexpected(ex: Exception): ResponseEntity<ProblemDetail> {
        log.error("Unhandled exception", ex)
        val status = HttpStatus.INTERNAL_SERVER_ERROR
        return ResponseEntity
            .status(status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problems.problem(status, "Unexpected error", "An unexpected error occurred."))
    }
}
