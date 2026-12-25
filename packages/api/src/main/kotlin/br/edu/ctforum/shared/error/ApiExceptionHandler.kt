package br.edu.ctforum.shared.error

import org.apache.tomcat.util.http.InvalidParameterException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler
import tools.jackson.core.exc.StreamReadException
import tools.jackson.databind.DatabindException

/** One invalid member of a request body, an item of the `errors` extension of a problem (AD-044). */
data class InvalidField(
    val field: String,
    val detail: String,
)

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

    /** A body that was read and broke the constraints of its DTO: each broken one is listed in `errors`. */
    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val errors =
            ex.bindingResult.fieldErrors
                .map { InvalidField(it.field, it.defaultMessage.orEmpty()) }
                .sortedWith(compareBy({ it.field }, { it.detail }))
        return handleExceptionInternal(ex, invalid(status, "The request has invalid fields.", errors), headers, status, request)
    }

    /**
     * A body that could not be read: bad JSON is told by line and column, a value of the wrong type by its field. The
     * message of the parser is not passed on, because it names classes of the application.
     */
    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val problem =
            when (val cause = ex.cause) {
                is StreamReadException -> {
                    val at = cause.location
                    invalid(status, "The request body is not valid JSON (line ${at.lineNr}, column ${at.columnNr}).")
                }

                is DatabindException -> {
                    val field = fieldOf(cause)
                    if (field.isEmpty()) {
                        invalid(status, "The request body does not have the expected shape.")
                    } else {
                        invalid(status, "The request has invalid fields.", listOf(InvalidField(field, "invalid value")))
                    }
                }

                else -> {
                    invalid(status, "The request body is missing or could not be read.")
                }
            }
        return handleExceptionInternal(ex, problem, headers, status, request)
    }

    private fun invalid(
        status: HttpStatusCode,
        detail: String,
        errors: List<InvalidField> = emptyList(),
    ): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).also {
            if (errors.isNotEmpty()) it.setProperty("errors", errors)
        }

    /** Where in the body the value is, written as Spring writes a field: `a.b[0]`. */
    private fun fieldOf(cause: DatabindException): String =
        cause.path.fold("") { field, step ->
            when {
                step.propertyName == null -> "$field[${step.index}]"
                field.isEmpty() -> step.propertyName
                else -> "$field.${step.propertyName}"
            }
        }

    /** A query string Tomcat cannot split into parameters, such as `?=x`. */
    @ExceptionHandler(InvalidParameterException::class)
    fun unreadableQuery(ex: InvalidParameterException): ResponseEntity<ProblemDetail> =
        domainError(ApiException.validation("The query string is not valid."))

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
