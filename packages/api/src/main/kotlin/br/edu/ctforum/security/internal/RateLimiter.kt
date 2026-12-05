package br.edu.ctforum.security.internal

import br.edu.ctforum.security.RateDecision
import br.edu.ctforum.security.RateLimitAction
import br.edu.ctforum.security.RateLimitProperties
import io.github.bucket4j.Bandwidth
import io.github.bucket4j.Bucket
import io.github.bucket4j.TimeMeter
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

/** Turns on `@Scheduled` for the idle-bucket sweep of [RateLimiter]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class RateLimitSchedulingConfig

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
