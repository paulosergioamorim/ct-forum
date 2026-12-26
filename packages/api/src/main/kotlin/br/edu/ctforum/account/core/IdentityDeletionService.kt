package br.edu.ctforum.account.core

import br.edu.ctforum.account.persistence.AccountDeletionRepository
import br.edu.ctforum.shared.error.ApiException
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * The identity of an erased account, which an administrator deletes by hand in the Keycloak console and confirms here:
 * the API holds no credential of Keycloak (plan lgpd door 5, AD-062).
 */
@Service
class IdentityDeletionService(
    private val repository: AccountDeletionRepository,
    private val clock: Clock,
    @param:Value($$"${spring.security.oauth2.resourceserver.jwt.issuer-uri}") private val issuerUri: String,
) {
    /** What awaits an administrator, the longest waiting first. */
    @Transactional(readOnly = true)
    fun pending(): PendingIdentityDeletionsResponse =
        PendingIdentityDeletionsResponse(
            repository.findAwaitingIdentityDeletion().map {
                PendingIdentityDeletionResponse(it.sub, requireNotNull(it.erasedAt), AccountPolicy.consoleUserUrl(issuerUri, it.sub))
            },
        )

    /**
     * Records that the Keycloak user of [sub] was deleted; a repeated confirmation changes nothing. 404
     * `deletion_not_requested` when there is no request; 409 `deletion_not_erased` before the account is erased.
     */
    @Transactional
    fun confirm(sub: UUID) {
        if (repository.markIdentityDeleted(sub, clock.instant().truncatedTo(ChronoUnit.MICROS)) == 1) return
        val deletion =
            repository.findById(sub).orElse(null)
                ?: throw ApiException(HttpStatus.NOT_FOUND, "deletion_not_requested", "The deletion of this account was not requested.")
        // Only a time already recorded answers as done: an erasure that commits right after the update leaves none.
        if (deletion.identityDeletedAt == null) {
            throw ApiException(HttpStatus.CONFLICT, "deletion_not_erased", "The account is not erased yet.")
        }
    }
}
