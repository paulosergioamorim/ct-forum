package br.edu.ctforum.content.post.internal

import br.edu.ctforum.shared.error.ApiException

/**
 * How far back the `top` feed looks. [value] is what the `period` query parameter carries, matched exactly; [days] is
 * `null` when nothing is left out.
 */
enum class FeedPeriod(
    val value: String,
    val days: Long?,
) {
    DAY("day", 1),
    WEEK("week", 7),
    MONTH("month", 30),
    ALL("all", null),
    ;

    companion object {
        /** An absent parameter means [WEEK]; anything else that is not a [value], empty included, is 400. */
        fun parse(value: String?): FeedPeriod {
            if (value == null) return WEEK
            return entries.firstOrNull { it.value == value }
                ?: throw ApiException.validation("period must be one of ${entries.joinToString { it.value }}.")
        }
    }
}
