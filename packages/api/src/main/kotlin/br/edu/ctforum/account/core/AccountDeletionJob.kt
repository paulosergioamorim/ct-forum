package br.edu.ctforum.account.core

import br.edu.ctforum.account.persistence.AccountDeletionRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * Every hour, erases the accounts that are due and, 24 hours after an administrator confirmed that the Keycloak user is
 * gone, erases once more and drops the request. Each account is taken on its own: one that fails stays as it was, does
 * not hold back the others and is tried again at the next run. It calls nothing outside the API: the administrators are
 * told of an erased account by an email that [AccountEraser] stores.
 */
@Component
class AccountDeletionJob(
    private val deletions: AccountDeletionRepository,
    private val eraser: AccountEraser,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "PT1H")
    fun run() {
        val now = clock.instant()
        eachOf(deletions.findDue(now), "was not erased") { eraser.eraseIfDue(it, now) }
        val settledBefore = AccountPolicy.settledBefore(now)
        eachOf(deletions.findSettled(settledBefore), "was not erased a last time") { eraser.forgetIfSettled(it, settledBefore) }
    }

    private fun eachOf(
        subs: List<UUID>,
        failure: String,
        step: (UUID) -> Unit,
    ) {
        subs.forEach { sub ->
            try {
                step(sub)
            } catch (e: RuntimeException) {
                // The pseudonym is not logged next to the sub: the log would lead from one to the other.
                log.error("The account {} {} and will be tried again", sub, failure, e)
            }
        }
    }
}
