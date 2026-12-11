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
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `PostService.feed` with sort `hot` (AD-045). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostServiceFeedHotTest {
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

    private fun hot(
        period: String = "week",
        cursor: String? = null,
        limit: Int = 20,
    ) = feed(FeedSort.HOT, period, cursor, limit)

    /** One instant for the whole test, so posts of the same age have exactly the same `created_at`. */
    private val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)

    /** Creates a post, then sets its score and age straight in the database. */
    private fun post(
        title: String,
        score: Int = 0,
        ageDays: Long = 0,
    ): UUID {
        val id = content.publish(categoryId, title = title)
        jdbc.update(
            "UPDATE post SET score = ?, created_at = ? WHERE id = ?",
            score,
            OffsetDateTime.ofInstant(now.minus(ageDays, ChronoUnit.DAYS), ZoneOffset.UTC),
            id,
        )
        return id
    }

    @Test
    fun `criterion 1 - at the same age the higher score comes first`() {
        val ten = post("dez", score = 10)
        val zero = post("zero")
        val hundred = post("cem", score = 100)

        assertEquals(listOf(hundred, ten, zero), hot().ids())
    }

    @Test
    fun `criterion 1 - one day weighs as much as ten times the score`() {
        val oldHundred = post("cem de ontem", score = 100, ageDays = 1)
        val newOne = post("um de hoje", score = 1)
        val oldFive = post("cinco de ontem", score = 5, ageDays = 1)

        assertEquals(listOf(oldHundred, newOne, oldFive), hot().ids())
    }

    @Test
    fun `criterion 1 - two days outweigh a score of 50`() {
        val old = post("cinquenta de anteontem", score = 50, ageDays = 2)
        val fresh = post("zero de hoje")

        assertEquals(listOf(fresh, old), hot().ids())
    }

    @Test
    fun `criteria 2 and 3 - a negative score sinks, and -1, 0 and 1 tie with the newest id first`() {
        // Created from the highest score to the lowest, so "newest id first" is the opposite of "highest score first".
        val one = post("mais um", score = 1)
        val zero = post("zero")
        val minusOne = post("menos um", score = -1)
        val minusTen = post("menos dez", score = -10)

        assertEquals(listOf(minusOne, zero, one, minusTen), hot().ids())
    }

    @Test
    fun `criterion 1 - hot_rank is the signed log of the score plus days since 2026`() {
        val expected = mapOf(100 to 12.0, 1 to 10.0, 0 to 10.0, -1000 to 7.0)

        for ((score, rank) in expected) {
            val id = post("score $score", score = score)
            // Ten days after the fixed instant of the formula (AD-045).
            jdbc.update("UPDATE post SET created_at = TIMESTAMPTZ '2026-01-11 00:00:00+00' WHERE id = ?", id)
            val stored = jdbc.queryForObject("SELECT hot_rank FROM post WHERE id = ?", Double::class.java, id)
            assertEquals(rank, requireNotNull(stored), 1e-9, "score $score")
        }
    }

    @Test
    fun `criterion 4 - votes cast through the service drive the order`() {
        val first = post("primeiro")
        val second = post("segundo")
        val third = post("terceiro")

        fun vote(
            id: UUID,
            value: Int,
        ) = votes.vote(id, content.user(), value, isStaff = false)

        repeat(2) { vote(first, 1) }
        repeat(2) { vote(third, -1) }

        assertEquals(listOf(first, second, third), hot().ids())
    }

    @Test
    fun `criterion 5 - period does not change the hot feed`() {
        val ancient = post("antigo", ageDays = 40)
        val fresh = post("novo")

        for (period in listOf("day", "week", "month", "all")) {
            assertEquals(listOf(fresh, ancient), hot(period = period).ids(), period)
        }
    }

    @Test
    fun `criterion 6 - a bad period or limit is validation_failed`() {
        assertRefused(400, "validation_failed") { hot(period = "year") }
        assertRefused(400, "validation_failed") { hot(limit = 0) }
        assertRefused(400, "validation_failed") { hot(limit = 51) }
    }

    @Test
    fun `criterion 7 - only active posts of the category are listed`() {
        val keep = post("fica")
        val removed = post("removido", score = 9)
        val deleted = post("apagado", score = 9)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        jdbc.update("UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE id = ?", deleted)
        val elsewhere = post("de outra categoria", score = 9)
        jdbc.update("UPDATE post SET category_id = ? WHERE id = ?", content.category(), elsewhere)

        assertEquals(listOf(keep), hot().ids())
    }

    @Test
    fun `criteria 8 and 9 - 45 posts with limit 20 give pages of 20, 20 and 5, ties across the boundaries`() {
        // Five posts at each of nine ages: ties of `hot_rank` straddle the page boundaries when limit is 7 too.
        val ids = List(45) { post("post $it", ageDays = (it / 5).toLong()) }
        val expected = ids.chunked(5).flatMap { it.reversed() }

        for ((limit, sizes) in listOf(20 to listOf(20, 20, 5), 7 to listOf(7, 7, 7, 7, 7, 7, 3))) {
            val pages = mutableListOf(hot(limit = limit))
            while (pages.last().nextCursor != null) {
                pages.add(hot(limit = limit, cursor = pages.last().nextCursor))
            }
            assertEquals(sizes, pages.map { it.items.size })
            assertEquals(expected, pages.flatMap { it.ids() })
        }
    }

    @Test
    fun `criterion 7 - later pages leave out removed, deleted and other categories' posts`() {
        val last = post("ultimo", ageDays = 3)
        val removed = post("removido", ageDays = 2)
        val deleted = post("apagado", ageDays = 2)
        val elsewhere = post("de outra categoria", ageDays = 2)
        val first = post("primeiro")
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        jdbc.update("UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE id = ?", deleted)
        jdbc.update("UPDATE post SET category_id = ? WHERE id = ?", content.category(), elsewhere)

        val page = hot(limit = 1)
        assertEquals(listOf(first), page.ids())
        val cursor = requireNotNull(page.nextCursor)
        assertTrue(String(Base64.getUrlDecoder().decode(cursor)).startsWith("hot:"))
        assertEquals(listOf(last), hot(limit = 10, cursor = cursor).ids())
    }

    @Test
    fun `criterion 9 - an empty category has no items and no cursor`() {
        val page = hot()

        assertEquals(0, page.items.size)
        assertNull(page.nextCursor)
    }

    @Test
    fun `criterion 10 - cursors of new and top, and any other text, are invalid_cursor on hot`() {
        post("post a")
        post("post b")
        val garbage = listOf("abc", "hot:1.0:not-a-uuid", "hot:NaN:${UUID.randomUUID()}", "hot:1E999:${UUID.randomUUID()}")
        val encoded = garbage.map { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }

        for (bad in listOf(feed(FeedSort.NEW, limit = 1).nextCursor, feed(FeedSort.TOP, limit = 1).nextCursor, "%%%") + encoded) {
            assertRefused(400, "invalid_cursor") { hot(cursor = bad) }
        }
    }

    @Test
    fun `criterion 11 - a hot cursor on new or top is invalid_cursor`() {
        post("post a")
        post("post b")
        val cursor = hot(limit = 1).nextCursor

        for (sort in listOf(FeedSort.NEW, FeedSort.TOP)) {
            assertRefused(400, "invalid_cursor") { feed(sort, cursor = cursor) }
        }
    }

    @Test
    fun `criterion 12 - a hot page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        content.publish(categoryId, title = "Primeiro")
        val viewer = reader
        stats.clear()
        feed(FeedSort.HOT, limit = 1, viewer = viewer)
        val onePost = stats.prepareStatementCount

        repeat(19) { content.publish(categoryId, title = "Autor distinto $it") }
        stats.clear()
        val page = feed(FeedSort.HOT, limit = 20, viewer = viewer)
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
