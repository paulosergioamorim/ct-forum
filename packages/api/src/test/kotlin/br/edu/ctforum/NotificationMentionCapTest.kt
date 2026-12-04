package br.edu.ctforum

import br.edu.ctforum.notification.NotificationPolicy
import br.edu.ctforum.notification.NotificationService
import br.edu.ctforum.notification.NotificationSource
import br.edu.ctforum.notification.NotificationType
import br.edu.ctforum.notification.Recipient
import br.edu.ctforum.notification.SourceType
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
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
class NotificationMentionCapTest : NotificationFixture() {
    @Autowired
    lateinit var notifications: NotificationService

    private fun at(people: List<TestUser>) = people.joinToString(" ") { "@${it.nickname}" }

    private fun mentionsOf(sourceId: Any) = count("select count(*) from notification where source_id = ? and type = 'MENTION'", sourceId)

    private fun edit(
        target: String,
        id: String,
        author: TestUser,
        body: String,
    ) {
        editRequest(target, id, author, "body" to body).andExpect { status { isOk() } }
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
            create or replace function slow_notification() returns trigger language plpgsql as
            ${'$'}${'$'} begin perform pg_sleep(0.05); return new; end ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            create trigger slow_notification before insert on notification for each row
            when (new.source_id = '$sourceId') execute function slow_notification()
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
            jdbc.execute("drop trigger slow_notification on notification")
        }

        assertEquals(10, mentionsOf(sourceId))
        // These rows point at no content: they must not stay for another suite to list.
        jdbc.update("delete from notification where source_id = ?", sourceId)
    }
}
