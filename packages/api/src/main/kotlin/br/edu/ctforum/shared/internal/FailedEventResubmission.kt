package br.edu.ctforum.shared.internal

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.modulith.events.EventPublication
import org.springframework.modulith.events.FailedEventPublications
import org.springframework.modulith.events.ResubmissionOptions
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Duration

/** Turns on `@Scheduled` for the resubmission job; the staleness monitor of Spring Modulith needs it too. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class EventSchedulingConfig

/**
 * Sends again what a listener failed to consume (AD-035): every minute, each `FAILED` publication older than
 * [MIN_AGE] with fewer than [MAX_ATTEMPTS] attempts. One that used them all stays `FAILED` and is logged on every run
 * until someone deals with it. Publications left half-way (a crash) become `FAILED` through the staleness settings in
 * `application.yaml`.
 *
 * A publication whose stored event can no longer be read (an event class changed in a way old JSON does not fit) is
 * set aside as `ABANDONED`, a status of the registry that nothing sends again, and logged once. The library reads the
 * oldest first and one unreadable row ends the whole run, so it must leave the queue before the library gets to it.
 * Nothing is lost: once the code can read it again, set its status back to `FAILED` by SQL.
 */
@Component
class FailedEventResubmission(
    private val publications: FailedEventPublications,
    private val jdbc: JdbcTemplate,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "PT1M")
    fun resubmit() =
        publications.resubmit(
            ResubmissionOptions
                .defaults()
                .withMinAge(MIN_AGE)
                // The registry reads the oldest first and filters afterwards: with a bounded batch, the exhausted
                // publications would in time fill it and nothing newer would ever be sent again.
                .withBatchSize(Int.MAX_VALUE)
                .withFilter { isReadable(it) && hasAttemptsLeft(it) },
        )

    /** The event is converted from its JSON only when asked for, so asking is the test. */
    private fun isReadable(publication: EventPublication): Boolean =
        try {
            publication.event
            true
        } catch (e: RuntimeException) {
            jdbc.update("UPDATE event_publication SET status = 'ABANDONED' WHERE id = ?", publication.identifier)
            log.error("Event publication {} cannot be read and is now ABANDONED", publication.identifier, e)
            false
        }

    private fun hasAttemptsLeft(publication: EventPublication): Boolean {
        if (publication.completionAttempts < MAX_ATTEMPTS) return true
        log.warn(
            "Event publication {} stays FAILED after {} attempts",
            publication.identifier,
            publication.completionAttempts,
        )
        return false
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
        val MIN_AGE: Duration = Duration.ofMinutes(1)
    }
}
