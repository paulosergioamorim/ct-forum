package br.edu.ctforum.integration.notification

import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.Recipient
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

/** `NotificationService`: recording, unread count and marking as read (criteria 29-31). */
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

    private fun readAt(id: String) =
        jdbc.queryForObject("SELECT read_at FROM notification WHERE id = ?", Timestamp::class.java, UUID.fromString(id))

    /** A user with [howMany] notifications, each from its own comment. */
    private fun notified(howMany: Int): TestUser {
        val me = user()
        val other = user()
        val postId = publish(me)
        repeat(howMany) { comment(postId, other) }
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
    fun `the unread count keeps the notification of removed content`() {
        val me = user()
        val commentId = comment(publish(me), user())
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(commentId))

        assertEquals(1, unread(me))
        assertEquals(0, unread(user()))
    }

    @Test
    fun `recording 10 recipients costs the statements of recording 1, plus one per email, and keeps their order`() {
        val author = user()
        val postId = UUID.fromString(publish(author))
        val others = List(10) { user() }
        sendEmails()
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        fun statementsToRecord(
            to: List<TestUser>,
            sourceId: UUID,
        ): Long {
            stats.clear()
            record(to.map { Recipient(it.sub, NotificationType.MENTION) }, commentSource(author.sub, sourceId, postId))
            return stats.prepareStatementCount
        }

        val oneSource = UUID.randomUUID()
        val tenSource = UUID.randomUUID()
        val one = statementsToRecord(others.take(1), oneSource)
        val ten = statementsToRecord(others, tenSource)

        assertEquals(one + 9, ten)
        val stored =
            jdbc.queryForList(
                "SELECT recipient_sub FROM notification WHERE source_id = ? ORDER BY id",
                UUID::class.java,
                tenSource,
            )
        assertEquals(others.map { it.sub }, stored)
    }
}
