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
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.transaction.support.TransactionTemplate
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

    @Autowired
    lateinit var transactions: TransactionTemplate

    /** Stores emails due in 2100, which the scheduled job leaves alone. */
    private val outbox by lazy { EmailOutbox(emails, MovableClock(Instant.parse("2100-01-01T00:00:00Z"))) }
    private val message = EmailMessage("Nova resposta", "Alguém respondeu.", "<p>Alguém respondeu.</p>")

    @AfterEach
    fun clean() {
        jdbc.update("DELETE FROM email_outbox")
    }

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
        assertOnlyOthersWait(times = 1)

        // Stored by a request that was running while the account was erased.
        storeAround(ana.sub, bia.sub)
        identities.confirm(ana.sub)
        clock.advance(Duration.ofHours(24))
        job.run()

        assertEquals(0, count("SELECT count(*) FROM account_deletion WHERE sub = ?", ana.sub))
        assertOnlyOthersWait(times = 2)
    }
}
