package br.edu.ctforum.shared

import org.springframework.http.HttpStatus

/** A domain rule that failed: becomes a problem+json with this status and the stable [code] (plan phase-1 door 7). */
class ApiException(
    val status: HttpStatus,
    val code: String,
    val detail: String,
) : RuntimeException("$code: $detail") {
    init {
        require(code in ProblemWriter.CODES) { "Undocumented error code: $code" }
    }
}
