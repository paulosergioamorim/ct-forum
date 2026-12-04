package br.edu.ctforum.integration.notification

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.sql.Timestamp
import java.util.UUID
import kotlin.test.assertEquals

/** Plan notificacao-mencao S5, criteria 28-32: unread count and marking as read. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationReadTest : NotificationFixture() {
    private fun unread(user: TestUser) =
        mvc
            .get("/api/v1/notifications/unread-count") { header("Authorization", user.auth) }
            .andExpect { status { isOk() } }
            .body()["count"]
            .asInt()

    private fun read(
        user: TestUser,
        id: Any,
    ) = mvc.post("/api/v1/notifications/$id/read") { header("Authorization", user.auth) }

    private fun readAll(user: TestUser) = mvc.post("/api/v1/notifications/read-all") { header("Authorization", user.auth) }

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
    fun `criterion 28 - the count has every unread notification of the caller, removed content included`() {
        val me = notified(3)
        notified(1)
        val newest = inbox(me).first()
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(newest["sourceId"].asString()))

        assertEquals(3, unread(me))
        assertEquals(0, unread(user()))
        mvc.get("/api/v1/notifications/unread-count").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 29 - marking one answers 204, shows read and keeps the date of the first reading`() {
        val me = notified(2)
        val id = inbox(me).first()["id"].asString()

        read(me, id).andExpect { status { isNoContent() } }
        val first = readAt(id)
        Thread.sleep(5)
        read(me, id).andExpect { status { isNoContent() } }

        assertEquals(first, readAt(id))
        assertEquals(listOf(true, false), inbox(me).map { it["read"].asBoolean() })
        assertEquals(1, unread(me))
    }

    @Test
    fun `criterion 30 - an unknown id and another user's notification are 404 notification_not_found`() {
        val me = notified(1)
        val id = inbox(me).single()["id"].asString()

        read(me, UUID.randomUUID()).isProblem(404, "notification_not_found")
        read(user(), id).isProblem(404, "notification_not_found")

        assertEquals(1, unread(me))
    }

    @Test
    fun `criterion 31 - read-all marks every unread one of the caller and nobody else's`() {
        val me = notified(3)
        val other = notified(2)
        val id = inbox(me).first()["id"].asString()
        read(me, id).andExpect { status { isNoContent() } }
        val first = readAt(id)

        readAll(me).andExpect { status { isNoContent() } }

        assertEquals(0, unread(me))
        assertEquals(List(3) { true }, inbox(me).map { it["read"].asBoolean() })
        assertEquals(first, readAt(id))
        assertEquals(2, unread(other))
    }

    @Test
    fun `criterion 32 - a banned user reads but does not mark`() {
        val me = notified(1)
        val id = inbox(me).single()["id"].asString()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", me.sub)

        read(me, id).isProblem(403, "user_banned")
        readAll(me).isProblem(403, "user_banned")
        list(me).andExpect { status { isOk() } }
        assertEquals(1, unread(me))
    }
}
