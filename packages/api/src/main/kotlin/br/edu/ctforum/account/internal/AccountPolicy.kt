package br.edu.ctforum.account.internal

import br.edu.ctforum.shared.error.ApiException
import org.springframework.http.HttpStatus
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Pure rules of the account module (AD-003). No I/O, so a unit test reaches them. */
object AccountPolicy {
    /** How long a deletion waits, and may be cancelled, before the account is erased. */
    val GRACE_PERIOD: Duration = Duration.ofDays(7)

    fun effectiveAt(requestedAt: Instant): Instant = requestedAt.plus(GRACE_PERIOD)

    /**
     * Where an administrator of Keycloak finds the user [sub] of the realm [issuerUri], which is
     * `<keycloak>/realms/<realm>`: the page of the user in the console of the `master` realm (plan lgpd door 5).
     */
    fun consoleUserUrl(
        issuerUri: String,
        sub: UUID,
    ): String {
        val realms = issuerUri.lastIndexOf(REALMS)
        check(realms >= 0) { "The issuer $issuerUri is not a Keycloak realm" }
        val keycloak = issuerUri.substring(0, realms)
        val realm = issuerUri.substring(realms + REALMS.length)
        return "$keycloak/admin/master/console/#/$realm/users/$sub/settings"
    }

    private const val REALMS = "/realms/"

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
