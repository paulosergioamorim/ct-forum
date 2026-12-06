package br.edu.ctforum.integration.security

import br.edu.ctforum.security.internal.RateLimitProperties
import br.edu.ctforum.support.RateLimitedIntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Duration
import kotlin.test.assertEquals

/** The values in `application.yaml` bind to the plan's numbers (criteria 1, 8, 9, 10), refill periods included. */
@RateLimitedIntegrationTest
class RateLimitConfigTest {
    @Autowired
    lateinit var properties: RateLimitProperties

    @Test
    fun `application yaml binds the planned burst and refill of every action`() {
        assertEquals(RateLimitProperties.Limit(3, Duration.ofMinutes(5)), properties.post)
        assertEquals(RateLimitProperties.Limit(10, Duration.ofSeconds(30)), properties.comment)
        assertEquals(RateLimitProperties.Limit(60, Duration.ofSeconds(1)), properties.vote)
        assertEquals(RateLimitProperties.Limit(5, Duration.ofMinutes(2)), properties.report)
        assertEquals(RateLimitProperties.Limit(20, Duration.ofSeconds(30)), properties.upload)
        assertEquals(RateLimitProperties.Limit(3, Duration.ofMinutes(20)), properties.export)
        assertEquals(RateLimitProperties.Limit(120, Duration.ofMillis(250)), properties.read)
        assertEquals(RateLimitProperties.Limit(30, Duration.ofMillis(500)), properties.search)
    }
}
