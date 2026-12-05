package br.edu.ctforum.content.post.internal

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus

/** The orderings of a category feed. [value] is what the `sort` query parameter carries, matched exactly. */
enum class FeedSort(
    val value: String,
) {
    NEW("new"),
    TOP("top"),

    /** Votes and age together, by `post.hot_rank` (AD-045); `period` does not apply. */
    HOT("hot"),
    ;

    companion object {
        /** An absent parameter means [NEW]; anything else that is not a [value], empty included, is 400. */
        fun parse(value: String?): FeedSort {
            if (value == null) return NEW
            return entries.firstOrNull { it.value == value }
                ?: throw ApiException(
                    HttpStatus.BAD_REQUEST,
                    "validation_failed",
                    "sort must be one of ${entries.joinToString { it.value }}.",
                )
        }
    }
}
