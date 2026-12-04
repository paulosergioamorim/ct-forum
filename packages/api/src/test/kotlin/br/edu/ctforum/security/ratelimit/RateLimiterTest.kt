package br.edu.ctforum.security.ratelimit

import br.edu.ctforum.security.RateDecision
import br.edu.ctforum.security.RateLimitAction
import br.edu.ctforum.security.RateLimitProperties
import br.edu.ctforum.security.RateLimitRoutes
import br.edu.ctforum.security.RateLimiter
import br.edu.ctforum.support.MovableClock
import org.junit.jupiter.api.Test
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plan phase-3 criteria 1, 2, 3, 5 and 7 without Spring: the bucket rule and its time come from a movable clock. */
class RateLimiterTest {
    private val clock = MovableClock()
    private val user = UUID.randomUUID()

    private fun limiter(properties: RateLimitProperties = RateLimitProperties()) = RateLimiter(properties, clock)

    private fun RateLimiter.post(sub: UUID = user) = tryAcquire(sub, RateLimitAction.POST)

    @Test
    fun `criterion 1 - the first 3 posts pass, the 4th is limited, another user is not affected`() {
        val limiter = limiter()
        repeat(3) { assertEquals(RateDecision.Allowed, limiter.post(), "post ${it + 1}") }
        assertTrue(limiter.post() is RateDecision.Limited)
        assertEquals(RateDecision.Allowed, limiter.post(UUID.randomUUID()))
    }

    @Test
    fun `criterion 2 - the wait is whole seconds rounded up, at least 1`() {
        assertEquals(270, RateLimiter.retryAfterSeconds(Duration.ofSeconds(270).toNanos()))
        assertEquals(270, RateLimiter.retryAfterSeconds(Duration.ofSeconds(269).plusMillis(500).toNanos()))
        assertEquals(1, RateLimiter.retryAfterSeconds(Duration.ofMillis(200).toNanos()))
        assertEquals(1, RateLimiter.retryAfterSeconds(1))
        assertEquals(300, RateLimiter.retryAfterSeconds(Duration.ofSeconds(300).toNanos()))
    }

    @Test
    fun `criterion 2 - the limiter reports the seconds to the next token`() {
        val limiter = limiter()
        repeat(3) { limiter.post() }
        clock.advance(Duration.ofSeconds(30))
        assertEquals(RateDecision.Limited(270), limiter.post())
    }

    @Test
    fun `criterion 3 - a token comes back after the refill period, not before`() {
        val limiter = limiter()
        repeat(4) { limiter.post() }
        clock.advance(Duration.ofMinutes(4).plusSeconds(59))
        assertTrue(limiter.post() is RateDecision.Limited, "4 min 59 s")
        clock.advance(Duration.ofSeconds(1))
        assertEquals(RateDecision.Allowed, limiter.post(), "5 min")
    }

    @Test
    fun `criterion 5 - an empty post bucket leaves the other actions of the same user alone`() {
        val limiter = limiter()
        repeat(4) { limiter.post() }
        RateLimitAction.entries.filter { it != RateLimitAction.POST }.forEach {
            assertEquals(RateDecision.Allowed, limiter.tryAcquire(user, it), "$it")
        }
    }

    @Test
    fun `criterion 7 - capacity and refill come from the properties`() {
        val limiter = limiter(RateLimitProperties(post = RateLimitProperties.Limit(1, Duration.ofSeconds(10))))
        assertEquals(RateDecision.Allowed, limiter.post())
        assertTrue(limiter.post() is RateDecision.Limited)
        clock.advance(Duration.ofSeconds(10))
        assertEquals(RateDecision.Allowed, limiter.post())
    }

    @Test
    fun `criterion 13 - only the counted routes map to an action`() {
        assertEquals(RateLimitAction.POST, RateLimitRoutes.actionFor("POST", "/api/v1/categories/${UUID.randomUUID()}/posts"))
        assertNull(RateLimitRoutes.actionFor("GET", "/api/v1/categories/${UUID.randomUUID()}/posts"))
        assertNull(RateLimitRoutes.actionFor("POST", "/api/v1/categories"))
        assertNull(RateLimitRoutes.actionFor("PATCH", "/api/v1/posts/${UUID.randomUUID()}"))
    }

    @Test
    fun `criteria 8 to 10 - comment, vote and report buckets take their own burst and refill`() {
        val limiter = limiter()

        fun burst(
            action: RateLimitAction,
            size: Int,
            refill: Duration,
        ) {
            repeat(size) { assertEquals(RateDecision.Allowed, limiter.tryAcquire(user, action), "$action ${it + 1}") }
            assertTrue(limiter.tryAcquire(user, action) is RateDecision.Limited, "$action ${size + 1}")
            clock.advance(refill.minusMillis(1))
            assertTrue(limiter.tryAcquire(user, action) is RateDecision.Limited, "$action just before the refill")
            clock.advance(Duration.ofMillis(1))
            assertEquals(RateDecision.Allowed, limiter.tryAcquire(user, action), "$action after the refill")
        }
        burst(RateLimitAction.COMMENT, 10, Duration.ofSeconds(30))
        burst(RateLimitAction.VOTE, 60, Duration.ofSeconds(1))
        burst(RateLimitAction.REPORT, 5, Duration.ofMinutes(2))
    }

    @Test
    fun `criteria 8 to 10 - both targets of a vote and of a report land on one action`() {
        val id = UUID.randomUUID()
        assertEquals(RateLimitAction.COMMENT, RateLimitRoutes.actionFor("POST", "/api/v1/posts/$id/comments"))
        assertEquals(RateLimitAction.VOTE, RateLimitRoutes.actionFor("PUT", "/api/v1/posts/$id/vote"))
        assertEquals(RateLimitAction.VOTE, RateLimitRoutes.actionFor("PUT", "/api/v1/comments/$id/vote"))
        assertEquals(RateLimitAction.REPORT, RateLimitRoutes.actionFor("POST", "/api/v1/posts/$id/reports"))
        assertEquals(RateLimitAction.REPORT, RateLimitRoutes.actionFor("POST", "/api/v1/comments/$id/reports"))
    }

    @Test
    fun `criterion 11 - removing a vote, editing and deleting are not counted`() {
        val id = UUID.randomUUID()
        assertNull(RateLimitRoutes.actionFor("DELETE", "/api/v1/posts/$id/vote"))
        assertNull(RateLimitRoutes.actionFor("DELETE", "/api/v1/comments/$id/vote"))
        assertNull(RateLimitRoutes.actionFor("PATCH", "/api/v1/comments/$id"))
        assertNull(RateLimitRoutes.actionFor("DELETE", "/api/v1/posts/$id"))
        assertNull(RateLimitRoutes.actionFor("POST", "/api/v1/moderation/posts/$id/removal"))
    }

    @Test
    fun `criterion 18 - a bucket that is full again is dropped, a partly full one stays`() {
        val limiter = limiter()
        limiter.post()
        limiter.evictIdle()
        assertEquals(1, limiter.activeBuckets(), "one token spent")
        clock.advance(Duration.ofMinutes(5))
        limiter.evictIdle()
        assertEquals(0, limiter.activeBuckets(), "refilled")
        assertEquals(RateDecision.Allowed, limiter.post(), "a dropped bucket starts full")
    }

    @Test
    fun `criterion 19 - two threads racing for the last token get exactly one`() {
        val limiter = limiter(RateLimitProperties(post = RateLimitProperties.Limit(1, Duration.ofHours(1))))
        val threads = 16
        val barrier = java.util.concurrent.CyclicBarrier(threads)
        val pool =
            java.util.concurrent.Executors
                .newFixedThreadPool(threads)
        try {
            val results =
                (1..threads)
                    .map { pool.submit<RateDecision> { barrier.await().let { limiter.post() } } }
                    .map { it.get() }
            assertEquals(1, results.count { it == RateDecision.Allowed })
            assertEquals(threads - 1, results.count { it is RateDecision.Limited })
        } finally {
            pool.shutdown()
        }
    }
}
