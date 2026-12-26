package br.edu.ctforum.email

import br.edu.ctforum.email.core.EmailOutboxPolicy
import org.junit.jupiter.api.Test
import java.time.Duration
import kotlin.test.assertEquals

/** Plan feature-slices S2, criterion 7. */
class EmailOutboxPolicyTest {
    @Test
    fun `criterion 7 - the wait starts at one minute and doubles at each failure`() {
        val waits = (1..9).map { EmailOutboxPolicy.waitAfter(it) }

        assertEquals(listOf(1L, 2, 4, 8, 16, 32, 64, 128, 256).map(Duration::ofMinutes), waits)
    }
}
