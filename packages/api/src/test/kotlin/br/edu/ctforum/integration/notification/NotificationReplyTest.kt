package br.edu.ctforum.integration.notification

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.get
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Plan notificacao-mencao S1, criteria 1-8: a reply creates a notification and its recipient lists it. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationReplyTest : NotificationFixture() {
    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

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
    fun `criterion 4 - the list holds only the caller's notifications, newest first, in pages`() {
        val me = user()
        val other = user()
        val mine = publish(me)
        val theirs = publish(other)
        val ids =
            List(25) {
                val id = comment(mine, other, "n$it")
                settle()
                id
            }
        comment(theirs, me)
        settle()

        val first = list(me).andExpect { status { isOk() } }.body()
        assertEquals(
            ids.reversed().take(20),
            first["items"]
                .iterator()
                .asSequence()
                .map { it["sourceId"].asString() }
                .toList(),
        )
        val rest = list(me, "?cursor=${first["nextCursor"].asString()}").andExpect { status { isOk() } }.body()
        assertEquals(
            ids.reversed().drop(20),
            rest["items"]
                .iterator()
                .asSequence()
                .map { it["sourceId"].asString() }
                .toList(),
        )
        assertTrue(rest["nextCursor"].isNull)
        val exact = list(me, "?limit=25").body()
        assertEquals(25, exact["items"].size())
        assertTrue(exact["nextCursor"].isNull)
        assertEquals(1, list(me, "?limit=1").body()["items"].size())
        assertEquals(1, inbox(other).size)
        mvc.get("/api/v1/notifications").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 5 - a limit outside 1 to 50 is validation_failed and a bad cursor is invalid_cursor`() {
        val me = user()
        for (bad in listOf("0", "51", "-1", "abc")) list(me, "?limit=$bad").isProblem(400, "validation_failed")
        list(me, "?limit=50").andExpect { status { isOk() } }
        val notAnId = Base64.getUrlEncoder().withoutPadding().encodeToString("garbage".toByteArray())
        for (bad in listOf("abc!!", "", notAnId)) list(me, "?cursor=$bad").isProblem(400, "invalid_cursor")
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

    @Test
    fun `criterion 8 - a page of 10 notifications by 10 actors costs the same statements as a page of 1`() {
        val me = user()
        val postId = publish(me)
        repeat(10) { comment(postId, user()) }
        settle()
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        list(me, "?limit=1").andExpect { status { isOk() } }
        val one = stats.prepareStatementCount
        stats.clear()
        val page = list(me, "?limit=10").andExpect { status { isOk() } }.body()
        val ten = stats.prepareStatementCount

        assertEquals(
            10,
            page["items"]
                .iterator()
                .asSequence()
                .map { it["actor"]["id"].asString() }
                .toSet()
                .size,
        )
        // the page + one batch of comments + one batch of actors
        assertEquals(3, one)
        assertEquals(one, ten)
    }

    @Test
    fun `criterion 8 - a page of posts and comments by many actors costs a fixed number of statements`() {
        val me = user()
        val postId = publish(user())
        repeat(5) {
            publish(user(), "@${me.nickname}")
            settle()
            comment(postId, user(), "@${me.nickname}")
            settle()
        }
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        list(me, "?limit=2").andExpect { status { isOk() } }
        val two = stats.prepareStatementCount
        stats.clear()
        val page = list(me, "?limit=10").andExpect { status { isOk() } }.body()
        val ten = stats.prepareStatementCount

        assertEquals(10, page["items"].size())
        // the page + one batch of posts + one of comments + one of actors
        assertEquals(4, two)
        assertEquals(two, ten)
    }
}
