package br.edu.ctforum.notification

import br.edu.ctforum.content.CommentPublished
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.shared.DomainEvents
import br.edu.ctforum.shared.FailedEventResubmission
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.context.annotation.Import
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
class NotificationDeliveryTest : NotificationFixture() {
    @Autowired
    lateinit var resubmission: FailedEventResubmission

    @Autowired
    lateinit var events: DomainEvents

    @Autowired
    lateinit var comments: CommentService

    @Autowired
    lateinit var transactionManager: PlatformTransactionManager

    @AfterEach
    fun cleanUp() {
        repair()
        jdbc.update("delete from event_publication")
    }

    private fun breakNotificationsOf(recipient: TestUser) {
        jdbc.execute(
            """
            create or replace function refuse_notification() returns trigger language plpgsql as
            ${'$'}${'$'} begin raise exception 'listener failure for the test'; end ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            create trigger refuse_notification before insert on notification for each row
            when (new.recipient_sub = '${recipient.sub}') execute function refuse_notification()
            """,
        )
    }

    private fun repair() = jdbc.execute("drop trigger if exists refuse_notification on notification")

    private fun failedPublications() = count("select count(*) from event_publication where status = 'FAILED'")

    private fun notificationsOf(user: TestUser) = count("select count(*) from notification where recipient_sub = ?", user.sub)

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
        jdbc.update("update event_publication set publication_date = now() - make_interval(mins => ?)", minutes)
        attempts?.let { jdbc.update("update event_publication set completion_attempts = ?", it) }
    }

    @Test
    fun `criterion 9 - a failing listener leaves the comment created and the publication FAILED`() {
        val author = user()
        val postId = publish(author)
        breakNotificationsOf(author)

        val commentId = comment(postId, user())

        await("the publication to fail") { failedPublications() == 1 }
        assertEquals(1, count("select count(*) from comment where id = ?", UUID.fromString(commentId)))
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
        val id = jdbc.queryForObject("select id from event_publication", UUID::class.java)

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
            insert into event_publication
                (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
            select gen_random_uuid(), listener_id, event_type, serialized_event, now() - interval '1 day', 'FAILED', 10
            from event_publication, generate_series(1, 120)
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
            jdbc.update("delete from event_publication")
        }
    }

    private fun setHalfWay(
        status: String,
        minutes: Int,
    ) = jdbc.update(
        """
        update event_publication set status = ?, publication_date = now() - make_interval(mins => ?),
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

    /** Copies of the failed publication, a day older, so they are read before it, with a content that cannot be read. */
    private fun addUnreadable(
        payload: String,
        attempts: Int,
        copies: Int = 1,
    ) = jdbc.update(
        """
        insert into event_publication
            (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
        select gen_random_uuid(), listener_id, event_type, ?, publication_date - interval '1 day', 'FAILED', ?
        from event_publication, generate_series(1, ?) where serialized_event like '%commentId%'
        """,
        payload,
        attempts,
        copies,
    )

    private fun abandoned(attempts: Int) =
        count("select count(*) from event_publication where status = 'ABANDONED' and completion_attempts = ?", attempts)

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
        val ids = jdbc.queryForList("select id from event_publication", UUID::class.java)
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
        val good = jdbc.queryForObject("select serialized_event from event_publication", String::class.java)
        jdbc.update("update event_publication set serialized_event = '{}'")
        resubmission.resubmit()
        assertEquals(1, abandoned(attempts = jdbc.queryForObject("select completion_attempts from event_publication", Int::class.java)!!))

        jdbc.update("update event_publication set serialized_event = ?, status = 'FAILED'", good)
        resubmission.resubmit()

        await("the publication to be consumed") { publications() == 0 }
        assertEquals(1, notificationsOf(author))
    }
}
