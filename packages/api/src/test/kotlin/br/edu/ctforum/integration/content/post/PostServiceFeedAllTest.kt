package br.edu.ctforum.integration.content.post

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.post.internal.FeedPeriod
import br.edu.ctforum.content.post.internal.FeedSort
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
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
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `PostService.feed` without a category (web-feed-post criteria 1-3). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostServiceFeedAllTest {
    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val reader by lazy { content.user() }

    private fun all(
        sort: FeedSort = FeedSort.NEW,
        period: String = "all",
        cursor: String? = null,
        limit: Int = 50,
    ) = posts.feed(null, reader, sort, FeedPeriod.parse(period), cursor, limit)

    @Test
    fun `criterion 1 - without a category the feed has the posts of every category, newest first`() {
        val first = content.category()
        val second = content.category()
        val a = content.publish(first, "A")
        val b = content.publish(second, "B")
        val c = content.publish(first, "C")
        val seen = all().items.map { it.id }
        assertEquals(listOf(c, b, a), seen.filter { it in setOf(a, b, c) })
    }

    @Test
    fun `criterion 1 - deleted and removed posts are absent and the cursor pages through the rest`() {
        val category = content.category()
        val author = content.user()
        val keep = content.publish(category, "Fica")
        val deleted = content.publish(category, "Apagado", author = author)
        val removed = content.publish(category, "Removido")
        posts.delete(deleted, author)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        val seen = all().items.map { it.id }
        assertTrue(keep in seen)
        assertTrue(deleted !in seen && removed !in seen)

        val one = all(limit = 1)
        val next = all(cursor = one.nextCursor, limit = 1)
        assertTrue(one.items.single().id != next.items.single().id)
    }

    @Test
    fun `criterion 1 - top and hot also run without a category and 51 as limit is refused`() {
        val category = content.category()
        content.publish(category, "Um")
        assertTrue(all(FeedSort.TOP).items.isNotEmpty())
        assertTrue(all(FeedSort.HOT).items.isNotEmpty())
        assertRefused(400, "validation_failed") { all(limit = 51) }
        assertRefused(400, "invalid_cursor") { all(cursor = "not-a-cursor") }
    }

    private fun every(
        sort: FeedSort,
        period: String = "all",
    ): List<UUID> {
        val ids = mutableListOf<UUID>()
        var cursor: String? = null
        do {
            val page = all(sort, period, cursor, limit = 3)
            ids += page.items.map { it.id }
            cursor = page.nextCursor
        } while (cursor != null)
        return ids
    }

    @Test
    fun `criteria 5 and 6 - top without a category pages by score then newest first and day keeps 24 hours`() {
        val first = content.category()
        val second = content.category()
        val high = content.publish(first, "alto")
        val tieOld = content.publish(second, "empate velho")
        val tieNew = content.publish(first, "empate novo")
        val zero = content.publish(second, "zero")
        val negative = content.publish(first, "negativo")
        val old = content.publish(second, "velho")
        jdbc.update("UPDATE post SET score = 9 WHERE id = ?", high)
        jdbc.update("UPDATE post SET score = 5 WHERE id IN (?, ?)", tieOld, tieNew)
        jdbc.update("UPDATE post SET score = -2 WHERE id = ?", negative)
        jdbc.update("UPDATE post SET score = 7, created_at = now() - interval '2 days' WHERE id = ?", old)
        val mine = setOf(high, tieOld, tieNew, zero, negative, old)

        assertEquals(listOf(high, old, tieNew, tieOld, zero, negative), every(FeedSort.TOP).filter { it in mine })
        assertEquals(listOf(high, tieNew, tieOld, zero, negative), every(FeedSort.TOP, "day").filter { it in mine })
    }

    @Test
    fun `criteria 9 and 10 - hot without a category pages by hot_rank then newest first`() {
        val first = content.category()
        val second = content.category()
        val low = content.publish(first, "baixo")
        val tieOld = content.publish(second, "empate velho")
        val tieNew = content.publish(first, "empate novo")
        val high = content.publish(second, "alto")
        // hot_rank is generated from score and created_at (AD-045): the same score, so the age orders them.
        jdbc.update("UPDATE post SET created_at = TIMESTAMPTZ '2026-06-01 00:00:00+00' WHERE id = ?", high)
        jdbc.update("UPDATE post SET created_at = TIMESTAMPTZ '2026-03-01 00:00:00+00' WHERE id IN (?, ?)", tieOld, tieNew)
        jdbc.update("UPDATE post SET created_at = TIMESTAMPTZ '2026-02-01 00:00:00+00' WHERE id = ?", low)
        val mine = setOf(low, tieOld, tieNew, high)

        assertEquals(listOf(high, tieNew, tieOld, low), every(FeedSort.HOT).filter { it in mine })
    }

    @Test
    fun `criterion 2 - with a category the answer is that of the category feed and an unknown one is category_not_found`() {
        val category = content.category()
        val other = content.category()
        val mine = content.publish(category, "Daqui")
        content.publish(other, "De outra")
        val onlyMine = posts.feed(category, reader, FeedSort.NEW, FeedPeriod.WEEK, null, 20).items.map { it.id }
        assertEquals(listOf(mine), onlyMine)
        assertRefused(404, "category_not_found") { posts.feed(UUID.randomUUID(), reader, FeedSort.NEW, FeedPeriod.WEEK, null, 20) }
    }

    @Test
    fun `criterion 3 - each item carries the comment count in any state, the file count and a preview without the title`() {
        val category = content.category()
        val author = content.user()
        val body = "**negrito** " + "x".repeat(300)
        val post = content.publish(category, "Título", body, author)
        val withNothing = content.publish(category, "Sem nada", "", author)
        repeat(2) { comments.create(post, content.user(), "oi $it", null, isStaff = false) }
        val removed = comments.create(post, content.user(), "ruim", null, isStaff = false)
        comments.removeByModerator(removed.id)
        repeat(2) { n ->
            jdbc.update(
                """
                INSERT INTO attachment (id, owner_sub, post_id, position, storage_key, file_name, content_type, size, status, created_at, upload_expires_at)
                VALUES (?, ?, ?, ?, ?, 'a.pdf', 'application/pdf', 10, 'LINKED', ?, ?)
                """,
                UUID.randomUUID(),
                author,
                post,
                n,
                "k-${UUID.randomUUID()}",
                java.sql.Timestamp.from(Instant.now()),
                java.sql.Timestamp.from(Instant.now()),
            )
        }
        val items = all().items.associateBy { it.id }
        val summary = requireNotNull(items[post])
        assertEquals(3, summary.commentCount)
        assertEquals(2, summary.attachmentCount)
        assertEquals(200, summary.preview.length)
        assertTrue(summary.preview.startsWith("negrito x"))
        assertTrue("*" !in summary.preview && "Título" !in summary.preview)
        val empty = requireNotNull(items[withNothing])
        assertEquals(0, empty.commentCount)
        assertEquals(0, empty.attachmentCount)
        assertEquals("", empty.preview)
    }

    @Test
    fun `criterion 3 - counts, authors and votes cost four statements however long the page`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        val category = content.category()
        content.publish(category, "Primeiro")
        reader // its profile is made before the statements are counted
        stats.clear()
        posts.feed(category, reader, FeedSort.NEW, FeedPeriod.ALL, null, 1)
        val onePost = stats.prepareStatementCount
        repeat(19) { content.publish(category, "Outro $it") }
        stats.clear()
        posts.feed(category, reader, FeedSort.NEW, FeedPeriod.ALL, null, 20)
        // posts + authors + votes + comment counts + file counts, plus the category check
        assertEquals(onePost, stats.prepareStatementCount)
        stats.clear()
        posts.feed(null, reader, FeedSort.NEW, FeedPeriod.ALL, null, 20)
        assertEquals(onePost - 1, stats.prepareStatementCount)
    }
}
