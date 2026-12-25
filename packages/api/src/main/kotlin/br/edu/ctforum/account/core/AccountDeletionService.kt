package br.edu.ctforum.account.core

import br.edu.ctforum.account.internal.AccountDeletionRepository
import br.edu.ctforum.account.internal.AccountPolicy
import br.edu.ctforum.account.internal.DeletionResponse
import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.shared.error.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Asking for the deletion of the own account, reading the request and cancelling it (plan lgpd S2). */
@Service
class AccountDeletionService(
    private val repository: AccountDeletionRepository,
    private val profiles: ProfileService,
    private val clock: Clock,
) {
    /** 422 `nickname_mismatch` unless [nickname] is the caller's; 409 `deletion_already_requested` when there is one. */
    @Transactional
    fun request(
        sub: UUID,
        nickname: String,
        eraseContent: Boolean,
    ): DeletionResponse {
        AccountPolicy.requireOwnNickname(nickname, profiles.findDtos(setOf(sub))[sub]?.nickname)
        // The precision of the column, so what is answered now is what is read later.
        val requestedAt = clock.instant().truncatedTo(ChronoUnit.MICROS)
        val effectiveAt = AccountPolicy.effectiveAt(requestedAt)
        if (repository.insertIfAbsent(sub, UUID.randomUUID(), requestedAt, effectiveAt, eraseContent) == 0) {
            throw ApiException(HttpStatus.CONFLICT, "deletion_already_requested", "The deletion of this account was already requested.")
        }
        return DeletionResponse(requestedAt, effectiveAt, eraseContent)
    }

    /** 404 `deletion_not_requested` when there is none. */
    @Transactional(readOnly = true)
    fun find(sub: UUID): DeletionResponse {
        val deletion = repository.findById(sub).orElseThrow { notRequested() }
        return DeletionResponse(deletion.requestedAt, deletion.effectiveAt, deletion.eraseContent)
    }

    /** Whether the account was deleted, although its tokens may still be valid. */
    @Transactional(readOnly = true)
    fun isErased(sub: UUID): Boolean = repository.existsBySubAndErasedAtIsNotNull(sub)

    /** 404 `deletion_not_requested` when there is none; 409 `deletion_in_progress` once the account is erased. */
    @Transactional
    fun cancel(sub: UUID) {
        if (repository.deleteUnlessErased(sub) == 1) return
        // Read after the delete: a request made in between is not erased, and the cancellation came before it.
        if (repository.findById(sub).orElse(null)?.erasedAt == null) throw notRequested()
        throw ApiException(HttpStatus.CONFLICT, "deletion_in_progress", "The account is already being deleted.")
    }

    private fun notRequested() =
        ApiException(HttpStatus.NOT_FOUND, "deletion_not_requested", "The deletion of this account was not requested.")
}
