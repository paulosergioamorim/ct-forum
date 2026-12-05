package br.edu.ctforum.security

/** The actions a user may repeat too fast (plan phase-3, `Assumptions`: one bucket per action, not per target). */
enum class RateLimitAction { POST, COMMENT, VOTE, REPORT, UPLOAD, EXPORT }
