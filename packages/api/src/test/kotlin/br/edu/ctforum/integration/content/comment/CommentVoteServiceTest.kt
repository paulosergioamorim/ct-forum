package br.edu.ctforum.integration.content.comment

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.VoteResponse
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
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

/** `CommentVoteService` (criterion 38: the rules of criteria 31-37 on comments). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentVoteServiceTest {
    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private fun add(
        postId: UUID,
        text: String = "comentário",
        parentId: UUID? = null,
        author: UUID = content.user(),
    ): UUID = comments.create(postId, author, text, parentId, isStaff = false).id

    @Autowired
    lateinit var votes: CommentVoteService

    private val postId by lazy { content.publish(categoryId, title = "Post dos comentários") }

    private fun comment(
        author: UUID = content.user(),
        parent: UUID? = null,
    ) = add(postId, parentId = parent, author = author)

    private fun voteOf(
        id: UUID,
        user: UUID,
        value: Int,
    ) = votes.vote(id, user, value, isStaff = false)

    private fun VoteResponse.isVote(
        score: Int,
        myVote: Int,
    ) {
        assertEquals(score, this.score)
        assertEquals(myVote, this.myVote)
    }

    private fun scoreOf(id: UUID) = jdbc.queryForObject("SELECT score FROM comment WHERE id = ?", Int::class.java, id)!!

    private fun voteRows(id: UUID) = jdbc.queryForObject("SELECT count(*) FROM comment_vote WHERE comment_id = ?", Int::class.java, id)!!

    private fun listed(viewer: UUID) = comments.list(postId, viewer, null, 50).items

    /** Sleeps inside every write to the vote and score tables, so a read-then-write implementation always loses updates. */
    private fun <T> withSlowWrites(block: () -> T): T {
        jdbc.execute(
            "CREATE OR REPLACE FUNCTION slow_write() RETURNS TRIGGER AS \$\$ BEGIN PERFORM pg_sleep(0.1); RETURN NEW; END \$\$ LANGUAGE plpgsql",
        )
        jdbc.execute("CREATE TRIGGER slow_cvote BEFORE INSERT OR UPDATE ON comment_vote FOR EACH ROW EXECUTE FUNCTION slow_write()")
        jdbc.execute("CREATE TRIGGER slow_cscore BEFORE UPDATE ON comment FOR EACH ROW EXECUTE FUNCTION slow_write()")
        try {
            return block()
        } finally {
            jdbc.execute("DROP TRIGGER slow_cvote ON comment_vote")
            jdbc.execute("DROP TRIGGER slow_cscore ON comment")
        }
    }

    private fun <T> allAtOnce(
        count: Int,
        task: (Int) -> T,
    ): List<T> {
        val barrier = CyclicBarrier(count)
        val pool = Executors.newFixedThreadPool(count)
        try {
            val futures =
                (0 until count).map { i ->
                    pool.submit<T> {
                        barrier.await(10, TimeUnit.SECONDS)
                        task(i)
                    }
                }
            return futures.map { it.get(60, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `criterion 38 - the first vote counts, a different value moves the score by 2, the same value changes nothing`() {
        val id = comment()
        val me = content.user()
        voteOf(id, me, 1).isVote(1, 1)
        voteOf(id, me, -1).isVote(-1, -1)
        voteOf(id, me, -1).isVote(-1, -1)
        votes.unvote(id, me).isVote(0, 0)
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 38 - votes of different users add up and a vote of -1 first gives -1`() {
        val id = comment()
        voteOf(id, content.user(), 1).isVote(1, 1)
        voteOf(id, content.user(), 1).isVote(2, 1)
        voteOf(id, content.user(), -1).isVote(1, -1)
        assertEquals(1, scoreOf(id))
        assertEquals(3, voteRows(id))
    }

    @Test
    fun `criterion 38 - delete without a vote answers 200 and leaves the score as the other votes made it`() {
        val id = comment()
        voteOf(id, content.user(), 1)
        votes.unvote(id, content.user()).isVote(1, 0)
        assertEquals(1, scoreOf(id))
    }

    @Test
    fun `criterion 38 - the service refuses an unknown comment and a value other than 1 or -1`() {
        val id = comment()
        val me = content.user()
        for (bad in listOf(0, 2, -2)) assertRefused(400, "validation_failed") { voteOf(id, me, bad) }
        assertRefused(404, "comment_not_found") { voteOf(UUID.randomUUID(), me, 1) }
        assertRefused(404, "comment_not_found") { votes.unvote(UUID.randomUUID(), me) }
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 38 - a deleted or removed comment is 409 content_removed on put and delete`() {
        val author = content.user()
        val deleted = comment(author)
        val removed = comment(author)
        comments.delete(deleted, author)
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        for (id in listOf(deleted, removed)) {
            assertRefused(409, "content_removed") { voteOf(id, content.user(), 1) }
            assertRefused(409, "content_removed") { votes.unvote(id, content.user()) }
        }
    }

    @Test
    fun `criterion 38 - the author may vote on their own comment`() {
        val author = content.user()
        voteOf(comment(author), author, 1).isVote(1, 1)
    }

    @Test
    fun `criterion 38 - the comment list shows the sum of the votes and the myVote of whoever reads, replies included`() {
        val author = content.user()
        val root = comment(author)
        comment(author, parent = root)
        val reply = requireNotNull(listed(author).single { it.id == root }.replies).single().id
        val ana = content.user()
        voteOf(root, ana, 1)
        voteOf(root, content.user(), 1)
        voteOf(reply, ana, -1)

        val asAna = listed(ana).single { it.id == root }
        assertEquals(2, asAna.score)
        assertEquals(1, asAna.myVote)
        assertEquals(-1, requireNotNull(asAna.replies)[0].score)
        assertEquals(-1, requireNotNull(asAna.replies)[0].myVote)
        val asOther = listed(content.user()).single { it.id == root }
        assertEquals(2, asOther.score)
        assertEquals(0, asOther.myVote)
        assertEquals(0, requireNotNull(asOther.replies)[0].myVote)
    }

    @Test
    fun `criterion 38 - the vote is in the response of PATCH and of a new comment is 0`() {
        val author = content.user()
        val id = comment(author)
        voteOf(id, author, -1)
        val edited = comments.edit(id, author, "editado")
        assertEquals(-1, edited.myVote)
        assertEquals(-1, edited.score)
    }

    @Test
    fun `criterion 38 - 20 users voting 1 at the same time give score 20 and 20 rows`() {
        val id = comment()
        val users = List(20) { content.user() }
        withSlowWrites { allAtOnce(20) { voteOf(id, users[it], 1) } }
        assertEquals(20, scoreOf(id))
        assertEquals(20, voteRows(id))
    }

    @Test
    fun `criterion 38 - the same user sending 1 and -1 at the same time ends with one row and a matching score`() {
        val id = comment()
        val me = content.user()
        withSlowWrites { allAtOnce(2) { voteOf(id, me, if (it == 0) 1 else -1) } }
        assertEquals(1, voteRows(id))
        val value = jdbc.queryForObject("SELECT value FROM comment_vote WHERE comment_id = ?", Int::class.java, id)!!
        assertEquals(value, scoreOf(id))
    }

    @Test
    fun `criterion 38 - deleting or removing a comment keeps its votes and score, and it stays in the tree`() {
        val author = content.user()
        val deleted = comment(author)
        val removed = comment(author)
        for (id in listOf(deleted, removed)) {
            voteOf(id, content.user(), 1)
            voteOf(id, content.user(), 1)
            voteOf(id, content.user(), -1)
        }
        comments.delete(deleted, author)
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        for (id in listOf(deleted, removed)) {
            assertEquals(3, voteRows(id))
            assertEquals(1, scoreOf(id))
        }
        val items = listed(author).associateBy { it.id }
        assertEquals(1, items.getValue(deleted).score)
        assertEquals(1, items.getValue(removed).score)
        assertEquals(ContentStatus.REMOVED_BY_MODERATOR, items.getValue(removed).status)
    }
}
