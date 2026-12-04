package br.edu.ctforum.shared

import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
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
 */
@Component
class FailedEventResubmission(
    private val publications: FailedEventPublications,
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
                .withFilter(::hasAttemptsLeft),
        )

    private fun hasAttemptsLeft(publication: EventPublication): Boolean {
        if (publication.completionAttempts < MAX_ATTEMPTS) return true
        log.warn(
            "Event publication {} of {} stays FAILED after {} attempts",
            publication.identifier,
            publication.event.javaClass.simpleName,
            publication.completionAttempts,
        )
        return false
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
        val MIN_AGE: Duration = Duration.ofMinutes(1)
    }
}
