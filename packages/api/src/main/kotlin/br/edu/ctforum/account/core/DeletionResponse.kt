package br.edu.ctforum.account.core

import java.time.Instant

/** The account is erased from [effectiveAt] on; until then the request can be cancelled. */
data class DeletionResponse(
    val requestedAt: Instant,
    val effectiveAt: Instant,
    val eraseContent: Boolean,
)
