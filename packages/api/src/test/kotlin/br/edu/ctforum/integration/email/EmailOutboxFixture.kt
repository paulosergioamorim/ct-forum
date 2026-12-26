package br.edu.ctforum.integration.email

import br.edu.ctforum.email.core.EmailMessage
import br.edu.ctforum.email.core.EmailOutbox
import br.edu.ctforum.email.core.EmailOutboxJob
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.email.persistence.QueuedEmailRepository
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.RecordingEmailSender
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID

/**
 * An outbox and a job that live in 2100. The job the application schedules goes by the present, so it never finds these
 * emails due and only the test sends them.
 */
@IntegrationTest
abstract class EmailOutboxFixture {
    @Autowired
    lateinit var emails: QueuedEmailRepository

    @Autowired
    lateinit var sender: RecordingEmailSender

    @Autowired
    lateinit var transactions: TransactionTemplate

    @Autowired
    lateinit var jdbc: JdbcTemplate

    protected val clock = MovableClock(Instant.parse("2100-01-01T00:00:00Z"))
    protected val futureOutbox by lazy { EmailOutbox(emails, clock) }
    protected val futureJob by lazy { EmailOutboxJob(emails, sender, transactions, clock) }

    protected val message = EmailMessage("Nova resposta", "Alguém respondeu.", "<p>Alguém respondeu.</p>")

    /** The rows go first: deleting those another suite left waits for the ones the scheduled job is sending. */
    @BeforeEach
    @AfterEach
    fun clean() {
        jdbc.update("DELETE FROM email_outbox")
        sender.reset()
    }

    /** Stores one email in a transaction of its own and answers its recipient. */
    protected fun store(
        recipient: UUID = UUID.randomUUID(),
        actor: UUID? = UUID.randomUUID(),
    ): UUID {
        transactions.executeWithoutResult { futureOutbox.store(recipient, actor, EmailType.REPLY, message) }
        return recipient
    }

    protected fun storeForAdmins() = transactions.executeWithoutResult { futureOutbox.storeForAdmins(message) }

    protected fun waiting(): List<Map<String, Any?>> = jdbc.queryForList("SELECT * FROM email_outbox ORDER BY id")

    protected fun recipientsWaiting() = waiting().map { it["recipient_sub"] }
}
