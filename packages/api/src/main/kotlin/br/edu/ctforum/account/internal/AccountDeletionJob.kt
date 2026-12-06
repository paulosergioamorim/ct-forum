package br.edu.ctforum.account.internal

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Turns on `@Scheduled` for [AccountDeletionJob]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AccountSchedulingConfig

/**
 * Takes, every hour, each deletion one step further: erases the accounts that are due, deletes the Keycloak user of the
 * erased ones and, 24 hours after that, erases once more and drops the request. Each account is taken on its own: one
 * that fails stays as it was, does not hold back the others and is tried again at the next run.
 */
@Component
class AccountDeletionJob(
    private val deletions: AccountDeletionRepository,
    private val eraser: AccountEraser,
    private val identities: KeycloakUsers,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "PT1H")
    fun run() {
        val now = clock.instant()
        eachOf(deletions.findDue(now), "was not erased") { eraser.eraseIfDue(it, now) }
        // Outside a transaction: nothing is held while Keycloak answers. Deleting twice is harmless.
        eachOf(deletions.findAwaitingIdentityDeletion(), "still has its Keycloak user") {
            identities.delete(it)
            deletions.markIdentityDeleted(it, clock.instant().truncatedTo(ChronoUnit.MICROS))
        }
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
