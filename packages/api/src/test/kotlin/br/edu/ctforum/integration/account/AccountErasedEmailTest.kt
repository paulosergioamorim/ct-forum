package br.edu.ctforum.integration.account

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.RecordingEmailSender
import br.edu.ctforum.support.TestClockConfig
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.modulith.events.IncompleteEventPublications
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Plan deletion-email S1, criteria 1 and 3-7. Who receives the message is in `EmailSenderTest`. */
@IntegrationTest
@Import(TestClockConfig::class)
class AccountErasedEmailTest : AccountErasureFixture() {
    @Autowired
    lateinit var sender: RecordingEmailSender

    @Autowired
    lateinit var incomplete: IncompleteEventPublications

    @BeforeEach
    fun clean() {
        settle()
        // Accounts other suites left to come due would be erased here too.
        jdbc.update("DELETE FROM account_deletion")
        sender.reset()
    }

    @AfterEach
    fun repair() = sender.reset()

    @Test
    fun `criterion 1 - two accounts erased in one run are two messages`() {
        ask(user())
        ask(user())
        comeDue()
        job.run()
        settle()

        assertEquals(2, sender.sentToAdmins.size)
        assertEquals(emptyList(), sender.sent.toList())
    }

    @Test
    fun `criterion 4 and 5 - neither a later run nor the last erasure sends another`() {
        val ana = user()
        erase(ana)
        settle()
        clock.advance(Duration.ofDays(2))
        job.run()
        settle()
        assertEquals(1, sender.sentToAdmins.size)

        identities.confirm(ana.sub)
        clock.advance(Duration.ofHours(24))
        job.run()
        settle()

        assertEquals(0, count("SELECT count(*) FROM account_deletion WHERE sub = ?", ana.sub))
        assertEquals(1, sender.sentToAdmins.size)
    }

    @Test
    fun `criterion 6 - an erasure that rolls back sends nothing`() {
        val ana = user()
        ask(ana)
        comeDue()
        // The check runs at the commit, after the event was published: only then does the rollback prove anything.
        jdbc.execute(
            """
            CREATE FUNCTION refuse_erasure() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RAISE EXCEPTION ''no''; END';
            CREATE CONSTRAINT TRIGGER refuse_erasure AFTER UPDATE ON account_deletion DEFERRABLE INITIALLY DEFERRED
            FOR EACH ROW EXECUTE FUNCTION refuse_erasure();
            """,
        )
        try {
            job.run()
            settle()

            assertFalse(isErased(ana))
            assertEquals(emptyList(), sender.sentToAdmins.toList())
        } finally {
            jdbc.execute("DROP TRIGGER refuse_erasure ON account_deletion; DROP FUNCTION refuse_erasure();")
        }
    }

    @Test
    fun `criteria 3 and 7 - a failed send keeps the account erased and an event that names nobody, and the retry sends one`() {
        val ana = user()
        sender.failure = IllegalStateException("smtp down")
        val pseudonym = erase(ana)
        await("the first attempt to fail") { count("SELECT count(*) FROM event_publication WHERE status = 'FAILED'") == 1 }

        assertTrue(isErased(ana))
        val stored = requireNotNull(text("SELECT serialized_event FROM event_publication"))
        listOf(ana.sub, pseudonym, ana.nickname).forEach { assertFalse(it.toString() in stored, stored) }

        sender.failure = null
        incomplete.resubmitIncompletePublications { true }
        settle()

        val message = sender.sentToAdmins.single()
        listOf(ana.sub, pseudonym, ana.nickname).forEach { assertFalse(it.toString() in message.toString(), message.toString()) }
    }
}
