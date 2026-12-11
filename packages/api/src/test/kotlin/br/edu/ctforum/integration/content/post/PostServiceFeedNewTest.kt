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
import kotlin.test.assertTrue

/** `PostService.feed` with sort `new` (criteria 18-23). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostServiceFeedNewTest {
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

    private fun publish(
        title: String,
        author: UUID = content.user(),
        category: UUID = categoryId,
    ) = content.publish(category, title = title, author = author)

    private fun newest(
        cursor: String? = null,
        limit: Int = 20,
    ) = feed(FeedSort.NEW, cursor = cursor, limit = limit)

    @Test
    fun `criterion 18 - a category without posts gives empty items and a null cursor`() {
        val page = newest()
        assertEquals(emptyList(), page.items)
        assertNull(page.nextCursor)
    }

    @Test
    fun `criterion 18 - an unknown category is category_not_found`() {
        assertRefused(404, "category_not_found") { posts.feed(UUID.randomUUID(), reader, FeedSort.NEW, FeedPeriod.WEEK, null, 20) }
    }

    @Test
    fun `criterion 18 - the feed shows only the posts of its own category`() {
        val mine = publish("Daqui")
        publish("De lá", category = content.category())
        assertEquals(listOf(mine), newest().ids())
    }

    @Test
    fun `criterion 19 - the service refuses a limit outside 1 to 50 and an unknown period`() {
        for (bad in listOf(0, 51, -1)) assertRefused(400, "validation_failed") { newest(limit = bad) }
        for (bad in listOf("year", "ALL", "")) assertRefused(400, "validation_failed") { feed(FeedSort.NEW, period = bad) }
    }

    @Test
    fun `criterion 20 - 45 posts with limit 20 give pages of 20, 20 and 5 and a post created between pages does not repeat`() {
        val ids = List(45) { publish("Post $it") }
        val expected = ids.reversed()

        val first = newest(limit = 20)
        assertEquals(expected.subList(0, 20), first.ids())

        val intruder = publish("Chegou no meio")

        val second = newest(cursor = first.nextCursor, limit = 20)
        assertEquals(expected.subList(20, 40), second.ids())
        assertTrue(intruder !in second.ids())

        val third = newest(cursor = second.nextCursor, limit = 20)
        assertEquals(expected.subList(40, 45), third.ids())
        assertNull(third.nextCursor)

        // a fresh read from the start sees the intruder first
        assertEquals(intruder, newest(limit = 1).ids().single())
    }

    @Test
    fun `criterion 20 - a list that fits exactly in one page has no next cursor`() {
        repeat(20) { publish("Post $it") }
        val page = newest(limit = 20)
        assertEquals(20, page.items.size)
        assertNull(page.nextCursor)
    }

    @Test
    fun `criterion 20 - a deletion between pages does not make the next page repeat or skip`() {
        val ids = List(6) { publish("Post $it") }.reversed()
        val first = newest(limit = 3)
        assertEquals(ids.subList(0, 3), first.ids())
        val author = content.user()
        posts.delete(publish("Efêmero", author = author), author)
        assertEquals(ids.subList(3, 6), newest(cursor = first.nextCursor, limit = 3).ids())
    }

    @Test
    fun `criterion 20 - a tampered cursor is 400 invalid_cursor`() {
        publish("Um post")
        val url = { value: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray()) }
        val real = newest(limit = 1)
        val genuine = url("new:${UUID.randomUUID()}")
        for (bad in listOf(
            "abc!!",
            "%%%",
            "not-a-cursor",
            "",
            url("garbage"),
            url(UUID.randomUUID().toString()),
            url("top:3:${UUID.randomUUID()}"),
            url("new:3:${UUID.randomUUID()}"),
            url("score:${UUID.randomUUID()}"),
            url(UUID.randomUUID().toString().uppercase() + "x"),
            genuine.dropLast(3) + "!!!",
        )) {
            assertRefused(400, "invalid_cursor") { newest(cursor = bad) }
        }
        newest(cursor = genuine)
        assertEquals(1, real.items.size)
    }

    @Test
    fun `criterion 22 - deleted and removed posts are left out of the feed and do not shrink a page`() {
        val author = content.user()
        val keep1 = publish("Fica 1")
        val deleted = publish("Apagado", author = author)
        val removed = publish("Removido")
        val keep2 = publish("Fica 2")
        posts.delete(deleted, author)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)

        assertEquals(listOf(keep2, keep1), newest().ids())
        val first = newest(limit = 1)
        assertEquals(listOf(keep2), first.ids())
        assertEquals(listOf(keep1), newest(cursor = first.nextCursor, limit = 1).ids())
    }

    @Test
    fun `criterion 23 - each item carries the nickname of its author and the myVote of whoever reads`() {
        val byAna = publish("Da Ana", author = content.user("ana_feed"))
        val byBia = publish("Da Bia", author = content.user("bia_feed"))
        votes.vote(byAna, reader, 1, isStaff = false)
        votes.vote(byBia, reader, -1, isStaff = false)

        val mine = newest().items
        assertEquals(listOf("Da Bia", "Da Ana"), mine.map { it.title })
        assertEquals(listOf("bia_feed", "ana_feed"), mine.map { it.author?.nickname })
        assertEquals(listOf(-1, 1), mine.map { it.myVote })
        assertEquals(listOf(-1, 1), mine.map { it.score })
        val others = feed(FeedSort.NEW, viewer = content.user()).items
        assertEquals(listOf(0, 0), others.map { it.myVote })
        assertEquals(1, others[1].score)
    }

    @Test
    fun `criterion 23 - a page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        content.publish(categoryId, title = "Primeiro")
        val viewer = reader
        stats.clear()
        feed(FeedSort.NEW, limit = 1, viewer = viewer)
        val onePost = stats.prepareStatementCount

        repeat(19) { content.publish(categoryId, title = "Autor distinto $it") }
        stats.clear()
        val page = feed(FeedSort.NEW, limit = 20, viewer = viewer)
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
