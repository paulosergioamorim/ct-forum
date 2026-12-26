package br.edu.ctforum.integration.email

import br.edu.ctforum.email.core.EmailOutbox
import br.edu.ctforum.email.core.EmailOutcome
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.support.SentEmail
import jakarta.mail.MessagingException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.scheduling.TaskScheduler
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Plan feature-slices S2, criteria 5 to 9 and the half of 11 that is about the other jobs. */
@ExtendWith(OutputCaptureExtension::class)
class EmailOutboxJobTest : EmailOutboxFixture() {
    @Autowired
    lateinit var outbox: EmailOutbox

    @Autowired
    lateinit var scheduler: TaskScheduler

    /** JavaMail throws checked exceptions too, so the default is one. */
    private fun failFor(
        recipient: UUID,
        failure: Exception = MessagingException("smtp down"),
    ) {
        sender.beforeSend = { if (it == recipient) throw failure }
    }

    private fun attempts() = waiting().single()["attempts"]

    private fun CountDownLatch.reached() = await(15, TimeUnit.SECONDS)

    @Test
    fun `criterion 5 - when the second of three emails fails the first and the third are sent`() {
        val (first, second, third) = List(3) { store() }
        failFor(second)

        futureJob.run()

        assertEquals(listOf(first, third), sender.sent.map { it.sub })
        assertEquals(listOf<Any?>(second), recipientsWaiting())
        // Once: the email that failed was not taken again in the same run.
        assertEquals(1, attempts())
    }

    @Test
    fun `criterion 5 - an email whose failure cannot be stored does not hold back the others`() {
        val (first, second, third) = List(3) { store() }
        // Postgres refuses every other statement of a transaction in which one failed.
        sender.beforeSend = { if (it == second) jdbc.execute("SELECT 1 / 0") }

        futureJob.run()

        assertEquals(listOf(first, third), sender.sent.map { it.sub })
        assertEquals(listOf<Any?>(second), recipientsWaiting())
    }

    @Test
    fun `criterion 5 - the application looks for due emails by itself, for an account and for the administrators`() {
        val recipient = UUID.randomUUID()
        val sent = CountDownLatch(2)
        sender.beforeSend = { sent.countDown() }

        transactions.executeWithoutResult {
            outbox.store(recipient, null, EmailType.MENTION, message)
            outbox.storeForAdmins(message)
        }

        assertTrue(sent.reached(), "nothing was sent by the scheduled job")
        // The rows go in the transactions of the job, which end after the sends.
        waitUntil { waiting().isEmpty() }
        assertEquals(listOf(SentEmail(recipient, EmailType.MENTION, message)), sender.sent.toList())
        assertEquals(listOf(message), sender.sentToAdmins.toList())
    }

    @Test
    fun `criterion 6 - an email that was sent or skipped leaves the outbox`() {
        for (outcome in EmailOutcome.entries) {
            sender.outcome = outcome
            store()

            futureJob.run()

            assertEquals(emptyList(), waiting(), "$outcome")
        }
        assertEquals(EmailOutcome.entries.size, sender.sent.size)
    }

    @Test
    fun `criterion 7 - a failed email waits 1 minute, then 2, and 256 after the ninth failure`() {
        failFor(store())
        for (minutes in listOf(1L, 2, 4, 8, 16, 32, 64, 128, 256)) {
            futureJob.run()
            val failures = attempts()

            clock.advance(Duration.ofMinutes(minutes).minusSeconds(1))
            futureJob.run()
            assertEquals(failures, attempts(), "taken before $minutes minutes")

            clock.advance(Duration.ofSeconds(1))
        }
        assertEquals(9, attempts())

        sender.reset()
        futureJob.run()

        assertEquals(1, sender.sent.size)
        assertEquals(emptyList(), waiting())
    }

    @Test
    fun `criterion 8 - the tenth failure deletes the email and logs its id and type, and no log names anyone`(output: CapturedOutput) {
        val address = "ana@uni.edu.br"
        val recipient = store()
        val id = waiting().single()["id"]
        failFor(recipient, IllegalStateException("$address $recipient ${message.text}", IllegalStateException(address)))
        repeat(9) {
            futureJob.run()
            clock.advance(Duration.ofMinutes(256))
        }
        assertEquals(9, attempts())
        assertFalse("was given up" in output.all)

        futureJob.run()

        assertEquals(emptyList(), waiting())
        val error = output.all.lines().single { "was given up" in it }
        assertTrue("ERROR" in error && "Email $id of type REPLY" in error, error)
        listOf(address, recipient.toString(), message.text, message.subject).forEach { assertFalse(it in output.all, it) }
    }

    @Test
    fun `criterion 9 - two runs at once never take the same email, nor one the other has just postponed`() {
        val (held, failing, free) = List(3) { store() }
        val taken = CountDownLatch(1)
        val release = CountDownLatch(1)
        sender.beforeSend = {
            when (it) {
                held -> {
                    taken.countDown()
                    release.reached()
                }

                failing -> {
                    error("smtp down")
                }
            }
        }
        Executors.newFixedThreadPool(2).use { pool ->
            val slow = pool.submit { futureJob.run() }
            try {
                assertTrue(taken.reached())
                // It ends while the first email is still locked: it skips that one instead of waiting for it.
                pool.submit { futureJob.run() }.get(10, TimeUnit.SECONDS)
                assertEquals(listOf(free), sender.sent.map { it.sub })
            } finally {
                release.countDown()
            }
            slow.get(10, TimeUnit.SECONDS)
        }

        assertEquals(listOf(free, held), sender.sent.map { it.sub })
        assertEquals(listOf<Any?>(failing), recipientsWaiting())
        assertEquals(1, attempts())
    }

    @Test
    fun `criterion 11 - the other scheduled jobs run while a send hangs`() {
        val hanging = CountDownLatch(1)
        val release = CountDownLatch(1)
        val otherJob = CountDownLatch(1)
        sender.beforeSend = {
            hanging.countDown()
            release.reached()
        }
        transactions.executeWithoutResult { outbox.storeForAdmins(message) }
        try {
            assertTrue(hanging.reached(), "the scheduled job did not take the email")

            scheduler.schedule({ otherJob.countDown() }, Instant.now())

            assertTrue(otherJob.await(5, TimeUnit.SECONDS), "the send holds the only thread of the scheduler")
        } finally {
            release.countDown()
            waitUntil { waiting().isEmpty() }
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (!condition()) {
            assertTrue(System.nanoTime() < deadline, "timed out")
            Thread.sleep(20)
        }
    }
}
