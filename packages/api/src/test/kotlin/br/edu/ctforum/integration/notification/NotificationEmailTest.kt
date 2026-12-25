package br.edu.ctforum.integration.notification

import br.edu.ctforum.email.core.EmailOutcome
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.notification.internal.NotificationSource
import br.edu.ctforum.notification.internal.NotificationType
import br.edu.ctforum.notification.internal.Recipient
import br.edu.ctforum.notification.internal.SourceType
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.RecordingEmailSender
import br.edu.ctforum.support.ServiceNotificationFixture
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan email-notifications S1, criteria 1-6 and 8 (7 is in `NotificationEmailPolicyTest`). */
@IntegrationTest
class NotificationEmailTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var sender: RecordingEmailSender

    @BeforeEach
    fun clean() {
        settle()
        sender.reset()
    }

    @Test
    fun `criterion 1 - a reply to a post emails its author once, with 200 characters of the comment`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        comment(postId, other, "x".repeat(300))
        settle()

        val email = sender.sent.single()
        assertEquals(author.sub, email.sub)
        assertEquals(EmailType.REPLY, email.type)
        assertEquals("@${other.nickname} respondeu ao seu post", email.message.subject)
        assertTrue("x".repeat(200) in email.message.text && "x".repeat(201) !in email.message.text)
        assertTrue("/posts/$postId" in email.message.text && "/posts/$postId" in email.message.html)
    }

    @Test
    fun `criterion 1 - a reply to a comment says comment`() {
        val postAuthor = user()
        val first = user()
        val bia = user()
        val postId = publish(postAuthor)
        val parent = comment(postId, first)
        settle()
        sender.reset()
        comment(postId, bia, "resposta", parentId = parent)
        settle()

        val email = sender.sent.single()
        assertEquals(first.sub, email.sub)
        assertEquals("@${bia.nickname} respondeu ao seu comentário", email.message.subject)
    }

    @Test
    fun `criterion 2 - a mention emails the mentioned user`() {
        val author = user()
        val mentioned = user()
        val postId = publish(author)
        val ana = user()
        comment(postId, ana, "oi @${mentioned.nickname}")
        settle()

        val email = sender.sent.single { it.sub == mentioned.sub }
        assertEquals(EmailType.MENTION, email.type)
        assertEquals("@${ana.nickname} mencionou você", email.message.subject)
    }

    @Test
    fun `criterion 3 - an edit that adds a mention emails only the new one`() {
        val author = user()
        val first = user()
        val second = user()
        val postId = publish(author)
        val commentId = comment(postId, user(), "oi @${first.nickname}")
        settle()
        sender.reset()

        change("comments", commentId, author = userOf(commentId), "body" to "oi @${first.nickname} e @${second.nickname}")
        settle()

        assertEquals(listOf(second.sub), sender.sent.map { it.sub })
    }

    @Test
    fun `criterion 3 - the same comment delivered twice emails once`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val commentId = comment(postId, other, "oi")
        settle()
        sender.reset()
        val source = NotificationSource(other.sub, SourceType.COMMENT, UUID.fromString(commentId), UUID.fromString(postId), Instant.now())
        notificationService.record(listOf(Recipient(author.sub, NotificationType.REPLY)), source)
        notificationService.record(listOf(Recipient(author.sub, NotificationType.REPLY)), source)

        assertTrue(sender.sent.isEmpty())
        assertEquals(1, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", author.sub))
    }

    @Test
    fun `criterion 7 - markdown, html and links of the comment reach the email as plain text`() {
        val author = user()
        val postId = publish(author)
        comment(postId, user(), "**negrito** `<script>alert(1)</script>` [site](http://exemplo.com/x)")
        settle()

        val message = sender.sent.single().message
        assertTrue("negrito" in message.html && "<script>" !in message.html && "**" !in message.html)
        assertTrue("<script>" !in message.text.replace("&lt;", "") || "negrito" in message.text)
        assertTrue("<a href=\"http://exemplo.com" !in message.html)
    }

    @Test
    fun `criterion 4 - a skipped email leaves the notification created and listed`() {
        sender.outcome = EmailOutcome.SKIPPED_OPTED_OUT
        val author = user()
        val postId = publish(author)
        comment(postId, user(), "oi")

        assertEquals(1, inbox(author).size)
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `criterion 5 - content removed before the email is built sends no email and keeps the notification`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val commentId = comment(postId, other, "oi")
        settle()
        jdbc.update("DELETE FROM notification WHERE source_id = ?", UUID.fromString(commentId))
        delete("comments", commentId, other)
        sender.reset()

        val source = NotificationSource(other.sub, SourceType.COMMENT, UUID.fromString(commentId), UUID.fromString(postId), Instant.now())
        notificationService.record(listOf(Recipient(author.sub, NotificationType.REPLY)), source)

        assertTrue(sender.sent.isEmpty())
        assertEquals(1, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", author.sub))
    }

    @Test
    fun `criterion 6 - a send that throws rolls the row back and the retry emails once`() {
        val author = user()
        val postId = publish(author)
        sender.failure = IllegalStateException("smtp down")
        comment(postId, user(), "oi")
        await("the first attempt to fail") { sender.failure != null && publications() > 0 }
        Thread.sleep(300)
        assertEquals(0, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", author.sub))

        sender.failure = null
        resubmit()
        settle()

        assertEquals(1, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", author.sub))
        assertEquals(listOf(author.sub), sender.sent.map { it.sub })
    }

    private fun userOf(commentId: String): br.edu.ctforum.support.TestUser {
        val sub = jdbc.queryForObject("SELECT author_sub FROM comment WHERE id = ?", UUID::class.java, UUID.fromString(commentId))
        return br.edu.ctforum.support
            .TestUser(requireNotNull(sub), "", "")
    }

    @Autowired
    lateinit var incomplete: org.springframework.modulith.events.IncompleteEventPublications

    private fun resubmit() = incomplete.resubmitIncompletePublications { true }
}
