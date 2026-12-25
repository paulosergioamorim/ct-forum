package br.edu.ctforum.integration.notification

import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.notification.NotificationAccountService
import br.edu.ctforum.notification.internal.ModerationKind
import br.edu.ctforum.notification.internal.NotificationService
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.RecordingEmailSender
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.JsonNode
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plan email-notifications S2, criteria 1-12: a moderation decision becomes a notification in the list. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationModerationTest : NotificationFixture() {
    @Autowired
    lateinit var service: NotificationService

    @Autowired
    lateinit var accountNotifications: NotificationAccountService

    @Autowired
    lateinit var transactions: TransactionTemplate

    @Autowired
    lateinit var sender: RecordingEmailSender

    private val moderator by lazy { user(role = "MODERATOR") }
    private val reason = "motivo secreto da moderação"

    private fun removePost(
        postId: String,
        by: TestUser = moderator,
    ) = mvc
        .post("/api/v1/moderation/posts/$postId/removal") {
            header("Authorization", by.auth)
            contentType = MediaType.APPLICATION_JSON
            content = json("reason" to reason)
        }.andExpect { status { isNoContent() } }

    private fun removeComment(
        commentId: String,
        by: TestUser = moderator,
    ) = mvc
        .post("/api/v1/moderation/comments/$commentId/removal") {
            header("Authorization", by.auth)
            contentType = MediaType.APPLICATION_JSON
            content = json("reason" to reason)
        }.andExpect { status { isNoContent() } }

    private fun ban(target: TestUser) =
        mvc
            .put("/api/v1/moderation/users/${target.sub}/ban") {
                header("Authorization", moderator.auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to reason)
            }.andExpect { status { isNoContent() } }

    private fun unban(target: TestUser) =
        mvc
            .delete("/api/v1/moderation/users/${target.sub}/ban") { header("Authorization", moderator.auth) }
            .andExpect { status { isNoContent() } }

    private fun moderationRows(user: TestUser) =
        count("SELECT count(*) FROM notification WHERE recipient_sub = ? AND type = 'MODERATION'", user.sub)

    private fun moderationItems(user: TestUser): List<JsonNode> = inbox(user).filter { it["type"].asString() == "MODERATION" }

    @Test
    fun `criterion 1 - removing a post notifies its author with the action and the post`() {
        val author = user()
        val postId = publish(author, title = "Meu título")
        removePost(postId)
        settle()

        val row = jdbc.queryForMap("SELECT * FROM notification WHERE recipient_sub = ? AND type = 'MODERATION'", author.sub)
        assertEquals("REMOVE_POST", row["moderation_action"])
        assertEquals("MODERATION_ACTION", row["source_type"])
        assertEquals(UUID.fromString(postId), row["post_id"])
        assertNull(row["actor_sub"])
        val actionId =
            jdbc.queryForObject(
                "SELECT id FROM moderation_action WHERE target_id = ?",
                UUID::class.java,
                UUID.fromString(postId),
            )
        assertEquals(actionId, row["source_id"])
    }

    @Test
    fun `criterion 2 - removing a comment notifies its author with the post it belongs to`() {
        val postAuthor = user()
        val author = user()
        val postId = publish(postAuthor)
        removeComment(comment(postId, author))
        settle()

        val row = jdbc.queryForMap("SELECT * FROM notification WHERE recipient_sub = ? AND type = 'MODERATION'", author.sub)
        assertEquals("REMOVE_COMMENT", row["moderation_action"])
        assertEquals(UUID.fromString(postId), row["post_id"])
    }

    @Test
    fun `criterion 3 - banning notifies once and banning again notifies nobody`() {
        val target = user()
        ban(target)
        ban(target)
        settle()

        assertEquals("BAN", moderationItems(target).single()["moderationAction"].asString())
        assertNull(moderationItems(target).single()["postId"].let { if (it.isNull) null else it })
    }

    @Test
    fun `criterion 4 - unbanning a banned user notifies, unbanning one who is not banned does not`() {
        val target = user()
        unban(target)
        settle()
        assertEquals(0, moderationRows(target))

        ban(target)
        unban(target)
        settle()
        assertEquals(listOf("UNBAN", "BAN"), moderationItems(target).map { it["moderationAction"].asString() })
    }

    @Test
    fun `criterion 5 - a moderator removing their own post is notified`() {
        val postId = publish(moderator)
        removePost(postId)
        settle()

        assertTrue(moderationItems(moderator).any { it["moderationAction"].asString() == "REMOVE_POST" })
    }

    @Test
    fun `criterion 6 - a deleted account gets no notice`() {
        val gone = user()
        jdbc.update("UPDATE user_profile SET deleted = true WHERE sub = ?", gone.sub)

        service.recordModeration(gone.sub, ModerationKind.BAN, UUID.randomUUID(), null, Instant.now())

        assertEquals(0, moderationRows(gone))
    }

    @Test
    fun `criterion 7 - the same decision delivered twice is one notice`() {
        val target = user()
        val actionId = UUID.randomUUID()
        repeat(2) { service.recordModeration(target.sub, ModerationKind.BAN, actionId, null, Instant.now()) }

        assertEquals(1, moderationRows(target))
    }

    @Test
    fun `criterion 8 - the item has the action and the title, and never the moderator or the reason`() {
        val author = user()
        val postId = publish(author, title = "Título removido")
        removePost(postId)

        val item = moderationItems(author).single()
        assertEquals("MODERATION", item["type"].asString())
        assertEquals("REMOVE_POST", item["moderationAction"].asString())
        assertEquals("Título removido", item["contentTitle"].asString())
        assertEquals(postId, item["postId"].asString())
        assertTrue(item["actor"].isNull)
        assertTrue(item["preview"].isNull)
        val json = item.toString()
        assertFalse(reason in json)
        assertFalse(moderator.sub.toString() in json)
    }

    @Test
    fun `criterion 8 - the title of a removed comment is the title of its post`() {
        val postId = publish(user(), title = "Post do comentário")
        val author = user()
        removeComment(comment(postId, author))

        assertEquals("Post do comentário", moderationItems(author).single()["contentTitle"].asString())
    }

    @Test
    fun `criterion 9 - a banned user lists the notice of the ban but cannot mark it read`() {
        val target = user()
        ban(target)
        val item = moderationItems(target).single()

        list(target).andExpect { status { isOk() } }
        mvc
            .post("/api/v1/notifications/${item["id"].asString()}/read") { header("Authorization", target.auth) }
            .andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("user_banned") }
            }
    }

    @Test
    fun `criterion 10 - the bell counts unread moderation notices`() {
        val target = user()
        ban(target)
        settle()

        mvc
            .get("/api/v1/notifications/unread-count") { header("Authorization", target.auth) }
            .andExpect { jsonPath("$.count") { value(1) } }
    }

    @Test
    fun `criterion 11 - an account is exported with its notices and erased with them`() {
        val target = user()
        ban(target)
        settle()

        val exported = accountNotifications.export(target.sub).single()
        assertEquals("MODERATION", exported.type)
        assertEquals("BAN", exported.moderationAction)

        transactions.executeWithoutResult { accountNotifications.erase(target.sub) }
        assertEquals(0, moderationRows(target))
    }

    @Test
    fun `criterion 12 - the kind check rejects a moderation row without an action and a reply with one`() {
        val sub = UUID.randomUUID()
        val insert =
            """
            INSERT INTO notification (id, recipient_sub, type, source_type, source_id, moderation_action, created_at)
            VALUES (uuidv7(), ?, ?, ?, uuidv7(), ?, now())
            """
        assertFailsWith<DataIntegrityViolationException> { jdbc.update(insert, sub, "MODERATION", "MODERATION_ACTION", null) }
        assertFailsWith<DataIntegrityViolationException> { jdbc.update(insert, sub, "REPLY", "COMMENT", "BAN") }
        assertNotNull(jdbc.update(insert, sub, "MODERATION", "MODERATION_ACTION", "BAN"))
    }

    @Test
    fun `S3 criteria 1 and 2 - a removal emails the author once, in Portuguese, without the moderator, the reason or the text`() {
        val author = user()
        val postId = publish(author, title = "Meu título", body = "texto que sera removido")
        settle()
        sender.reset()
        removePost(postId)
        settle()

        val email = sender.sent.single()
        assertEquals(author.sub, email.sub)
        assertEquals(EmailType.MODERATION, email.type)
        assertEquals("Seu post foi removido pela moderação", email.message.subject)
        assertTrue("Meu título" in email.message.text && "/posts/$postId" in email.message.html)
        val everything = email.message.subject + email.message.text + email.message.html
        assertFalse(reason in everything || moderator.sub.toString() in everything || "texto que sera removido" in everything)
    }

    @Test
    fun `S3 criterion 1 - a comment removal emails its author with the title of its post and the link`() {
        val postId = publish(user(), title = "Post do comentário")
        val author = user()
        val commentId = comment(postId, author)
        settle()
        sender.reset()
        removeComment(commentId)
        settle()

        val email = sender.sent.single { it.sub == author.sub && it.type == EmailType.MODERATION }
        assertEquals("Seu comentário foi removido pela moderação", email.message.subject)
        assertTrue("Post do comentário" in email.message.text && "/posts/$postId" in email.message.html)
    }

    @Test
    fun `S3 criterion 1 - a ban and an unban email the user with no link`() {
        val target = user()
        settle()
        sender.reset()
        ban(target)
        unban(target)
        settle()

        assertEquals(
            setOf("Sua conta foi suspensa", "Sua suspensão foi retirada"),
            sender.sent
                .filter { it.sub == target.sub }
                .map { it.message.subject }
                .toSet(),
        )
        assertTrue(sender.sent.none { "http" in it.message.text })
    }

    @Test
    fun `S3 criterion 3 - a user who switched the type off still has the notice listed`() {
        sender.outcome = br.edu.ctforum.email.core.EmailOutcome.SKIPPED_OPTED_OUT
        val target = user()
        ban(target)

        assertEquals(1, moderationItems(target).size)
        assertEquals(1, sender.sent.count { it.sub == target.sub })
        sender.reset()
    }

    @Test
    fun `S3 criterion 4 - the same decision delivered twice sends one email`() {
        val target = user()
        settle()
        sender.reset()
        val actionId = UUID.randomUUID()
        repeat(2) { service.recordModeration(target.sub, ModerationKind.BAN, actionId, null, Instant.now()) }

        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `S3 criterion 5 - a send that throws leaves no notice, and the retry emails once`() {
        val target = user()
        settle()
        sender.reset()
        val actionId = UUID.randomUUID()
        sender.failure = IllegalStateException("smtp down")
        assertFailsWith<IllegalStateException> { service.recordModeration(target.sub, ModerationKind.BAN, actionId, null, Instant.now()) }
        assertEquals(0, moderationRows(target))

        sender.failure = null
        service.recordModeration(target.sub, ModerationKind.BAN, actionId, null, Instant.now())

        assertEquals(1, moderationRows(target))
        assertEquals(1, sender.sent.size)
    }
}
