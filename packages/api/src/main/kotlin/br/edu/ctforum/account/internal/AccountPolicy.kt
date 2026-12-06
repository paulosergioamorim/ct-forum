package br.edu.ctforum.account.internal

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.time.Duration
import java.time.Instant

/** Pure rules of the account module (AD-003). No I/O, so a unit test reaches them. */
object AccountPolicy {
    /** How long a deletion waits, and may be cancelled, before the account is erased. */
    val GRACE_PERIOD: Duration = Duration.ofDays(7)

    fun effectiveAt(requestedAt: Instant): Instant = requestedAt.plus(GRACE_PERIOD)

    /**
     * How long a request outlives the deletion of the identity: by then every token of the account has expired and what
     * was being written under its `sub` has landed.
     */
    val SETTLE_PERIOD: Duration = Duration.ofHours(24)

    /** At [now], a request whose identity was deleted at this instant or before is ready to be dropped. */
    fun settledBefore(now: Instant): Instant = now.minus(SETTLE_PERIOD)

    /** The caller confirms a deletion with its own nickname, in any letter case. */
    fun requireOwnNickname(
        given: String,
        current: String?,
    ) {
        if (!given.equals(current, ignoreCase = true)) {
            throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "nickname_mismatch", "That is not your nickname.")
        }
    }
}
