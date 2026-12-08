package br.edu.ctforum.notification

import br.edu.ctforum.notification.internal.NotificationPolicy
import br.edu.ctforum.notification.internal.NotificationType.MENTION
import br.edu.ctforum.notification.internal.NotificationType.REPLY
import br.edu.ctforum.notification.internal.Recipient
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals

class NotificationPolicyTest {
    private val author = UUID.randomUUID()
    private val replied = UUID.randomUUID()

    @Test
    fun `lgpd criterion 22 - a deleted account is not told, and tells nobody`() {
        val gone = UUID.randomUUID()
        val recipients = listOf(Recipient(replied, REPLY), Recipient(gone, MENTION))
        assertEquals(listOf(Recipient(replied, REPLY)), NotificationPolicy.reachable(recipients, author, setOf(gone)))
        assertEquals(emptyList(), NotificationPolicy.reachable(recipients, author, setOf(author)))
    }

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

    @Test
    fun `mention cap - only the free places of the ten are filled, in order, and a reply or a known user takes none`() {
        val known = UUID.randomUUID()
        val told = (1..7).associate { UUID.randomUUID() to MENTION } + (known to MENTION) + (UUID.randomUUID() to REPLY)
        val fresh = List(3) { Recipient(UUID.randomUUID(), MENTION) }
        val reply = Recipient(replied, REPLY)

        val candidates = listOf(Recipient(known, MENTION), reply) + fresh

        assertEquals(listOf(reply) + fresh.take(2), NotificationPolicy.admitForContent(candidates, told))
    }

    @Test
    fun `mention cap - a full content admits no mention`() {
        val told = (1..10).associate { UUID.randomUUID() to MENTION }
        assertEquals(emptyList(), NotificationPolicy.admitForContent(listOf(Recipient(UUID.randomUUID(), MENTION)), told))
    }
}
