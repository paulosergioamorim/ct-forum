package br.edu.ctforum.integration.inbox

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.util.UUID
import kotlin.test.assertEquals

/** `InboxService`: the pages of the notifications and what they cost (criterion 8 and plan feature-slices S2, criterion 12). */
@IntegrationTest
@Import(TestJwtConfig::class)
class InboxServiceTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private fun unread(user: TestUser) = notificationService.unreadCount(user.sub).count

    private fun page(
        user: TestUser,
        limit: Int,
    ) = inboxService.list(user.sub, null, limit)

    /** A user with [howMany] notifications, each from its own comment. */
    private fun notified(howMany: Int): TestUser {
        val me = user()
        val other = user()
        val postId = publish(me)
        repeat(howMany) { comment(postId, other) }
        return me
    }

    /** Alternating read and unread, newest first: unread `a`, read `b`, unread `c`, read `d`, unread `e`. */
    private fun fiveWithTwoRead(me: TestUser): List<String> {
        val other = user()
        val postId = publish(me)
        val ids = List(5) { comment(postId, other, "n$it") }.reversed()
        val notifications = inboxService.list(me.sub, null, 50).items
        listOf(1, 3).forEach { notificationService.markRead(me.sub, notifications[it].id) }
        return ids
    }

    @Test
    fun `criterion 1 - unread lists only the unread ones, newest first, and follows a reading`() {
        val me = user()
        val ids = fiveWithTwoRead(me)

        val unread = inboxService.list(me.sub, null, 50, unread = true)

        assertEquals(listOf(ids[0], ids[2], ids[4]), unread.items.map { it.sourceId.toString() })
        assertEquals(listOf(false, false, false), unread.items.map { it.read })
        notificationService.markRead(me.sub, unread.items.first().id)
        assertEquals(2, inboxService.list(me.sub, null, 50, unread = true).items.size)
        notificationService.markAllRead(me.sub)
        val none = inboxService.list(me.sub, null, 50, unread = true)
        assertEquals(emptyList(), none.items)
        assertEquals(null, none.nextCursor)
    }

    @Test
    fun `criterion 2 - with unread, a limit smaller than the unread ones pages over the unread ones alone`() {
        val me = user()
        val ids = fiveWithTwoRead(me)

        val first = inboxService.list(me.sub, null, 2, unread = true)
        val rest = inboxService.list(me.sub, first.nextCursor, 2, unread = true)

        assertEquals(listOf(ids[0], ids[2]), first.items.map { it.sourceId.toString() })
        assertEquals(listOf(ids[4]), rest.items.map { it.sourceId.toString() })
        assertEquals(null, rest.nextCursor)
    }

    @Test
    fun `criterion 3 - without unread or with false the list has every notification`() {
        val me = user()
        fiveWithTwoRead(me)

        assertEquals(5, inboxService.list(me.sub, null, 50).items.size)
        assertEquals(5, inboxService.list(me.sub, null, 50, unread = false).items.size)
    }

    @Test
    fun `criterion 5 - unread never lists the notification of another user`() {
        val a = user()
        val b = user()
        val other = user()
        comment(publish(a), other)
        val postOfB = publish(b)
        comment(postOfB, other)
        comment(postOfB, other)

        assertEquals(1, inboxService.list(a.sub, null, 50, unread = true).items.size)
        assertEquals(2, inboxService.list(b.sub, null, 50, unread = true).items.size)
    }

    @Test
    fun `criterion 6 - the unread count equals what paging unread to the end collects`() {
        val me = notified(45)

        val collected = mutableListOf<String>()
        var cursor: String? = null
        do {
            val page = inboxService.list(me.sub, cursor, 20, unread = true)
            collected += page.items.map { it.id.toString() }
            cursor = page.nextCursor
        } while (cursor != null)

        assertEquals(45, collected.size)
        assertEquals(45, collected.toSet().size)
        assertEquals(45, unread(me))
    }

    @Test
    fun `criterion 10 - a reply says whether it answers a post or a comment and a mention says nothing`() {
        val alice = user()
        val bob = user()
        val carol = user()
        val dave = user()
        val postId = publish(alice)
        val bobsComment = comment(postId, bob)
        comment(postId, carol, "resposta", parentId = bobsComment)
        publish(dave, "oi @${alice.nickname}")

        assertEquals(
            listOf("MENTION" to null, "REPLY" to "POST"),
            inbox(alice).map { it["type"].asString() to it["replyTo"].takeUnless { r -> r.isNull }?.asString() },
        )
        assertEquals(
            listOf("REPLY" to "COMMENT"),
            inbox(bob).map { it["type"].asString() to it["replyTo"].asString() },
        )
    }

    @Test
    fun `criterion 9 - a post and a root comment have no parent comment, a reply has the one it answers`() {
        val author = user()
        val postId = publish(author)
        val root = comment(postId, author)
        val reply = comment(postId, author, "resposta", parentId = root)

        val posts = postService.targets(listOf(UUID.fromString(postId)))
        val comments = commentService.targets(listOf(UUID.fromString(root), UUID.fromString(reply)))

        assertEquals(null, posts.getValue(UUID.fromString(postId)).parentCommentId)
        assertEquals(null, comments.getValue(UUID.fromString(root)).parentCommentId)
        assertEquals(UUID.fromString(root), comments.getValue(UUID.fromString(reply)).parentCommentId)
    }

    @Test
    fun `criterion 8 - a page of 10 notifications by 10 actors costs the same statements as a page of 1`() {
        val me = user()
        val postId = publish(me)
        repeat(10) { comment(postId, user()) }
        // Not to run while the statements are counted.
        sendEmails()
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        page(me, 1)
        val one = stats.prepareStatementCount
        stats.clear()
        val page = page(me, 10)
        val ten = stats.prepareStatementCount

        assertEquals(
            10,
            page.items
                .map { it.actor?.id }
                .toSet()
                .size,
        )
        // the page + one batch of comments + one batch of actors + one of their avatars
        assertEquals(4, one)
        assertEquals(one, ten)
    }

    @Test
    fun `criterion 8 - a page of posts and comments by many actors costs a fixed number of statements`() {
        val me = user()
        val postId = publish(user())
        repeat(5) {
            publish(user(), "@${me.nickname}")
            comment(postId, user(), "@${me.nickname}")
        }
        sendEmails()
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        page(me, 2)
        val two = stats.prepareStatementCount
        stats.clear()
        val page = page(me, 10)
        val ten = stats.prepareStatementCount

        assertEquals(10, page.items.size)
        // the page + one batch of posts + one of comments + one of actors + one of their avatars
        assertEquals(5, two)
        assertEquals(two, ten)
    }

    @Test
    fun `list gives the newest first and pages by cursor without repeating`() {
        val me = user()
        val other = user()
        val postId = publish(me)
        val ids = List(5) { comment(postId, other, "n$it") }

        val first = inboxService.list(me.sub, null, 3)
        val rest = inboxService.list(me.sub, first.nextCursor, 3)

        assertEquals(ids.reversed(), (first.items + rest.items).map { it.sourceId.toString() })
        assertEquals(null, rest.nextCursor)
    }
}
