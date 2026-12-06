package br.edu.ctforum.security.internal

import br.edu.ctforum.security.RateLimitAction
import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

/** Burst size and how often one token comes back, per action. Defaults are the plan's values (`application.yaml` overrides). */
@ConfigurationProperties("forum.rate-limit")
data class RateLimitProperties(
    val post: Limit = Limit(3, Duration.ofMinutes(5)),
    val comment: Limit = Limit(10, Duration.ofSeconds(30)),
    val vote: Limit = Limit(60, Duration.ofSeconds(1)),
    val report: Limit = Limit(5, Duration.ofMinutes(2)),
    val upload: Limit = Limit(20, Duration.ofSeconds(30)),
    val export: Limit = Limit(3, Duration.ofMinutes(20)),
    val read: Limit = Limit(120, Duration.ofMillis(250)),
    val search: Limit = Limit(30, Duration.ofMillis(500)),
) {
    data class Limit(
        val capacity: Long,
        val refillPeriod: Duration,
    )

    fun of(action: RateLimitAction): Limit =
        when (action) {
            RateLimitAction.POST -> post
            RateLimitAction.COMMENT -> comment
            RateLimitAction.VOTE -> vote
            RateLimitAction.REPORT -> report
            RateLimitAction.UPLOAD -> upload
            RateLimitAction.EXPORT -> export
            RateLimitAction.READ -> read
            RateLimitAction.SEARCH -> search
        }
}

/** What spending a token answers. */
sealed interface RateDecision {
    data object Allowed : RateDecision

    data class Limited(
        val retryAfterSeconds: Long,
    ) : RateDecision
}
