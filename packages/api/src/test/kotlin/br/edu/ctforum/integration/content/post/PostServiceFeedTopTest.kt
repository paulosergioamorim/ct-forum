package br.edu.ctforum.integration.content.post

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.FeedPeriod
import br.edu.ctforum.content.post.internal.FeedSort
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.content.post.internal.PostSummary
import br.edu.ctforum.content.post.internal.PostVoteService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.CursorPage
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** `PostService.feed` with sort `top` (criterion 21 and the `top` part of 19 and 20). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostServiceFeedTopTest {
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

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val reader by lazy { content.user() }

    private fun feed(
        sort: FeedSort,
        period: String = "week",
        cursor: String? = null,
        limit: Int = 20,
        viewer: UUID = reader,
    ) = posts.feed(categoryId, viewer, sort, FeedPeriod.parse(period), cursor, limit)

    private fun CursorPage<PostSummary>.ids() = items.map { it.id }

    private fun top(
        period: String = "week",
        cursor: String? = null,
        limit: Int = 20,
    ) = feed(FeedSort.TOP, period, cursor, limit)

    /** Creates a post, then sets its score and age straight in the database. */
    private fun post(
        title: String,
        score: Int = 0,
        ageMinutes: Long = 0,
    ): UUID {
        val id = content.publish(categoryId, title = title)
        jdbc.update("UPDATE post SET score = ?, created_at = now() - make_interval(mins => ?) WHERE id = ?", score, ageMinutes.toInt(), id)
        return id
    }

    private fun day(count: Int) = count * 24 * 60L

    @Test
    fun `criterion 21 - top orders by score descending and, on a tie, the newest first`() {
        val low = post("baixo", score = 1)
        val tieOld = post("empate velho", score = 5)
        val tieNew = post("empate novo", score = 5)
        val high = post("alto", score = 9)
        val negative = post("negativo", score = -2)

        assertEquals(listOf(high, tieNew, tieOld, low, negative), top().ids())
    }

    @Test
    fun `criterion 21 - the week period keeps the last seven days`() {
        val inside = post("dentro", ageMinutes = day(6) + 23 * 60)
        post("fora", ageMinutes = day(7) + 1)

        assertEquals(listOf(inside), top().ids())
        assertEquals(listOf(inside), top(period = "week").ids())
    }

    @Test
    fun `criterion 21 - a post 7 days and 1 minute old is out of week and inside month`() {
        val old = post("velho", ageMinutes = day(7) + 1)
        assertEquals(emptyList(), top(period = "week").ids())
        assertEquals(listOf(old), top(period = "month").ids())
    }

    @Test
    fun `criterion 21 - day keeps the last 24 hours only, all keeps everything`() {
        val fresh = post("hoje", ageMinutes = 23 * 60)
        val yesterday = post("ontem", ageMinutes = day(1) + 1)
        val ancient = post("antigo", ageMinutes = day(400))

        assertEquals(listOf(fresh), top(period = "day").ids())
        assertEquals(setOf(fresh, yesterday, ancient), top(period = "all").ids().toSet())
        assertEquals(listOf(fresh, yesterday), top(period = "month").ids().sortedBy { listOf(fresh, yesterday).indexOf(it) })
    }

    @Test
    fun `criterion 21 - deleted and removed posts are left out of top`() {
        val keep = post("fica", score = 3)
        val gone = post("some", score = 9)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", gone)

        assertEquals(listOf(keep), top().ids())
    }

    @Test
    fun `criterion 21 - votes cast through the service drive the order`() {
        val first = post("primeiro")
        val second = post("segundo")
        votes.vote(second, content.user(), 1, isStaff = false)

        assertEquals(listOf(second, first), top().ids())
    }

    @Test
    fun `criterion 20 - top pages by score and id without repeating or skipping, ties included`() {
        val ids = List(7) { post("post $it", score = if (it < 4) 5 else it) }
        val expected = top(limit = 50).ids()
        assertEquals(7, expected.size)

        val first = top(limit = 3)
        val second = top(limit = 3, cursor = first.nextCursor)
        val third = top(limit = 3, cursor = second.nextCursor)
        assertEquals(expected, first.ids() + second.ids() + third.ids())
        assertNull(third.nextCursor)
        assertEquals(ids.toSet(), expected.toSet())
    }

    @Test
    fun `criterion 20 - a new-shaped cursor on top, and a top-shaped cursor on new, are invalid_cursor`() {
        post("post a")
        post("post b")
        val newCursor = feed(FeedSort.NEW, limit = 1).nextCursor
        val topCursor = top(limit = 1).nextCursor

        assertRefused(400, "invalid_cursor") { top(cursor = newCursor) }
        assertRefused(400, "invalid_cursor") { feed(FeedSort.NEW, cursor = topCursor) }
        val url = { text: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray()) }
        assertRefused(400, "invalid_cursor") { top(cursor = url("abc:not-a-uuid")) }
        for (sort in FeedSort.entries) {
            assertRefused(400, "invalid_cursor") { feed(sort, cursor = url("search:1.5:${UUID.randomUUID()}")) }
        }
    }

    @Test
    fun `criterion 6 - a score that is not an Int is invalid_cursor, a negative one is accepted`() {
        post("post a")
        val url = { text: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray()) }
        for (score in listOf("abc", "99999999999", "1.5", "")) {
            assertRefused(400, "invalid_cursor") { top(cursor = url("top:$score:${UUID.randomUUID()}")) }
        }
        assertEquals(0, top(cursor = url("top:-3:${UUID.randomUUID()}")).items.size)
        assertEquals(1, top(cursor = url("top:3:${UUID.randomUUID()}")).items.size)
    }

    @Test
    fun `criterion 23 - a top page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        content.publish(categoryId, title = "Primeiro")
        val viewer = reader
        stats.clear()
        feed(FeedSort.TOP, limit = 1, viewer = viewer)
        val onePost = stats.prepareStatementCount

        repeat(19) { content.publish(categoryId, title = "Autor distinto $it") }
        stats.clear()
        val page = feed(FeedSort.TOP, limit = 20, viewer = viewer)
        val twentyPosts = stats.prepareStatementCount

        assertEquals(20, page.items.size)
        assertEquals(
            20,
            page.items
                .map { it.author?.id }
                .toSet()
                .size,
        )
        // category exists + posts + authors and their avatars, the reader's votes, comment counts and file counts (one batch each)
        assertEquals(7, onePost)
        assertEquals(onePost, twentyPosts)
    }
}
