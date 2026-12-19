package br.edu.ctforum.notification

import br.edu.ctforum.notification.internal.NotificationEmailPolicy
import br.edu.ctforum.notification.internal.NotificationType.MENTION
import br.edu.ctforum.notification.internal.NotificationType.REPLY
import br.edu.ctforum.notification.internal.ReplyTarget
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Plan email-notifications S1, criteria 1, 2 and 7. */
class NotificationEmailPolicyTest {
    private val link = "http://web/posts/1"

    @Test
    fun `criterion 1 - a reply to a post and a reply to a comment have their own subject`() {
        val toPost = NotificationEmailPolicy.message(REPLY, ReplyTarget.POST, "ana", "oi", link)
        val toComment = NotificationEmailPolicy.message(REPLY, ReplyTarget.COMMENT, "ana", "oi", link)
        assertEquals("@ana respondeu ao seu post", toPost.subject)
        assertEquals("@ana respondeu ao seu comentário", toComment.subject)
    }

    @Test
    fun `criterion 1 - both parts carry the excerpt and the link`() {
        val message = NotificationEmailPolicy.message(REPLY, ReplyTarget.POST, "ana", "olá mundo", link)
        assertTrue("olá mundo" in message.text && link in message.text)
        assertTrue("olá mundo" in message.html && link in message.html)
    }

    @Test
    fun `criterion 2 - a mention says it mentioned you`() {
        assertEquals("@ana mencionou você", NotificationEmailPolicy.message(MENTION, null, "ana", "oi", link).subject)
    }

    @Test
    fun `criterion 7 - the html part escapes the excerpt`() {
        val message = NotificationEmailPolicy.message(MENTION, null, "ana", "<script>alert(1)</script> bold", link)
        assertFalse("<script>" in message.html)
        assertTrue("&lt;script&gt;" in message.html)
    }

    @Test
    fun `door 4 - the link has no double slash when the address ends in one`() {
        val id = UUID.randomUUID()
        assertEquals("http://web/posts/$id", NotificationEmailPolicy.linkToPost("http://web/", id))
        assertEquals("http://web/posts/$id", NotificationEmailPolicy.linkToPost("http://web", id))
    }
}
