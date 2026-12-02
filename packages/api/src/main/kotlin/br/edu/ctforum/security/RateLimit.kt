package br.edu.ctforum.security

import io.github.bucket4j.Bandwidth
import io.github.bucket4j.Bucket
import io.github.bucket4j.TimeMeter
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/** The actions a user may repeat too fast (plan phase-3, `Assumptions`: one bucket per action, not per target). */
enum class RateLimitAction { POST, COMMENT, VOTE, REPORT }

/** Burst size and how often one token comes back, per action. Defaults are the plan's values (`application.yaml` overrides). */
@ConfigurationProperties("forum.rate-limit")
data class RateLimitProperties(
    val post: Limit = Limit(3, Duration.ofMinutes(5)),
    val comment: Limit = Limit(10, Duration.ofSeconds(30)),
    val vote: Limit = Limit(60, Duration.ofSeconds(1)),
    val report: Limit = Limit(5, Duration.ofMinutes(2)),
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
        }
}

/** Turns on `@Scheduled` for the idle-bucket sweep of [RateLimiter]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class RateLimitSchedulingConfig

/** Which request counts as which action. The one list of counted routes (plan phase-3 criterion 13). */
object RateLimitRoutes {
    private val counted: List<Triple<String, Regex, RateLimitAction>> =
        listOf(
            Triple("POST", Regex("^/api/v1/categories/[^/]+/posts$"), RateLimitAction.POST),
            Triple("POST", Regex("^/api/v1/posts/[^/]+/comments$"), RateLimitAction.COMMENT),
            Triple("PUT", Regex("^/api/v1/posts/[^/]+/vote$"), RateLimitAction.VOTE),
            Triple("PUT", Regex("^/api/v1/comments/[^/]+/vote$"), RateLimitAction.VOTE),
            Triple("POST", Regex("^/api/v1/posts/[^/]+/reports$"), RateLimitAction.REPORT),
            Triple("POST", Regex("^/api/v1/comments/[^/]+/reports$"), RateLimitAction.REPORT),
        )

    fun actionFor(
        method: String,
        path: String,
    ): RateLimitAction? = counted.firstOrNull { (m, pattern, _) -> m == method && pattern.matches(path) }?.third
}

sealed interface RateDecision {
    data object Allowed : RateDecision

    data class Limited(
        val retryAfterSeconds: Long,
    ) : RateDecision
}

/**
 * One token bucket per `(sub, action)`, in memory (plan phase-3 door 3). Time comes from the injectable [Clock]
 * (AD-022), so a test moves it instead of sleeping.
 */
@Component
class RateLimiter(
    private val properties: RateLimitProperties,
    private val clock: Clock,
) {
    private data class Key(
        val sub: UUID,
        val action: RateLimitAction,
    )

    private val buckets = ConcurrentHashMap<Key, Bucket>()

    private val meter =
        object : TimeMeter {
            override fun currentTimeNanos(): Long = clock.instant().let { it.epochSecond * NANOS + it.nano }

            override fun isWallClockBased(): Boolean = true
        }

    fun tryAcquire(
        sub: UUID,
        action: RateLimitAction,
    ): RateDecision {
        var decision: RateDecision = RateDecision.Allowed
        // One atomic step per key, so the eviction below cannot drop a bucket between the lookup and the spend.
        buckets.compute(Key(sub, action)) { _, existing ->
            val bucket = existing ?: newBucket(action)
            val probe = bucket.tryConsumeAndReturnRemaining(1)
            if (!probe.isConsumed) decision = RateDecision.Limited(retryAfterSeconds(probe.nanosToWaitForRefill))
            bucket
        }
        return decision
    }

    /** How many buckets the map holds right now. */
    fun activeBuckets(): Int = buckets.size

    /** Drops the buckets that are full again: a user with a full bucket behaves like one who never acted (plan criterion 18). */
    @Scheduled(fixedDelayString = "PT1M")
    fun evictIdle() {
        buckets.keys.forEach { key ->
            buckets.computeIfPresent(key) { _, bucket ->
                if (bucket.availableTokens >=
                    properties.of(key.action).capacity
                ) {
                    null
                } else {
                    bucket
                }
            }
        }
    }

    private fun newBucket(action: RateLimitAction): Bucket {
        val limit = properties.of(action)
        return Bucket
            .builder()
            .withCustomTimePrecision(meter)
            .addLimit(
                Bandwidth
                    .builder()
                    .capacity(limit.capacity)
                    .refillIntervally(1, limit.refillPeriod)
                    .build(),
            ).build()
    }

    companion object {
        private const val NANOS = 1_000_000_000L

        /** Whole seconds, rounded up, at least 1 (plan phase-3 criterion 2). */
        fun retryAfterSeconds(nanosToWait: Long): Long = max(1, (nanosToWait + NANOS - 1) / NANOS)
    }
}
