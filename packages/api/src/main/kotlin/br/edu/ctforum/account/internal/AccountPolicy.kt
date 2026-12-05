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
