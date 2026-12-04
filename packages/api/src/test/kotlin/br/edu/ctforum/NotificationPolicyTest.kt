package br.edu.ctforum

import br.edu.ctforum.notification.NotificationPolicy
import br.edu.ctforum.notification.NotificationType.MENTION
import br.edu.ctforum.notification.NotificationType.REPLY
import br.edu.ctforum.notification.Recipient
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals

class NotificationPolicyTest {
    private val author = UUID.randomUUID()
    private val replied = UUID.randomUUID()

    @Test
    fun `criteria 1 and 2 - a comment tells the author of what it answers`() {
        assertEquals(listOf(Recipient(replied, REPLY)), NotificationPolicy.recipientsOfComment(author, replied, emptySet()))
    }

    @Test
    fun `criterion 3 - answering oneself tells nobody`() {
        assertEquals(emptyList(), NotificationPolicy.recipientsOfComment(author, author, setOf(author)))
    }

    @Test
    fun `criteria 17 and 19 - a post tells whom it mentions, not its author`() {
        val mentioned = UUID.randomUUID()
        assertEquals(listOf(Recipient(mentioned, MENTION)), NotificationPolicy.recipientsOfPost(author, setOf(author, mentioned)))
    }

    @Test
    fun `criterion 21 - who is answered and mentioned gets the reply only`() {
        val mentioned = UUID.randomUUID()
        assertEquals(
            listOf(Recipient(replied, REPLY), Recipient(mentioned, MENTION)),
            NotificationPolicy.recipientsOfComment(author, replied, setOf(replied, mentioned, author)),
        )
    }

    @Test
    fun `criterion 26 - an edit that mentions the person answered adds no MENTION for them`() {
        val mentioned = UUID.randomUUID()
        assertEquals(
            listOf(Recipient(mentioned, MENTION)),
            NotificationPolicy.recipientsOfCommentEdit(author, replied, setOf(replied, mentioned, author)),
        )
    }
}
