package br.edu.ctforum.support

import br.edu.ctforum.email.core.EmailOutboxJob
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.json.JsonMapper
import java.sql.Timestamp
import java.time.Clock
import java.time.Duration
import kotlin.test.assertTrue

/** What every notification suite needs: the database, JSON and the emails that wait in the outbox. */
abstract class NotificationSupport {
    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var transactions: TransactionTemplate

    @Autowired
    lateinit var sender: RecordingEmailSender

    @Autowired
    lateinit var emailJob: EmailOutboxJob

    @Autowired
    private lateinit var time: Clock

    protected fun count(
        sql: String,
        vararg args: Any,
    ): Int = requireNotNull(jdbc.queryForObject(sql, Int::class.java, *args))

    /** Hands every due email to [sender]. The scheduled job may hold some of them, so it waits for those too. */
    protected fun sendEmails() {
        emailJob.run()
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (dueEmails() > 0) {
            assertTrue(System.nanoTime() < deadline, "timed out waiting for the emails to leave")
            Thread.sleep(20)
        }
    }

    private fun dueEmails() = count("SELECT count(*) FROM email_outbox WHERE next_attempt_at <= ?", Timestamp.from(time.instant()))

    /** Forgets the emails so far. The rows go first, because deleting them waits for the ones being sent. */
    protected fun discardEmails() {
        jdbc.update("DELETE FROM email_outbox")
        sender.reset()
    }
}
