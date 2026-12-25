package br.edu.ctforum.content

import br.edu.ctforum.content.post.internal.FeedPeriod
import br.edu.ctforum.shared.error.ApiException
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FeedPeriodTest {
    @Test
    fun `an absent period is the week, any other text is 400 naming the periods`() {
        assertEquals(FeedPeriod.WEEK, FeedPeriod.parse(null))
        for (bad in listOf("year", "", "DAY")) {
            val e = assertFailsWith<ApiException>(bad) { FeedPeriod.parse(bad) }
            assertEquals("validation_failed", e.code)
            assertEquals("period must be one of day, week, month, all.", e.detail)
        }
    }
}
