package br.edu.ctforum.integration.content.post

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.VoteResponse
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.content.post.internal.PostVoteService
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

/** `PostVoteService` (criteria 31-37). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostVoteServiceTest {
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

    @Autowired
    lateinit var votes: PostVoteService

    private fun publish(author: UUID = content.user()) = content.publish(categoryId, title = "Post votado", author = author)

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

    private fun scoreOf(id: UUID) = jdbc.queryForObject("SELECT score FROM post WHERE id = ?", Int::class.java, id)!!

    private fun voteRows(id: UUID) = jdbc.queryForObject("SELECT count(*) FROM post_vote WHERE post_id = ?", Int::class.java, id)!!

    private fun voteSum(id: UUID) =
        jdbc.queryForObject("SELECT coalesce(sum(value), 0) FROM post_vote WHERE post_id = ?", Int::class.java, id)!!

    /** Sleeps inside every write to the vote and score tables, so a read-then-write implementation always loses updates. */
    private fun <T> withSlowWrites(block: () -> T): T {
        jdbc.execute(
            "CREATE OR REPLACE FUNCTION slow_write() RETURNS TRIGGER AS \$\$ BEGIN PERFORM pg_sleep(0.1); RETURN NEW; END \$\$ LANGUAGE plpgsql",
        )
        jdbc.execute("CREATE TRIGGER slow_vote BEFORE INSERT OR UPDATE ON post_vote FOR EACH ROW EXECUTE FUNCTION slow_write()")
        jdbc.execute("CREATE TRIGGER slow_score BEFORE UPDATE ON post FOR EACH ROW EXECUTE FUNCTION slow_write()")
        try {
            return block()
        } finally {
            jdbc.execute("DROP TRIGGER slow_vote ON post_vote")
            jdbc.execute("DROP TRIGGER slow_score ON post")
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
    fun `criterion 31 - the first vote counts, a different value moves the score by 2, the same value changes nothing`() {
        val id = publish()
        val me = content.user()
        voteOf(id, me, 1).isVote(score = 1, myVote = 1)
        voteOf(id, me, 1).isVote(score = 1, myVote = 1)
        voteOf(id, me, -1).isVote(score = -1, myVote = -1) // 1 -> -1 is a move of 2
        voteOf(id, me, -1).isVote(score = -1, myVote = -1)
        votes.unvote(id, me).isVote(score = 0, myVote = 0)
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 31 - a first vote of -1 gives score -1, and votes of different users add up`() {
        val id = publish()
        voteOf(id, content.user(), -1).isVote(score = -1, myVote = -1)
        voteOf(id, content.user(), 1).isVote(score = 0, myVote = 1)
        voteOf(id, content.user(), 1).isVote(score = 1, myVote = 1)
        assertEquals(1, scoreOf(id))
        assertEquals(3, voteRows(id))
    }

    @Test
    fun `criterion 32 - delete without a vote answers 200 and leaves the score as the other votes made it`() {
        val id = publish()
        voteOf(id, content.user(), 1).isVote(score = 1, myVote = 1)
        votes.unvote(id, content.user()).isVote(score = 1, myVote = 0)
        assertEquals(1, scoreOf(id))
    }

    @Test
    fun `criterion 32 - delete of a negative vote raises the score back`() {
        val id = publish()
        val me = content.user()
        voteOf(id, me, -1).isVote(score = -1, myVote = -1)
        votes.unvote(id, me).isVote(score = 0, myVote = 0)
    }

    @Test
    fun `criterion 33 - the service refuses a value other than 1 or -1 and changes nothing`() {
        val id = publish()
        val me = content.user()
        for (bad in listOf(0, 2, -2)) assertRefused(400, "validation_failed") { voteOf(id, me, bad) }
        assertEquals(0, voteRows(id))
        assertEquals(0, scoreOf(id))
    }

    @Test
    fun `criterion 33 - an unknown post is 404 post_not_found on put and delete`() {
        val me = content.user()
        assertRefused(404, "post_not_found") { voteOf(UUID.randomUUID(), me, 1) }
        assertRefused(404, "post_not_found") { votes.unvote(UUID.randomUUID(), me) }
    }

    @Test
    fun `criterion 33 - a deleted or removed post is 409 content_removed on put and delete`() {
        val author = content.user()
        val deleted = publish(author)
        posts.delete(deleted, author)
        val removed = publish(author)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        val me = content.user()
        for (id in listOf(deleted, removed)) {
            assertRefused(409, "content_removed") { voteOf(id, me, 1) }
            assertRefused(409, "content_removed") { votes.unvote(id, me) }
        }
        assertEquals(0, voteRows(deleted) + voteRows(removed))
    }

    @Test
    fun `criterion 34 - the author may vote on their own post`() {
        val author = content.user()
        voteOf(publish(author), author, 1).isVote(score = 1, myVote = 1)
    }

    @Test
    fun `criterion 35 - GET post shows the sum of the votes and the myVote of whoever reads`() {
        val id = publish()
        val up1 = content.user()
        val up2 = content.user()
        val down = content.user()
        val none = content.user()
        voteOf(id, up1, 1)
        voteOf(id, up2, 1)
        voteOf(id, down, -1)
        for ((reader, mine) in listOf(up1 to 1, up2 to 1, down to -1, none to 0)) {
            val read = posts.get(id, reader)
            assertEquals(1, read.score)
            assertEquals(mine, read.myVote)
        }
        assertEquals(1, voteSum(id))
    }

    @Test
    fun `criterion 35 - the vote is in the response of PATCH for the author who voted`() {
        val author = content.user()
        val id = publish(author)
        voteOf(id, author, -1)
        val edited = posts.edit(id, author, "Editado", null)
        assertEquals(-1, edited.myVote)
        assertEquals(-1, edited.score)
    }

    @Test
    fun `criterion 36 - 20 users voting 1 at the same time give score 20 and 20 rows`() {
        val id = publish()
        val users = List(20) { content.user() }
        withSlowWrites { allAtOnce(20) { voteOf(id, users[it], 1) } }
        assertEquals(20, scoreOf(id))
        assertEquals(20, voteRows(id))
        assertEquals(20, voteSum(id))
    }

    @Test
    fun `criterion 36 - 20 users flipping and removing votes at the same time keep score equal to the sum`() {
        val id = publish()
        val users = List(20) { content.user() }
        users.forEach { voteOf(id, it, 1) }
        withSlowWrites {
            allAtOnce(20) { i ->
                when (i % 3) {
                    0 -> voteOf(id, users[i], -1)
                    1 -> votes.unvote(id, users[i])
                    else -> voteOf(id, users[i], 1)
                }
            }
        }
        assertEquals(voteSum(id), scoreOf(id))
        assertEquals((0 until 20).count { it % 3 != 1 }, voteRows(id))
    }

    @Test
    fun `criterion 36 - the same user sending 1 and -1 at the same time ends with one row and a matching score`() {
        val id = publish()
        val me = content.user()
        withSlowWrites { allAtOnce(2) { voteOf(id, me, if (it == 0) 1 else -1) } }
        assertEquals(1, voteRows(id))
        assertEquals(voteSum(id), scoreOf(id))
    }

    @Test
    fun `criterion 36 - the same user sending the same vote 10 times at the same time counts once`() {
        val id = publish()
        val me = content.user()
        withSlowWrites { allAtOnce(10) { voteOf(id, me, 1) } }
        assertEquals(1, voteRows(id))
        assertEquals(1, scoreOf(id))
    }

    @Test
    fun `criterion 37 - deleting or removing a post keeps its votes and score`() {
        val author = content.user()
        val deleted = publish(author)
        val removed = publish(author)
        for (id in listOf(deleted, removed)) {
            voteOf(id, content.user(), 1)
            voteOf(id, content.user(), 1)
            voteOf(id, content.user(), -1)
        }
        posts.delete(deleted, author)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        for ((id, status) in listOf(deleted to ContentStatus.DELETED_BY_AUTHOR, removed to ContentStatus.REMOVED_BY_MODERATOR)) {
            assertEquals(3, voteRows(id))
            assertEquals(1, scoreOf(id))
            val read = posts.get(id, author)
            assertEquals(status, read.status)
            assertEquals(1, read.score)
        }
    }
}
