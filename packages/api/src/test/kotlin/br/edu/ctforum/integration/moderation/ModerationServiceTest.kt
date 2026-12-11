package br.edu.ctforum.integration.moderation

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.FeedPeriod
import br.edu.ctforum.content.post.internal.FeedSort
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `ModerationService`: bans and removals (plan phase-1 criteria 39-47). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ModerationServiceTest {
    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private fun publish(
        author: UUID = content.user(),
        title: String = "Post denunciado",
        body: String = "texto do post",
    ) = content.publish(categoryId, title, body, author)

    private fun comment(
        postId: UUID,
        author: UUID = content.user(),
        parent: UUID? = null,
        body: String = "texto do comentário",
    ) = comments.create(postId, author, body, parent, isStaff = false).id

    /** Runs [call] twice at the same moment; each result is "ok" or the status and `code` that refused it. */
    private fun twiceAtOnce(call: (Int) -> Unit): List<String> {
        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            return List(2) { n ->
                pool.submit<String> {
                    barrier.await(10, TimeUnit.SECONDS)
                    try {
                        call(n)
                        "ok"
                    } catch (refused: ApiException) {
                        "${refused.status.value()} ${refused.code}"
                    }
                }
            }.map { it.get(30, TimeUnit.SECONDS) }.sortedByDescending { it == "ok" }
        } finally {
            pool.shutdownNow()
        }
    }

    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var commentVotes: CommentVoteService

    private fun isBanned(sub: UUID) = profiles.findDtos(setOf(sub)).getValue(sub).banned

    private fun actions(
        target: UUID,
        action: String,
    ) = jdbc.queryForList("SELECT * FROM moderation_action WHERE target_id = ? AND action = ?", target, action)

    private fun actions(target: UUID) =
        jdbc.queryForList("SELECT action, target_type, reason FROM moderation_action WHERE target_id = ?", target)

    @Test
    fun `criterion 39 - an admin can ban too`() {
        val target = content.user()
        moderation.ban(UUID.randomUUID(), target, "spam in the forum")
        assertEquals(true, isBanned(target))
    }

    @Test
    fun `criterion 40 - banning yourself is 422 cannot_ban_self`() {
        val moderator = UUID.randomUUID()
        assertRefused(422, "cannot_ban_self") { moderation.ban(moderator, moderator, "spam") }
        assertEquals(0, actions(moderator, "BAN").size)
    }

    @Test
    fun `criterion 40 - a sub without a profile is 404 user_not_found`() {
        val ghost = UUID.randomUUID()
        assertRefused(404, "user_not_found") { moderation.ban(UUID.randomUUID(), ghost, "spam") }
        assertRefused(404, "user_not_found") { moderation.unban(UUID.randomUUID(), ghost) }
        assertEquals(0, actions(ghost, "BAN").size)
    }

    @Test
    fun `criterion 41 - banning an already banned user is 204 with no second action`() {
        val moderator = UUID.randomUUID()
        val target = content.user()
        moderation.ban(moderator, target, "spam in the forum")
        moderation.ban(moderator, target, "another reason")
        assertEquals(1, actions(target, "BAN").size)
        assertEquals("spam in the forum", actions(target, "BAN")[0]["reason"])
    }

    @Test
    fun `criterion 42 - unbanning someone who is not banned is 204 with no action`() {
        val target = content.user()
        moderation.unban(UUID.randomUUID(), target)
        assertEquals(0, actions(target, "UNBAN").size)
    }

    @Test
    fun `criterion 45 - a moderator or an admin removes a post, it becomes a placeholder and leaves the feed`() {
        val id = publish()
        moderation.removePost(UUID.randomUUID(), id, "conteúdo ofensivo")
        val gone = posts.get(id, content.user())
        assertEquals(ContentStatus.REMOVED_BY_MODERATOR, gone.status)
        assertNull(gone.title)
        assertNull(gone.body)
        assertNull(gone.author)
        assertTrue(posts.feed(categoryId, content.user(), FeedSort.NEW, FeedPeriod.WEEK, null, 50).items.none { it.id == id })
        val row = actions(id).single()
        assertEquals("REMOVE_POST", row["action"])
        assertEquals("POST", row["target_type"])
        assertEquals("conteúdo ofensivo", row["reason"])
    }

    @Test
    fun `criterion 46 - a removed comment keeps its place, its replies, its votes and its score`() {
        val postId = publish()
        val root = comment(postId)
        val reply = comment(postId, parent = root)
        commentVotes.vote(root, content.user(), 1, isStaff = false)

        moderation.removeComment(UUID.randomUUID(), root, "conteúdo ofensivo")

        val item = comments.list(postId, content.user(), null, null).items[0]
        assertEquals(root, item.id)
        assertEquals(ContentStatus.REMOVED_BY_MODERATOR, item.status)
        assertNull(item.body)
        assertNull(item.author)
        assertEquals(1, item.score)
        assertEquals(reply, requireNotNull(item.replies)[0].id)
        assertEquals(ContentStatus.ACTIVE, requireNotNull(item.replies)[0].status)
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM comment_vote WHERE comment_id = ?", Int::class.java, root))
        assertEquals("REMOVE_COMMENT", actions(root).single()["action"])
    }

    @Test
    fun `criterion 47 - an unknown target is 404 and an item that is already gone is 409, without a second action`() {
        val actor = UUID.randomUUID()

        fun removePost(id: UUID) = moderation.removePost(actor, id, "conteúdo ofensivo")

        fun removeComment(id: UUID) = moderation.removeComment(actor, id, "conteúdo ofensivo")
        assertRefused(404, "post_not_found") { removePost(UUID.randomUUID()) }
        assertRefused(404, "comment_not_found") { removeComment(UUID.randomUUID()) }

        val removed = publish()
        removePost(removed)
        assertRefused(409, "content_removed") { removePost(removed) }
        assertEquals(1, actions(removed).size)

        val author = content.user()
        val deleted = publish(author)
        posts.delete(deleted, author)
        assertRefused(409, "content_removed") { removePost(deleted) }
        assertEquals(0, actions(deleted).size)

        val commentId = comment(publish(), author)
        comments.delete(commentId, author)
        assertRefused(409, "content_removed") { removeComment(commentId) }
    }

    @Test
    fun `criterion 47 - two moderators removing the same post at once change it once and record one action`() {
        val id = publish()
        assertEquals(listOf("ok", "409 content_removed"), twiceAtOnce { moderation.removePost(UUID.randomUUID(), id, "conteúdo ofensivo") })
        assertEquals(1, actions(id).size)
    }

    @Test
    fun `a ban and the unban after it change the profile and are each recorded`() {
        val moderator = UUID.randomUUID()
        val target = content.user()

        moderation.ban(moderator, target, "spam in the forum")
        assertEquals(true, isBanned(target))
        val ban = actions(target, "BAN").single()
        assertEquals(moderator, ban["actor_sub"])
        assertEquals("USER", ban["target_type"])
        assertEquals("spam in the forum", ban["reason"])

        moderation.unban(moderator, target)
        assertEquals(false, isBanned(target))
        val unban = actions(target, "UNBAN").single()
        assertEquals(moderator, unban["actor_sub"])
        assertNull(unban["reason"])
    }
}
