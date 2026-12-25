package br.edu.ctforum.moderation.core

import br.edu.ctforum.shared.error.ApiException

enum class CaseStatus {
    OPEN,
    RESOLVED,
    ;

    companion object {
        /** An absent parameter means [OPEN]; anything else that is not a name, empty included, is 400. */
        fun parse(value: String?): CaseStatus {
            if (value == null) return OPEN
            return entries.firstOrNull { it.name == value }
                ?: throw ApiException.validation("status must be ${entries.joinToString(" or ")}.")
        }
    }
}
