package br.edu.ctforum

import br.edu.ctforum.security.RateDecision
import br.edu.ctforum.security.RateLimitAction
import br.edu.ctforum.security.RateLimitProperties
import br.edu.ctforum.security.RateLimitRoutes
import br.edu.ctforum.security.RateLimiter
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
}
