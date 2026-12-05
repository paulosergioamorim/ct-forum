package br.edu.ctforum.content

import jakarta.validation.constraints.NotNull

/** The target's `score` after the change and the caller's own vote (0 when none). */
data class VoteResponse(
    val score: Int,
    val myVote: Int,
)

/** `value` must be 1 or -1; the service rejects anything else with `validation_failed`. */
data class VoteRequest(
    @field:NotNull val value: Int?,
)
