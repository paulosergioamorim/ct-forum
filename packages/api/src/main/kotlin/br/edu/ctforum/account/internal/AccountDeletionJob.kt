package br.edu.ctforum.account.internal

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Turns on `@Scheduled` for [AccountDeletionJob]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AccountSchedulingConfig

/**
 * Every hour, erases the accounts that are due and, 24 hours after an administrator confirmed that the Keycloak user is
 * gone, erases once more and drops the request. Each account is taken on its own: one that fails stays as it was, does
 * not hold back the others and is tried again at the next run. It calls nothing outside the API; what awaits an
 * administrator it only warns about, in the log (AD-062).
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
        warnOfPendingIdentities(now)
    }

    /** How many and how long, and nothing that names anyone (plan lgpd criterion 34): the list is a route for `ADMIN`. */
    private fun warnOfPendingIdentities(now: Instant) {
        val pending = deletions.findAwaitingIdentityDeletion()
        val oldest = pending.firstOrNull()?.erasedAt ?: return
        val waited = Duration.between(oldest, now)
        log.warn(
            "Erased accounts awaiting the deletion of their Keycloak user: {}; the oldest has waited {} days and {} hours. " +
                "See GET /api/v1/admin/account-deletions",
            pending.size,
            waited.toDays(),
            waited.toHoursPart(),
        )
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
