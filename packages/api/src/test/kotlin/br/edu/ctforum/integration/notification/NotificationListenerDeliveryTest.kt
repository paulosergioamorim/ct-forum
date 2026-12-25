package br.edu.ctforum.integration.notification

import br.edu.ctforum.content.CommentPublished
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.shared.events.DomainEvents
import br.edu.ctforum.shared.events.FailedEventResubmission
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
import org.springframework.core.io.ClassPathResource
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.IllegalTransactionStateException
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Plan notificacao-mencao S2, criteria 9-15: a failing listener neither stops the publication nor loses the notice.
 * The listener is made to fail by a trigger that refuses the notification of one recipient. The staleness check runs
 * often here so criterion 14 does not wait a minute; the 5 minute limits are the ones of `application.yaml`.
 */
@IntegrationTest
@TestPropertySource(properties = ["spring.modulith.events.staleness.check-interval=PT0.2S"])
@Import(TestJwtConfig::class)
@ExtendWith(OutputCaptureExtension::class)
class NotificationListenerDeliveryTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var resubmission: FailedEventResubmission

    @Autowired
    lateinit var events: DomainEvents

    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var transactionManager: PlatformTransactionManager

    @AfterEach
    fun cleanUp() {
        repair()
        jdbc.update("DELETE FROM event_publication")
    }

    private fun breakNotificationsOf(recipient: TestUser) {
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION refuse_notification() RETURNS TRIGGER LANGUAGE plpgsql AS
            ${'$'}${'$'} BEGIN RAISE EXCEPTION 'listener failure for the test'; END ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            CREATE TRIGGER refuse_notification BEFORE INSERT ON notification FOR EACH ROW
            WHEN (NEW.recipient_sub = '${recipient.sub}') EXECUTE FUNCTION refuse_notification()
            """,
        )
    }

    private fun repair() = jdbc.execute("DROP TRIGGER IF EXISTS refuse_notification ON notification")

    private fun failedPublications() = count("SELECT count(*) FROM event_publication WHERE status = 'FAILED'")

    private fun notificationsOf(user: TestUser) = count("SELECT count(*) FROM notification WHERE recipient_sub = ?", user.sub)

    /** A comment whose notification failed: the author of the post, and the publication left behind. */
    private fun failedComment(): TestUser {
        val author = user()
        val postId = publish(author)
        breakNotificationsOf(author)
        comment(postId, user())
        await("the publication to fail") { failedPublications() == 1 }
        repair()
        return author
    }

    private fun age(
        minutes: Int,
        attempts: Int? = null,
    ) {
        jdbc.update("UPDATE event_publication SET publication_date = now() - make_interval(mins => ?)", minutes)
        attempts?.let { jdbc.update("UPDATE event_publication SET completion_attempts = ?", it) }
    }

    @Test
    fun `criterion 9 - a failing listener leaves the comment created and the publication FAILED`() {
        val author = user()
        val postId = publish(author)
        breakNotificationsOf(author)

        val commentId = comment(postId, user())

        await("the publication to fail") { failedPublications() == 1 }
        assertEquals(1, count("SELECT count(*) FROM comment WHERE id = ?", UUID.fromString(commentId)))
        assertEquals(0, notificationsOf(author))
    }

    @Test
    fun `criterion 10 - a content transaction that rolls back leaves no publication and no notification`() {
        val author = user()
        val other = user()
        val postId = UUID.fromString(publish(author))
        settle()

        TransactionTemplate(transactionManager).executeWithoutResult {
            comments.create(postId, other.sub, "não vai ficar", null, false)
            assertEquals(1, publications())
            it.setRollbackOnly()
        }

        assertEquals(0, publications())
        Thread.sleep(300)
        assertEquals(0, notificationsOf(author))
    }

    @Test
    fun `criterion 11 - publishing outside a transaction fails and publishes nothing`() {
        val author = user()
        val event = CommentPublished(UUID.randomUUID(), UUID.randomUUID(), user().sub, author.sub, emptySet(), Instant.now())

        assertFailsWith<IllegalTransactionStateException> { events.publish(event) }

        Thread.sleep(300)
        assertEquals(0, publications())
        assertEquals(0, notificationsOf(author))
    }

    @Test
    fun `criterion 12 - a FAILED publication older than a minute is sent again, creates one notification and is deleted`() {
        val author = failedComment()
        age(minutes = 2)

        resubmission.resubmit()

        await("the publication to be consumed") { publications() == 0 }
        assertEquals(1, notificationsOf(author))
    }

    @Test
    fun `criterion 12 - a publication that failed less than a minute ago waits`() {
        val author = failedComment()

        resubmission.resubmit()

        Thread.sleep(300)
        assertEquals(1, failedPublications())
        assertEquals(0, notificationsOf(author))
    }

    @Test
    fun `criterion 13 - with 9 attempts it is sent again`() {
        val author = failedComment()
        age(minutes = 2, attempts = 9)

        resubmission.resubmit()

        await("the publication to be consumed") { publications() == 0 }
        assertEquals(1, notificationsOf(author))
    }

    @Test
    fun `criterion 13 - with 10 attempts it stays FAILED and a warning is logged`(output: CapturedOutput) {
        val author = failedComment()
        age(minutes = 2, attempts = 10)
        val id = jdbc.queryForObject("SELECT id FROM event_publication", UUID::class.java)

        resubmission.resubmit()

        Thread.sleep(300)
        assertEquals(1, failedPublications())
        assertEquals(0, notificationsOf(author))
        assertTrue(output.all.lines().any { "WARN" in it && "$id" in it && "stays FAILED after 10 attempts" in it })
    }

    @Test
    fun `criterion 13 - exhausted publications do not keep a newer one from being sent again`() {
        val author = failedComment()
        age(minutes = 2)
        jdbc.update(
            """
            INSERT INTO event_publication
                (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
            SELECT gen_random_uuid(), listener_id, event_type, serialized_event, now() - INTERVAL '1 day', 'FAILED', 10
            FROM event_publication, generate_series(1, 120)
            """,
        )

        resubmission.resubmit()

        await("the newer publication to be consumed") { publications() == 120 }
        assertEquals(1, notificationsOf(author))
    }

    @Test
    fun `criterion 14 - a publication half-way for more than 5 minutes becomes FAILED, a younger one does not`() {
        for (status in listOf("PUBLISHED", "PROCESSING", "RESUBMITTED")) {
            failedComment()
            setHalfWay(status, minutes = 4)
            Thread.sleep(600)
            assertEquals(0, failedPublications(), "$status after 4 minutes")
            setHalfWay(status, minutes = 6)
            await("a $status publication of 6 minutes to be FAILED") { failedPublications() == 1 }
            jdbc.update("DELETE FROM event_publication")
        }
    }

    private fun setHalfWay(
        status: String,
        minutes: Int,
    ) = jdbc.update(
        """
        UPDATE event_publication SET status = ?, publication_date = now() - make_interval(mins => ?),
            last_resubmission_date = now() - make_interval(mins => ?)
        """,
        status,
        minutes,
        minutes,
    )

    @Test
    fun `criterion 15 - the same event delivered twice keeps one notification`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val commentId = comment(postId, other)
        settle()
        val event =
            CommentPublished(
                UUID.fromString(commentId),
                UUID.fromString(postId),
                other.sub,
                author.sub,
                emptySet(),
                Instant.now(),
            )

        repeat(2) { TransactionTemplate(transactionManager).executeWithoutResult { events.publish(event) } }

        settle()
        assertEquals(1, notificationsOf(author))
    }

    private fun listenerIds() = jdbc.queryForList("SELECT listener_id FROM event_publication", String::class.java).filterNotNull().sorted()

    /** Plan module-contracts criterion 12: the statement of V28 itself, on a publication stored before the listener moved. */
    @Test
    fun `module-contracts criterion 12 - V28 renames a pending publication of the moved listener, which is then delivered`() {
        val author = failedComment()
        age(minutes = 2)
        val signature = "NotificationListener.on(br.edu.ctforum.content.CommentPublished)"
        val moved = "br.edu.ctforum.notification.internal.$signature"
        val other = "br.edu.ctforum.notification.NotificationListenerAudit.on(br.edu.ctforum.content.CommentPublished)"
        assertEquals(listOf(moved), listenerIds())
        jdbc.update("UPDATE event_publication SET listener_id = ?", "br.edu.ctforum.notification.$signature")
        jdbc.update(
            """
            INSERT INTO event_publication
                (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
            SELECT gen_random_uuid(), ?, event_type, serialized_event, publication_date, status, completion_attempts
            FROM event_publication
            """,
            other,
        )

        jdbc.execute(ClassPathResource("db/migration/V28__notification_listener_moved.sql").getContentAsString(Charsets.UTF_8))

        assertEquals(listOf(other, moved).sorted(), listenerIds())
        jdbc.update("DELETE FROM event_publication WHERE listener_id = ?", other)
        resubmission.resubmit()
        await("the publication to be consumed") { publications() == 0 }
        assertEquals(1, notificationsOf(author))
    }

    /** Copies of the failed publication, a day older, so they are read before it, with a content that cannot be read. */
    private fun addUnreadable(
        payload: String,
        attempts: Int,
        copies: Int = 1,
    ) = jdbc.update(
        """
        INSERT INTO event_publication
            (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
        SELECT gen_random_uuid(), listener_id, event_type, ?, publication_date - INTERVAL '1 day', 'FAILED', ?
        FROM event_publication, generate_series(1, ?) WHERE serialized_event LIKE '%commentId%'
        """,
        payload,
        attempts,
        copies,
    )

    private fun abandoned(attempts: Int) =
        count("SELECT count(*) FROM event_publication WHERE status = 'ABANDONED' AND completion_attempts = ?", attempts)

    @Test
    fun `unreadable publications are set aside and do not hold back a newer one`(output: CapturedOutput) {
        val author = failedComment()
        age(minutes = 2)
        addUnreadable("{}", attempts = 1, copies = 3)

        resubmission.resubmit()

        await("the readable publication to be consumed") { publications() == 3 }
        assertEquals(1, notificationsOf(author))
        // Set aside without spending an attempt, and said so once each.
        assertEquals(3, abandoned(attempts = 1))
        val ids = jdbc.queryForList("SELECT id FROM event_publication", UUID::class.java)
        assertTrue(ids.all { id -> output.all.lines().count { "ERROR" in it && "$id" in it && "ABANDONED" in it } == 1 })
    }

    @Test
    fun `an unreadable publication that used all its attempts does not block the resubmission`() {
        val author = failedComment()
        age(minutes = 2)
        addUnreadable("{not json", attempts = 10)

        resubmission.resubmit()

        await("the readable publication to be consumed") { publications() == 1 }
        assertEquals(1, notificationsOf(author))
        assertEquals(1, abandoned(attempts = 10))
    }

    @Test
    fun `a publication set aside is sent again once it is readable and marked FAILED`() {
        val author = failedComment()
        age(minutes = 2)
        val good = jdbc.queryForObject("SELECT serialized_event FROM event_publication", String::class.java)
        jdbc.update("UPDATE event_publication SET serialized_event = '{}'")
        resubmission.resubmit()
        assertEquals(1, abandoned(attempts = jdbc.queryForObject("SELECT completion_attempts FROM event_publication", Int::class.java)!!))

        jdbc.update("UPDATE event_publication SET serialized_event = ?, status = 'FAILED'", good)
        resubmission.resubmit()

        await("the publication to be consumed") { publications() == 0 }
        assertEquals(1, notificationsOf(author))
    }
}
