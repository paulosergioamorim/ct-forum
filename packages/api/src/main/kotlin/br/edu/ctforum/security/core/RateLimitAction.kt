package br.edu.ctforum.security.core

/** The actions a user may repeat too fast (plan phase-3, `Assumptions`: one bucket per action, not per target). */
enum class RateLimitAction {
    POST,
    COMMENT,
    VOTE,
    REPORT,
    UPLOAD,
    EXPORT,

    /** Every other `GET` under `/api/v1`, counted without being listed (AD-066). */
    READ,

    /** The post search, which runs a text query. */
    SEARCH,
}
