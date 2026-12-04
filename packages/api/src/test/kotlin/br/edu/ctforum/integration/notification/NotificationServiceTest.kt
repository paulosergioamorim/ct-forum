package br.edu.ctforum.integration.notification

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import br.edu.ctforum.support.assertRefused
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.sql.Timestamp
import java.util.UUID
import kotlin.test.assertEquals

/** `NotificationService`: pages, unread count and marking as read (criteria 8 and 29-31). */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationServiceTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private fun unread(user: TestUser) = notificationService.unreadCount(user.sub).count

    private fun read(
        user: TestUser,
        id: String,
    ) = notificationService.markRead(user.sub, UUID.fromString(id))

    private fun readAll(user: TestUser) = notificationService.markAllRead(user.sub)

    private fun page(
        user: TestUser,
        limit: Int,
    ) = notificationService.list(user.sub, null, limit)

    private fun readAt(id: String) =
        jdbc.queryForObject("SELECT read_at FROM notification WHERE id = ?", Timestamp::class.java, UUID.fromString(id))

    /** A user with [howMany] notifications, each from its own comment. */
    private fun notified(howMany: Int): TestUser {
        val me = user()
        val other = user()
        val postId = publish(me)
        repeat(howMany) { comment(postId, other) }
        settle()
        return me
    }

    @Test
    fun `criterion 29 - marking one answers 204, shows read and keeps the date of the first reading`() {
        val me = notified(2)
        val id = inbox(me).first()["id"].asString()

        read(me, id)
        val first = readAt(id)
        Thread.sleep(5)
        read(me, id)

        assertEquals(first, readAt(id))
        assertEquals(listOf(true, false), inbox(me).map { it["read"].asBoolean() })
        assertEquals(1, unread(me))
    }

    @Test
    fun `criterion 30 - an unknown id and another user's notification are 404 notification_not_found`() {
        val me = notified(1)
        val id = inbox(me).single()["id"].asString()

        assertRefused(404, "notification_not_found") { read(me, UUID.randomUUID().toString()) }
        assertRefused(404, "notification_not_found") { read(user(), id) }

        assertEquals(1, unread(me))
    }

    @Test
    fun `criterion 31 - read-all marks every unread one of the caller and nobody else's`() {
        val me = notified(3)
        val other = notified(2)
        val id = inbox(me).first()["id"].asString()
        read(me, id)
        val first = readAt(id)

        readAll(me)

        assertEquals(0, unread(me))
        assertEquals(List(3) { true }, inbox(me).map { it["read"].asBoolean() })
        assertEquals(first, readAt(id))
        assertEquals(2, unread(other))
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
        page(me, 1)
        val one = stats.prepareStatementCount
        stats.clear()
        val page = page(me, 10)
        val ten = stats.prepareStatementCount

        assertEquals(
            10,
            page.items
                .map { it.actor?.id }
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
        page(me, 2)
        val two = stats.prepareStatementCount
        stats.clear()
        val page = page(me, 10)
        val ten = stats.prepareStatementCount

        assertEquals(10, page.items.size)
        // the page + one batch of posts + one of comments + one of actors
        assertEquals(4, two)
        assertEquals(two, ten)
    }

    @Test
    fun `list gives the newest first and pages by cursor without repeating`() {
        val me = user()
        val other = user()
        val postId = publish(me)
        val ids =
            List(5) {
                val id = comment(postId, other, "n$it")
                settle()
                id
            }

        val first = notificationService.list(me.sub, null, 3)
        val rest = notificationService.list(me.sub, first.nextCursor, 3)

        assertEquals(ids.reversed(), (first.items + rest.items).map { it.sourceId.toString() })
        assertEquals(null, rest.nextCursor)
    }

    @Test
    fun `the unread count keeps the notification of removed content`() {
        val me = user()
        val commentId = comment(publish(me), user())
        settle()
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(commentId))

        assertEquals(1, unread(me))
        assertEquals(0, unread(user()))
    }
}
