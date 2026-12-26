package br.edu.ctforum.integration.inbox

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.sql.Timestamp
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@IntegrationTest
@Import(TestJwtConfig::class)
class InboxControllerTest : NotificationFixture() {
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
    fun `criterion 32 - a banned user reads but does not mark`() {
        val me = notified(1)
        val id = inbox(me).single()["id"].asString()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", me.sub)

        read(me, id).isProblem(403, "user_banned")
        readAll(me).isProblem(403, "user_banned")
        list(me).andExpect { status { isOk() } }
        assertEquals(1, unread(me))
    }

    @Test
    fun `criterion 4 - the list holds only the caller's notifications, newest first, in pages`() {
        val me = user()
        val other = user()
        val mine = publish(me)
        val theirs = publish(other)
        val ids = List(25) { comment(mine, other, "n$it") }
        comment(theirs, me)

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
        val url = { text: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray()) }
        val id = UUID.randomUUID()
        val bad = listOf("abc!!", "", url("garbage"), url("$id"), url("comments:$id"), url("top:3:$id"))
        for (cursor in bad) list(me, "?cursor=$cursor").isProblem(400, "invalid_cursor")
    }

    @Test
    fun `criterion 4 - unread that is not a boolean is validation_failed, true and false are accepted`() {
        val me = notified(2)

        for (bad in listOf("abc", "")) list(me, "?unread=$bad").isProblem(400, "validation_failed")
        assertEquals(2, list(me, "?unread=true").andExpect { status { isOk() } }.body()["items"].size())
        assertEquals(2, list(me, "?unread=false").andExpect { status { isOk() } }.body()["items"].size())
        read(me, inbox(me).first()["id"].asString())
        assertEquals(1, list(me, "?unread=true").body()["items"].size())
        assertEquals(2, list(me).body()["items"].size())
    }

    @Test
    fun `marking one and marking all answer 204`() {
        val me = notified(2)
        read(me, inbox(me).first()["id"].asString()).andExpect { status { isNoContent() } }
        assertEquals(1, unread(me))
        readAll(me).andExpect { status { isNoContent() } }
        assertEquals(0, unread(me))
    }

    @Test
    fun `feature-slices S2 criterion 1 - when POST comments answers the notification already exists`() {
        val me = user()
        val postId = publish(me)

        commentRequest(postId, user(), "olha").andExpect { status { isCreated() } }

        assertEquals(1, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", me.sub))
    }

    @Test
    fun `a notification is written with its documented fields`() {
        val me = user()
        val other = user()
        val postId = publish(me)
        val commentId = comment(postId, other, "olha")

        val item = inbox(me).single()
        assertEquals("REPLY", item["type"].asString())
        assertEquals("COMMENT", item["sourceType"].asString())
        assertEquals(commentId, item["sourceId"].asString())
        assertEquals(postId, item["postId"].asString())
        assertEquals(other.sub.toString(), item["actor"]["id"].asString())
        assertEquals(other.nickname, item["actor"]["nickname"].asString())
        assertEquals("olha", item["preview"].asString())
        assertEquals("ACTIVE", item["status"].asString())
        assertEquals(false, item["read"].asBoolean())
        assertEquals("POST", item["replyTo"].asString())
        assertTrue(item["createdAt"].asString().isNotEmpty())
        assertTrue(item["id"].asString().isNotEmpty())
    }
}
