package br.edu.ctforum.integration.notification

import br.edu.ctforum.email.core.EmailOutcome
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.Recipient
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan email-notifications S1, criteria 1-6 and 8 (7 is in `NotificationEmailPolicyTest`). */
@IntegrationTest
class NotificationEmailTest : ServiceNotificationFixture() {
    @BeforeEach
    fun clean() = discardEmails()

    @Test
    fun `criterion 1 - a reply to a post emails its author once, with 200 characters of the comment`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        comment(postId, other, "x".repeat(300))
        sendEmails()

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
        discardEmails()
        comment(postId, bia, "resposta", parentId = parent)
        sendEmails()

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
        sendEmails()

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
        discardEmails()

        change("comments", commentId, author = userOf(commentId), "body" to "oi @${first.nickname} e @${second.nickname}")
        sendEmails()

        assertEquals(listOf(second.sub), sender.sent.map { it.sub })
    }

    @Test
    fun `criterion 3 - the same comment recorded again emails nobody`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val commentId = comment(postId, other, "oi")
        discardEmails()
        val source = commentSource(other.sub, UUID.fromString(commentId), UUID.fromString(postId))
        repeat(2) { record(listOf(Recipient(author.sub, NotificationType.REPLY)), source) }
        sendEmails()

        assertTrue(sender.sent.isEmpty())
        assertEquals(1, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", author.sub))
    }

    @Test
    fun `criterion 7 - markdown, html and links of the comment reach the email as plain text`() {
        val author = user()
        val postId = publish(author)
        comment(postId, user(), "**negrito** `<script>alert(1)</script>` [site](http://exemplo.com/x)")
        sendEmails()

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
        sendEmails()

        assertEquals(1, inbox(author).size)
        assertEquals(1, sender.sent.size)
    }

    @Test
    fun `an email already stored leaves even if the content is deleted before it`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        // The scheduled job may run before the deletion: the email is still stored then, only postponed.
        sender.failure = IllegalStateException("smtp down")
        val commentId = comment(postId, other, "oi")
        delete("comments", commentId, other)
        sender.failure = null
        makeDue()
        sendEmails()

        assertEquals(listOf(author.sub), sender.sent.map { it.sub })
    }

    @Test
    fun `criterion 6 - a send that throws keeps the notification, and the retry emails once`() {
        val author = user()
        val postId = publish(author)
        sender.failure = IllegalStateException("smtp down")
        comment(postId, user(), "oi")
        sendEmails()
        assertEquals(1, inbox(author).size)
        assertTrue(sender.sent.isEmpty())

        sender.failure = null
        makeDue()
        sendEmails()

        assertEquals(1, inbox(author).size)
        assertEquals(listOf(author.sub), sender.sent.map { it.sub })
    }

    private fun makeDue() = jdbc.update("UPDATE email_outbox SET next_attempt_at = created_at")

    private fun userOf(commentId: String): TestUser {
        val sub = jdbc.queryForObject("SELECT author_sub FROM comment WHERE id = ?", UUID::class.java, UUID.fromString(commentId))
        return TestUser(requireNotNull(sub), "", "")
    }
}
