package br.edu.ctforum

import br.edu.ctforum.notification.NotificationPolicy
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
        assertEquals(listOf(Recipient(replied, REPLY)), NotificationPolicy.recipientsOfComment(author, replied))
    }

    @Test
    fun `criterion 3 - answering oneself tells nobody`() {
        assertEquals(emptyList(), NotificationPolicy.recipientsOfComment(author, author))
    }
}
