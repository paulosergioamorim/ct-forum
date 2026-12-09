package br.edu.ctforum.shared

import org.springframework.http.HttpStatus

const val DEFAULT_LIMIT = 20
const val MAX_LIMIT = 50

/** The size of a page: [DEFAULT_LIMIT] when [limit] is absent, 400 `validation_failed` outside 1 to [MAX_LIMIT]. */
fun limitOf(limit: Int?): Int {
    val size = limit ?: DEFAULT_LIMIT
    if (size in 1..MAX_LIMIT) return size
    throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "limit must be between 1 and $MAX_LIMIT.")
}
