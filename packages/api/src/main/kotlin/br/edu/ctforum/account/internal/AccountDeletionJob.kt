package br.edu.ctforum.account.internal

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock

/** Turns on `@Scheduled` for [AccountDeletionJob]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class AccountSchedulingConfig

/**
 * Erases, every hour, the accounts whose deletion is due, each in a transaction of its own: one that fails changes
 * nothing of that account, does not hold back the others and is tried again at the next run.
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
        deletions.findDue(now).forEach { sub ->
            try {
                eraser.eraseIfDue(sub, now)
            } catch (e: RuntimeException) {
                // The pseudonym is not logged next to the sub: the log would lead from one to the other.
                log.error("The account {} was not erased and will be tried again", sub, e)
            }
        }
    }
}
