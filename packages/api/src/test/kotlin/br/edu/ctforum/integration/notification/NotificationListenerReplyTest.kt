package br.edu.ctforum.integration.notification

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Plan notificacao-mencao S1, criteria 1-8: a reply creates a notification and its recipient lists it. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationListenerReplyTest : ServiceNotificationFixture() {
    @Test
    fun `criterion 1 - a comment on another user's post notifies the author of the post`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val commentId = comment(postId, other, "minha resposta")

        val item = inbox(author).single()
        assertEquals("REPLY", item["type"].asString())
        assertEquals("COMMENT", item["sourceType"].asString())
        assertEquals(commentId, item["sourceId"].asString())
        assertEquals(postId, item["postId"].asString())
        assertEquals(other.sub.toString(), item["actor"]["id"].asString())
        assertEquals(other.nickname, item["actor"]["nickname"].asString())
        assertEquals("minha resposta", item["preview"].asString())
        assertEquals("ACTIVE", item["status"].asString())
        assertEquals(false, item["read"].asBoolean())
        assertNotNull(item["createdAt"].asString())
        assertTrue(inbox(other).isEmpty())
    }

    @Test
    fun `criterion 2 - a reply at level 3 notifies only the author of level 2`() {
        val postAuthor = user()
        val first = user()
        val second = user()
        val third = user()
        val postId = publish(postAuthor)
        val level1 = comment(postId, first)
        val level2 = comment(postId, second, parentId = level1)
        settle()
        val level3 = comment(postId, third, parentId = level2)

        assertEquals(listOf(level3), inbox(second).map { it["sourceId"].asString() })
        assertEquals(listOf(level2), inbox(first).map { it["sourceId"].asString() })
        assertEquals(listOf(level1), inbox(postAuthor).map { it["sourceId"].asString() })
        assertTrue(inbox(third).isEmpty())
    }

    @Test
    fun `criterion 3 - nobody is notified of their own comment or reply`() {
        val author = user()
        val postId = publish(author)
        val own = comment(postId, author)
        comment(postId, author, parentId = own)
        assertTrue(inbox(author).isEmpty())
    }

    @Test
    fun `criterion 6 - actor and preview follow the source - current nickname and at most 200 characters`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        comment(postId, other, "x".repeat(199) + "yz")
        settle()
        val renamed = "r${UUID.randomUUID().toString().replace("-", "").takeLast(16)}"
        jdbc.update("UPDATE user_profile SET nickname = ? WHERE sub = ?", renamed, other.sub)

        val item = inbox(author).single()
        assertEquals(renamed, item["actor"]["nickname"].asString())
        assertEquals("x".repeat(199) + "y", item["preview"].asString())
    }

    @Test
    fun `criterion 7 - a deleted or removed source keeps the notification, with its status and no actor or preview`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val deleted = comment(postId, other, "vou apagar")
        settle()
        val removed = comment(postId, other, "vão remover")
        settle()
        delete("comments", deleted, other)
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))

        val items = inbox(author)
        assertEquals(listOf("REMOVED_BY_MODERATOR", "DELETED_BY_AUTHOR"), items.map { it["status"].asString() })
        for (item in items) {
            assertTrue(item["actor"].isNull)
            assertTrue(item["preview"].isNull)
        }
    }

    @Test
    fun `an active comment on a removed post keeps the state of the comment`() {
        val author = user()
        val postId = publish(author)
        comment(postId, user(), "continua ativa")
        settle()
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(postId))

        assertEquals("ACTIVE", inbox(author).single()["status"].asString())
    }
}
