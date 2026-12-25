package br.edu.ctforum.integration.notification

import br.edu.ctforum.content.CommentEdited
import br.edu.ctforum.content.PostEdited
import br.edu.ctforum.shared.events.DomainEvent
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan notificacao-mencao S4, criteria 24-27: a mention added by an edit. */
@IntegrationTest
@RecordApplicationEvents
@Import(TestJwtConfig::class)
class NotificationListenerEditTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var published: ApplicationEvents

    private fun edit(
        target: String,
        id: String,
        author: TestUser,
        body: String,
    ) = change(target, id, author, "body" to body)

    private fun edits(): Long =
        published
            .stream(DomainEvent::class.java)
            .filter { it is PostEdited || it is CommentEdited }
            .count()

    @Test
    fun `criterion 24 - a mention added to a post or a comment notifies who had no notice of it`() {
        val author = user()
        val first = user()
        val added = user()
        val postId = publish(author, "@${first.nickname}")
        val commentId = comment(postId, author, "sem ninguém")
        settle()

        edit("posts", postId, author, "@${first.nickname} @${added.nickname}")
        settle()
        edit("comments", commentId, author, "agora @${added.nickname}")

        assertEquals(listOf(commentId, postId), inbox(added).map { it["sourceId"].asString() })
        assertEquals(listOf("MENTION", "MENTION"), inbox(added).map { it["type"].asString() })
        assertEquals(1, inbox(first).size)
    }

    @Test
    fun `criterion 25 - keeping, removing and restoring a mention neither adds nor deletes a notification`() {
        val author = user()
        val mentioned = user()
        val postId = publish(author, "@${mentioned.nickname}")
        val commentId = comment(postId, author, "@${mentioned.nickname}")
        val before = inbox(mentioned).map { it["id"].asString() }
        assertEquals(2, before.size)

        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            for (body in listOf("mantém @${mentioned.nickname}", "tira", "repõe @${mentioned.nickname}")) {
                edit(target, id, author, body)
                settle()
                assertEquals(before, inbox(mentioned).map { it["id"].asString() })
            }
        }
    }

    @Test
    fun `criterion 26 - an edit that mentions the person answered adds no notification for them`() {
        val postAuthor = user()
        val parentAuthor = user()
        val other = user()
        val postId = publish(postAuthor)
        val parentId = comment(postId, parentAuthor)
        val reply = comment(postId, other, parentId = parentId)
        val root = comment(postId, other)
        settle()
        // As if the reply notices were still to be created, so the edit is what reaches the storage first.
        jdbc.update("DELETE FROM notification WHERE source_id IN (?, ?)", UUID.fromString(reply), UUID.fromString(root))

        edit("comments", reply, other, "@${parentAuthor.nickname}")
        edit("comments", root, other, "@${postAuthor.nickname}")
        settle()

        assertEquals(0, count("SELECT count(*) FROM notification WHERE source_id IN (?, ?)", UUID.fromString(reply), UUID.fromString(root)))
    }

    @Test
    fun `an edit of the title alone publishes normally and notifies nobody`() {
        val author = user()
        val mentioned = user()
        val postId = publish(author)

        change("posts", postId, author, "title" to "para @${mentioned.nickname}")

        assertTrue(inbox(mentioned).isEmpty())
    }

    @Test
    fun `criterion 27 - a refused edit publishes no event`() {
        val author = user()
        val stranger = user()
        val mentioned = user()
        val postId = publish(author)
        val deletedId = comment(postId, author)
        delete("comments", deletedId, author)
        val oldId = comment(postId, author)
        jdbc.update("UPDATE comment SET created_at = now() - INTERVAL '16 minutes' WHERE id = ?", UUID.fromString(oldId))
        val body = "body" to "@${mentioned.nickname}"

        assertRefused(403, "not_author") { change("posts", postId, stranger, body) }
        assertRefused(409, "content_removed") { change("comments", deletedId, author, body) }
        assertRefused(422, "edit_window_closed") { change("comments", oldId, author, body) }

        assertEquals(0, edits())
        assertTrue(inbox(mentioned).isEmpty())

        // The recorder does see an accepted edit.
        edit("posts", postId, author, "ok")
        assertEquals(1, edits())
    }

    private fun rename(
        user: TestUser,
        nickname: String,
    ) = jdbc.update("UPDATE user_profile SET nickname = ? WHERE sub = ?", nickname, user.sub)

    @Test
    fun `an edit that keeps a mention of a nickname nobody had tells nobody once someone takes it`() {
        val author = user()
        val late = user()
        val nickname = "t${UUID.randomUUID().toString().replace("-", "").takeLast(16)}"
        val postId = publish(author, "oi @$nickname")
        val commentId = comment(postId, author, "oi @$nickname")
        settle()
        rename(late, nickname)

        edit("posts", postId, author, "olá @$nickname")
        edit("comments", commentId, author, "olá @${nickname.uppercase()}")

        assertTrue(inbox(late).isEmpty())
    }

    @Test
    fun `an edit that keeps a mention does not tell the new owner of the nickname`() {
        val author = user()
        val original = user()
        val newcomer = user()
        val postId = publish(author, "@${original.nickname}")
        val commentId = comment(postId, author, "@${original.nickname}")
        settle()
        rename(original, "z${original.nickname}".take(30))
        rename(newcomer, original.nickname)

        edit("posts", postId, author, "corrigido @${original.nickname}")
        edit("comments", commentId, author, "corrigido @${original.nickname}")

        assertTrue(inbox(newcomer).isEmpty())
        assertEquals(2, inbox(original).size)
    }

    @Test
    fun `a mention removed by one edit and written again by another counts as added`() {
        val author = user()
        val late = user()
        val nickname = "t${UUID.randomUUID().toString().replace("-", "").takeLast(16)}"
        val postId = publish(author, "@$nickname")
        settle()
        rename(late, nickname)

        edit("posts", postId, author, "sem ninguém")
        settle()
        edit("posts", postId, author, "de novo @$nickname")

        assertEquals(1, inbox(late).size)
    }
}
