package br.edu.ctforum.integration.notification

import br.edu.ctforum.content.CommentEdited
import br.edu.ctforum.content.CommentPublished
import br.edu.ctforum.content.PostEdited
import br.edu.ctforum.content.PostPublished
import br.edu.ctforum.notification.internal.NotificationPolicy
import br.edu.ctforum.notification.internal.NotificationService
import br.edu.ctforum.notification.internal.NotificationSource
import br.edu.ctforum.notification.internal.NotificationType
import br.edu.ctforum.notification.internal.Recipient
import br.edu.ctforum.notification.internal.SourceType
import br.edu.ctforum.shared.events.DomainEvent
import br.edu.ctforum.shared.events.FailedEventResubmission
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.modulith.events.core.EventSerializer
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan notificacao-mencao, settled mid-build: one post or comment creates at most 10 `MENTION`s, edits included. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationListenerMentionCapTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var notifications: NotificationService

    @Autowired
    lateinit var resubmission: FailedEventResubmission

    @Autowired
    lateinit var serializer: EventSerializer

    private fun at(people: List<TestUser>) = people.joinToString(" ") { "@${it.nickname}" }

    private fun mentionsOf(sourceId: Any) = count("SELECT count(*) FROM notification WHERE source_id = ? AND type = 'MENTION'", sourceId)

    private fun edit(
        target: String,
        id: String,
        author: TestUser,
        body: String,
    ) {
        change(target, id, author, "body" to body)
        settle()
    }

    @Test
    fun `replacing the ten mentioned by an edit notifies nobody else`() {
        val author = user()
        val first = List(10) { user() }
        val others = List(10) { user() }
        val postId = publish(author, at(first))
        settle()

        edit("posts", postId, author, at(others))

        assertEquals(10, mentionsOf(UUID.fromString(postId)))
        assertTrue(others.all { inbox(it).isEmpty() })
        assertTrue(first.all { inbox(it).size == 1 })
    }

    @Test
    fun `an edit fills only the places left, in the order of the body`() {
        val author = user()
        val first = List(8) { user() }
        val added = List(3) { user() }
        val postId = publish(author)
        val commentId = comment(postId, author, at(first))
        settle()

        edit("comments", commentId, author, at(added))

        assertEquals(listOf(1, 1, 0), added.map { inbox(it).size })
        assertEquals(10, mentionsOf(UUID.fromString(commentId)))
    }

    @Test
    fun `the reply takes none of the ten places`() {
        val postAuthor = user()
        val mentioned = List(10) { user() }
        val postId = publish(postAuthor)
        val commentId = comment(postId, user(), at(mentioned))
        settle()

        assertEquals(10, mentionsOf(UUID.fromString(commentId)))
        assertEquals(listOf("REPLY"), inbox(postAuthor).map { it["type"].asString() })
    }

    @Test
    fun `two deliveries about one content at once still create at most ten mentions`() {
        val sourceId = UUID.randomUUID()
        val source = NotificationSource(UUID.randomUUID(), SourceType.POST, sourceId, sourceId, Instant.now())
        val barrier = CyclicBarrier(2)
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION slow_notification() RETURNS TRIGGER LANGUAGE plpgsql AS
            ${'$'}${'$'} BEGIN PERFORM pg_sleep(0.05); RETURN NEW; END ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            CREATE TRIGGER slow_notification BEFORE INSERT ON notification FOR EACH ROW
            WHEN (NEW.source_id = '$sourceId') EXECUTE FUNCTION slow_notification()
            """,
        )
        val pool = Executors.newFixedThreadPool(2)
        try {
            List(2) {
                pool.submit {
                    val recipients =
                        List(NotificationPolicy.MAX_MENTIONS_PER_SOURCE) { Recipient(UUID.randomUUID(), NotificationType.MENTION) }
                    barrier.await()
                    notifications.record(recipients, source)
                }
            }.forEach { it.get(30, TimeUnit.SECONDS) }
        } finally {
            pool.shutdown()
            jdbc.execute("DROP TRIGGER slow_notification ON notification")
        }

        assertEquals(10, mentionsOf(sourceId))
        // These rows point at no content: they must not stay for another suite to list.
        jdbc.update("DELETE FROM notification WHERE source_id = ?", sourceId)
    }

    @Test
    fun `an edit sent again after a failure still fills the places left in the order of the body`() {
        val author = user()
        val first = List(8) { user() }
        val added = List(10) { user() }
        val postId = publish(author, at(first))
        settle()
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION refuse_edit() RETURNS TRIGGER LANGUAGE plpgsql AS
            ${'$'}${'$'} BEGIN RAISE EXCEPTION 'listener failure for the test'; END ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            CREATE TRIGGER refuse_edit BEFORE INSERT ON notification FOR EACH ROW
            WHEN (NEW.source_id = '$postId') EXECUTE FUNCTION refuse_edit()
            """,
        )
        try {
            change("posts", postId, author, "body" to at(added))
            await("the publication to fail") { count("SELECT count(*) FROM event_publication WHERE status = 'FAILED'") == 1 }
        } finally {
            jdbc.execute("DROP TRIGGER refuse_edit ON notification")
        }
        jdbc.update("UPDATE event_publication SET publication_date = now() - INTERVAL '2 minutes'")

        resubmission.resubmit()

        assertEquals(listOf(1, 1) + List(8) { 0 }, added.map { inbox(it).size })
    }

    @Test
    fun `every event keeps the order of its mentions through the registry's serialization`() {
        val mentioned: Set<UUID> = LinkedHashSet(List(10) { UUID.randomUUID() })
        val id = UUID.randomUUID()
        val now = Instant.now()
        val events: List<DomainEvent> =
            listOf(
                PostPublished(id, id, mentioned, now),
                PostEdited(id, id, mentioned, now),
                CommentPublished(id, id, id, id, mentioned, now),
                CommentEdited(id, id, id, id, mentioned, now),
            )

        for (event in events) {
            val read = serializer.deserialize(serializer.serialize(event), event.javaClass)
            val order =
                when (read) {
                    is PostPublished -> read.mentionedSubs
                    is PostEdited -> read.mentionedSubs
                    is CommentPublished -> read.mentionedSubs
                    is CommentEdited -> read.mentionedSubs
                    else -> error("unexpected $read")
                }
            assertEquals(mentioned.toList(), order.toList(), event.javaClass.simpleName)
        }
    }

    @Test
    fun `the person answered, when mentioned, takes none of the ten places, on a new comment or an edit`() {
        val postAuthor = user()
        val postId = publish(postAuthor)
        val other = user()
        val onCreate = List(10) { user() }
        val onEdit = List(10) { user() }

        val created = comment(postId, other, at(listOf(postAuthor) + onCreate))
        val edited = comment(postId, other)
        settle()
        edit("comments", edited, other, at(listOf(postAuthor) + onEdit))

        assertEquals(10, mentionsOf(UUID.fromString(created)))
        assertEquals(10, mentionsOf(UUID.fromString(edited)))
        assertTrue((onCreate + onEdit).all { inbox(it).size == 1 })
        assertEquals(listOf("REPLY", "REPLY"), inbox(postAuthor).map { it["type"].asString() })
    }
}
