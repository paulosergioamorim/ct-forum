package br.edu.ctforum.integration.architecture

import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.scheduling.config.ScheduledTaskHolder
import kotlin.test.assertTrue

/** A `@Scheduled` job that stops says nothing, so each one is looked for. */
@IntegrationTest
class SchedulingTest {
    @Autowired
    lateinit var scheduled: List<ScheduledTaskHolder>

    @Test
    fun `the jobs of every slice are scheduled`() {
        val tasks = scheduled.flatMap { it.scheduledTasks }.joinToString { it.toString() }
        val jobs =
            listOf(
                "RemovalEvidenceExpiry",
                "RateLimiter",
                "AccountDeletionJob",
                "AttachmentCleanup",
                "EmailOutboxJob",
            )
        for (job in jobs) {
            assertTrue(job in tasks, "$job is not scheduled: $tasks")
        }
    }
}
