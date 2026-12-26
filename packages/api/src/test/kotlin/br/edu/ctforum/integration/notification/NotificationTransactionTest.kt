package br.edu.ctforum.integration.notification

import br.edu.ctforum.email.persistence.QueuedEmailRepository
import br.edu.ctforum.moderation.core.ModerationService
import br.edu.ctforum.notification.core.ModerationKind
import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.Recipient
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.IllegalTransactionStateException
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Plan feature-slices S2, criteria 1 to 3: a notification and its email are written in the transaction that causes them.
 * A trigger that refuses the notifications of one recipient is what makes an insert fail.
 */
@IntegrationTest
class NotificationTransactionTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var emails: QueuedEmailRepository

    private val moderator by lazy { user(role = "MODERATOR") }

    @BeforeEach
    fun clean() = discardEmails()

    @AfterEach
    fun repair() = jdbc.execute("DROP TRIGGER IF EXISTS refuse_notification ON notification")

    private fun refuseNotificationsOf(recipient: TestUser) {
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION refuse_notification() RETURNS TRIGGER LANGUAGE plpgsql AS
            ${'$'}${'$'} BEGIN RAISE EXCEPTION 'refused by the test'; END ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            CREATE TRIGGER refuse_notification BEFORE INSERT ON notification FOR EACH ROW
            WHEN (NEW.recipient_sub = '${recipient.sub}') EXECUTE FUNCTION refuse_notification()
            """,
        )
    }

    private fun assertRefusedByTheTrigger(call: () -> Unit) {
        val failure = assertFails(call)
        val causes = generateSequence(failure) { it.cause }
        assertTrue(causes.any { "refused by the test" in it.message.orEmpty() }, failure.toString())
    }

    private fun writtenBy(
        table: String,
        author: TestUser,
    ) = count("SELECT count(*) FROM $table WHERE author_sub = ?", author.sub)

    private fun actionsOn(target: UUID) = count("SELECT count(*) FROM moderation_action WHERE target_id = ?", target)

    private fun statusOf(
        table: String,
        id: String,
    ) = jdbc.queryForObject("SELECT status FROM $table WHERE id = ?", String::class.java, UUID.fromString(id))

    private fun bodyOf(
        table: String,
        id: String,
    ) = jdbc.queryForObject("SELECT body FROM $table WHERE id = ?", String::class.java, UUID.fromString(id))

    @Test
    fun `criterion 2 - a post, a comment or an edit whose notification fails is not written`() {
        val bia = user()
        val postOfBia = publish(bia)
        val ana = user()
        val postId = publish(ana, "antes")
        val commentId = comment(postId, ana, "antes")
        refuseNotificationsOf(bia)

        assertRefusedByTheTrigger { publish(ana, "@${bia.nickname}") }
        assertRefusedByTheTrigger { comment(postOfBia, ana) }
        assertRefusedByTheTrigger { change("posts", postId, ana, "body" to "@${bia.nickname}") }
        assertRefusedByTheTrigger { change("comments", commentId, ana, "body" to "@${bia.nickname}") }

        assertEquals(1, writtenBy("post", ana))
        assertEquals(1, writtenBy("comment", ana))
        assertEquals("antes", bodyOf("post", postId))
        assertEquals("antes", bodyOf("comment", commentId))
        assertEquals(0, count("SELECT count(*) FROM email_outbox"))
    }

    @Test
    fun `criterion 2 - a removal, a ban or an unban whose notification fails is not decided`() {
        val bia = user()
        val postId = publish(bia)
        val commentId = comment(postId, bia)
        val banned = "SELECT count(*) FROM user_profile WHERE sub = ? AND banned_at IS NOT NULL"
        refuseNotificationsOf(bia)

        assertRefusedByTheTrigger { moderation.removePost(moderator.sub, UUID.fromString(postId), "motivo") }
        assertRefusedByTheTrigger { moderation.removeComment(moderator.sub, UUID.fromString(commentId), "motivo") }
        assertRefusedByTheTrigger { moderation.ban(moderator.sub, bia.sub, "motivo") }

        assertEquals("ACTIVE", statusOf("post", postId))
        assertEquals("ACTIVE", statusOf("comment", commentId))
        assertEquals(0, count(banned, bia.sub))
        listOf(UUID.fromString(postId), UUID.fromString(commentId), bia.sub).forEach { assertEquals(0, actionsOn(it)) }

        repair()
        moderation.ban(moderator.sub, bia.sub, "motivo")
        refuseNotificationsOf(bia)
        assertRefusedByTheTrigger { moderation.unban(moderator.sub, bia.sub) }

        assertEquals(1, count(banned, bia.sub))
        assertEquals(1, actionsOn(bia.sub))
    }

    @Test
    fun `criterion 2 - what rolls back after the notification takes it and its email along`() {
        val bia = user()
        val postId = publish(bia)
        transactions.executeWithoutResult {
            comment(postId, user())
            assertEquals(1, inbox(bia).size)
            it.setRollbackOnly()
        }

        assertEquals(emptyList(), inbox(bia))
        sendEmails()
        assertEquals(emptyList(), sender.sent.toList())
    }

    @Test
    fun `criterion 2 - recording outside a transaction is refused`() {
        val bia = user()
        val id = UUID.randomUUID()

        assertFailsWith<IllegalTransactionStateException> {
            notificationService.record(listOf(Recipient(bia.sub, NotificationType.REPLY)), commentSource(user().sub, id, id))
        }
        assertFailsWith<IllegalTransactionStateException> {
            notificationService.recordModeration(bia.sub, ModerationKind.BAN, id, null, null, Instant.now())
        }
        assertEquals(emptyList(), inbox(bia))
    }

    /** A row of the outbox: whom it is for, who caused it, its type, its subject and its text. */
    private data class Stored(
        val recipient: UUID?,
        val actor: UUID?,
        val type: String?,
        val subject: String,
        val text: String,
    )

    /**
     * What [action] stores, read before its transaction ends, so the scheduled job cannot have sent any of it. That
     * nothing was sent by then shows the action itself sends nothing.
     */
    private fun emailsOf(action: () -> Unit): Set<Stored> =
        requireNotNull(
            transactions.execute { transaction ->
                action()
                emails.flush()
                val rows =
                    jdbc.query("SELECT * FROM email_outbox") { row, _ ->
                        Stored(
                            row.getObject("recipient_sub", UUID::class.java),
                            row.getObject("actor_sub", UUID::class.java),
                            row.getString("type"),
                            row.getString("subject"),
                            row.getString("text_body"),
                        )
                    }
                assertEquals(emptyList(), sender.sent.toList())
                assertEquals(rows.size, rows.toSet().size, "an email was stored twice: $rows")
                transaction.setRollbackOnly()
                rows.toSet()
            },
        )

    private fun link(postId: String) = "http://localhost:5173/posts/$postId"

    @Test
    fun `criterion 3 - a reply and a mention store one email each, caused by the author of the comment`() {
        val bia = user()
        val caio = user()
        val ana = user()
        val postId = publish(bia)
        val body = "oi @${caio.nickname} e @${bia.nickname}"

        val stored = emailsOf { comment(postId, ana, body) }

        val reply = "@${ana.nickname} respondeu ao seu post"
        val mention = "@${ana.nickname} mencionou você"
        assertEquals(
            setOf(
                Stored(bia.sub, ana.sub, "REPLY", reply, "$reply\n\n$body\n\n${link(postId)}"),
                Stored(caio.sub, ana.sub, "MENTION", mention, "$mention\n\n$body\n\n${link(postId)}"),
            ),
            stored,
        )
    }

    @Test
    fun `criterion 3 - a reply to a comment says so`() {
        val bia = user()
        val ana = user()
        val postId = publish(user())
        val parentId = comment(postId, bia)
        discardEmails()

        val stored = emailsOf { comment(postId, ana, "sim", parentId) }

        val subject = "@${ana.nickname} respondeu ao seu comentário"
        assertEquals(setOf(Stored(bia.sub, ana.sub, "REPLY", subject, "$subject\n\nsim\n\n${link(postId)}")), stored)
    }

    @Test
    fun `criterion 3 - an edit emails only whom it adds, with the text as edited`() {
        val caio = user()
        val davi = user()
        val ana = user()
        val postId = publish(ana, "oi @${caio.nickname}", title = "Dúvida")
        discardEmails()
        val body = "oi @${caio.nickname} e @${davi.nickname}"

        val stored =
            emailsOf {
                change("posts", postId, ana, "title" to "Dúvida nova", "body" to body)
                change("posts", postId, ana, "body" to "$body!")
            }

        val subject = "@${ana.nickname} mencionou você"
        val text = "$subject\n\nDúvida nova\n$body\n\n${link(postId)}"
        assertEquals(setOf(Stored(davi.sub, ana.sub, "MENTION", subject, text)), stored)
    }

    @Test
    fun `criterion 3 - of two recipients only the one not told before gets an email`() {
        val bia = Recipient(user().sub, NotificationType.REPLY)
        val caio = Recipient(user().sub, NotificationType.MENTION)
        val source = commentSource(user().sub, UUID.randomUUID(), UUID.randomUUID())
        record(listOf(bia), source)
        discardEmails()

        val stored = emailsOf { record(listOf(bia, caio), source) }

        assertEquals(listOf<UUID?>(caio.sub), stored.map { it.recipient })
        // It points at no content: it must not stay for another suite to list.
        jdbc.update("DELETE FROM notification WHERE source_id = ?", source.id)
    }

    @Test
    fun `criterion 3 - each decision of a moderator stores one email, which names no actor`() {
        val bia = user()
        val postId = publish(user(), title = "Dúvida")
        val postOfBia = publish(bia, title = "Título")
        val commentId = comment(postId, bia)
        discardEmails()

        val stored =
            emailsOf {
                moderation.removePost(moderator.sub, UUID.fromString(postOfBia), "motivo")
                moderation.removeComment(moderator.sub, UUID.fromString(commentId), "motivo")
                moderation.ban(moderator.sub, bia.sub, "motivo")
                moderation.ban(moderator.sub, bia.sub, "de novo")
                moderation.unban(moderator.sub, bia.sub)
            }

        fun notice(
            subject: String,
            text: String,
        ) = Stored(bia.sub, null, "MODERATION", subject, "$subject\n\n$text")
        assertEquals(
            setOf(
                notice("Seu post foi removido pela moderação", "A moderação removeu seu post “Título”.\n\n${link(postOfBia)}"),
                notice(
                    "Seu comentário foi removido pela moderação",
                    "A moderação removeu seu comentário em “Dúvida”.\n\n${link(postId)}",
                ),
                notice("Sua conta foi suspensa", "Sua conta foi suspensa pela moderação."),
                notice("Sua suspensão foi retirada", "A moderação retirou a suspensão da sua conta."),
            ),
            stored,
        )
    }
}
