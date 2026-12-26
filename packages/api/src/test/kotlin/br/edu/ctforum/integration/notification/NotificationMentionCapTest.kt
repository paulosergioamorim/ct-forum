package br.edu.ctforum.integration.notification

import br.edu.ctforum.notification.core.NotificationPolicy
import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.Recipient
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan notificacao-mencao, settled mid-build: one post or comment creates at most 10 `MENTION`s, edits included. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationMentionCapTest : ServiceNotificationFixture() {
    private fun at(people: List<TestUser>) = people.joinToString(" ") { "@${it.nickname}" }

    private fun mentionsOf(sourceId: Any) = count("SELECT count(*) FROM notification WHERE source_id = ? AND type = 'MENTION'", sourceId)

    private fun edit(
        target: String,
        id: String,
        author: TestUser,
        body: String,
    ) = change(target, id, author, "body" to body)

    @Test
    fun `replacing the ten mentioned by an edit notifies nobody else`() {
        val author = user()
        val first = List(10) { user() }
        val others = List(10) { user() }
        val postId = publish(author, at(first))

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

        assertEquals(10, mentionsOf(UUID.fromString(commentId)))
        assertEquals(listOf("REPLY"), inbox(postAuthor).map { it["type"].asString() })
    }

    @Test
    fun `two writes about one content at once still create at most ten mentions`() {
        val sourceId = UUID.randomUUID()
        val source = commentSource(UUID.randomUUID(), sourceId, sourceId)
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
                    record(recipients, source)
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
    fun `the person answered, when mentioned, takes none of the ten places, on a new comment or an edit`() {
        val postAuthor = user()
        val postId = publish(postAuthor)
        val other = user()
        val onCreate = List(10) { user() }
        val onEdit = List(10) { user() }

        val created = comment(postId, other, at(listOf(postAuthor) + onCreate))
        val edited = comment(postId, other)
        edit("comments", edited, other, at(listOf(postAuthor) + onEdit))

        assertEquals(10, mentionsOf(UUID.fromString(created)))
        assertEquals(10, mentionsOf(UUID.fromString(edited)))
        assertTrue((onCreate + onEdit).all { inbox(it).size == 1 })
        assertEquals(listOf("REPLY", "REPLY"), inbox(postAuthor).map { it["type"].asString() })
    }
}
