package br.edu.ctforum.integration.email

import br.edu.ctforum.email.core.EmailMessage
import br.edu.ctforum.email.core.EmailOutbox
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.email.persistence.QueuedEmailRepository
import br.edu.ctforum.integration.account.AccountErasureFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals

/** Plan feature-slices S2, criterion 10, through the job that erases accounts. */
@IntegrationTest
@Import(TestJwtConfig::class, TestClockConfig::class)
class EmailOutboxErasureTest : AccountErasureFixture() {
    @Autowired
    lateinit var emails: QueuedEmailRepository

    /** Stores emails due in 2100, which the scheduled job leaves alone. */
    private val outbox by lazy { EmailOutbox(emails, MovableClock(Instant.parse("2100-01-01T00:00:00Z"))) }
    private val message = EmailMessage("Nova resposta", "Alguém respondeu.", "<p>Alguém respondeu.</p>")

    @BeforeEach
    @AfterEach
    fun clean() = discardEmails()

    private fun storeAround(
        ana: UUID,
        bia: UUID,
    ) = transactions.executeWithoutResult {
        outbox.store(ana, bia, EmailType.REPLY, message)
        outbox.store(bia, ana, EmailType.REPLY, message)
        outbox.store(bia, null, EmailType.MODERATION, message)
        outbox.storeForAdmins(message)
    }

    private fun assertOnlyOthersWait(times: Int) {
        assertEquals(times, count("SELECT count(*) FROM email_outbox WHERE type = 'MODERATION'"))
        assertEquals(times, count("SELECT count(*) FROM email_outbox WHERE type IS NULL"))
        assertEquals(2 * times, count("SELECT count(*) FROM email_outbox"))
    }

    @Test
    fun `criterion 10 - both erasures delete the emails for the account and those it caused, and leave the others`() {
        val ana = user()
        val bia = user()
        storeAround(ana.sub, bia.sub)

        erase(ana)
        // What the erasure itself tells the administrators, due now.
        sendEmails()
        assertOnlyOthersWait(times = 1)

        // Stored by a request that was running while the account was erased.
        storeAround(ana.sub, bia.sub)
        identities.confirm(ana.sub)
        clock.advance(Duration.ofHours(24))
        job.run()

        assertEquals(0, count("SELECT count(*) FROM account_deletion WHERE sub = ?", ana.sub))
        assertOnlyOthersWait(times = 2)
    }

    @Test
    fun `criterion 10 - bia gets no email of the reply of ana, who was erased before it left`() {
        val ana = user()
        val bia = user()
        val toBia = "SELECT count(*) FROM email_outbox WHERE recipient_sub = '${bia.sub}' AND actor_sub = '${ana.sub}'"
        // Whether or not the scheduled job tries the email in the meantime, it stays.
        sender.failure = IllegalStateException("smtp down")
        comment(publish(bia), ana, "oi bia")
        assertEquals(1, count(toBia))

        erase(ana)
        assertEquals(0, count(toBia))

        sender.failure = null
        clock.advance(Duration.ofHours(1))
        sendEmails()
        assertEquals(emptyList(), sender.sent.toList())
        assertEquals(1, sender.sentToAdmins.size)
    }
}
