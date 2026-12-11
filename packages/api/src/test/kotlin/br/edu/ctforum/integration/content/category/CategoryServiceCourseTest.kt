package br.edu.ctforum.integration.content.category

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.FeedPeriod
import br.edu.ctforum.content.post.internal.FeedSort
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.content.post.internal.PostVoteService
import br.edu.ctforum.course.internal.CourseServiceImpl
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
import java.util.UUID
import kotlin.test.assertEquals

/** `CategoryService`: the course restriction (criteria 25-32). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CategoryServiceCourseTest {
    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }

    @Autowired
    lateinit var courses: CourseServiceImpl

    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var postVotes: PostVoteService

    @Autowired
    lateinit var commentVotes: CommentVoteService

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(12)

    private fun course() = courses.create(unique("Curso")).id

    private fun category(vararg allowed: UUID): UUID {
        val id = UUID.randomUUID().toString().replace("-", "")
        return categories.create("cc$id", "cc${id.take(20)}", "", allowed.toList()).id
    }

    private fun allowedOf(categoryId: UUID) = categories.list().first { it.id == categoryId }.allowedCourseIds

    /** A user whose profile holds [courseId] (or no course). */
    private fun student(courseId: UUID?): UUID = content.user().also { if (courseId != null) profiles.updateMe(it, null, courseId) }

    private fun newPost(
        categoryId: UUID,
        author: UUID,
    ) = posts.create(categoryId, author, "Um título", "corpo", isStaff = false).id

    private fun newComment(
        postId: UUID,
        author: UUID,
    ) = comments.create(postId, author, "texto", null, isStaff = false).id

    @Test
    fun `criterion 25 - create and edit store the list, replace it, empty opens it and absent keeps it`() {
        val ads = course()
        val law = course()
        val id = category(ads, law)
        assertEquals(listOf(ads, law).sorted(), allowedOf(id))

        assertEquals(listOf(law), categories.update(id, null, null, listOf(law)).allowedCourseIds)
        assertEquals(listOf(law), allowedOf(id))

        categories.update(id, null, "só texto", null)
        assertEquals(listOf(law), allowedOf(id))

        assertEquals(emptyList(), categories.update(id, null, null, emptyList()).allowedCourseIds)
        assertEquals(emptyList(), allowedOf(id))
        assertEquals(emptyList(), allowedOf(category()))
    }

    @Test
    fun `criterion 26 - an unknown course is 404 and nothing is written`() {
        val ads = course()
        val id = category(ads)
        assertRefused(404, "course_not_found") { categories.update(id, null, "nova", listOf(course(), UUID.randomUUID())) }
        assertEquals(listOf(ads), allowedOf(id))
        assertEquals("", jdbc.queryForObject("SELECT description FROM category WHERE id = ?", String::class.java, id))

        val before = jdbc.queryForObject("SELECT count(*) FROM category", Int::class.java)
        assertRefused(404, "course_not_found") { category(UUID.randomUUID()) }
        assertEquals(before, jdbc.queryForObject("SELECT count(*) FROM category", Int::class.java))
    }

    @Test
    fun `criterion 27 - a student of an allowed course posts, comments and votes`() {
        val ads = course()
        val id = category(ads, course())
        val user = student(ads)
        val post = newPost(id, user)
        val comment = newComment(post, user)
        postVotes.vote(post, user, 1, isStaff = false)
        commentVotes.vote(comment, user, 1, isStaff = false)
    }

    @Test
    fun `criterion 28 - another course or none is 403 course_not_allowed on post, comment and both votes, and nothing is stored`() {
        val ads = course()
        val id = category(ads)
        val insider = student(ads)
        val post = newPost(id, insider)
        val comment = newComment(post, insider)
        val postCount = jdbc.queryForObject("SELECT count(*) FROM post", Int::class.java)
        val commentCount = jdbc.queryForObject("SELECT count(*) FROM comment", Int::class.java)

        for (outsider in listOf(student(course()), student(null))) {
            assertRefused(403, "course_not_allowed") { newPost(id, outsider) }
            assertRefused(403, "course_not_allowed") { newComment(post, outsider) }
            assertRefused(403, "course_not_allowed") { postVotes.vote(post, outsider, 1, isStaff = false) }
            assertRefused(403, "course_not_allowed") { commentVotes.vote(comment, outsider, 1, isStaff = false) }
        }
        assertEquals(postCount, jdbc.queryForObject("SELECT count(*) FROM post", Int::class.java))
        assertEquals(commentCount, jdbc.queryForObject("SELECT count(*) FROM comment", Int::class.java))
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM post_vote WHERE post_id = ?", Int::class.java, post))
        assertEquals(0, jdbc.queryForObject("SELECT score FROM post WHERE id = ?", Int::class.java, post))

        newPost(category(), student(null))
    }

    @Test
    fun `criterion 30 and 31 - the author edits and deletes after changing course and everyone reads`() {
        val ads = course()
        val id = category(ads)
        val user = student(ads)
        val post = newPost(id, user)
        val comment = newComment(post, user)
        val gone = newComment(post, user)
        profiles.updateMe(user, null, course())

        posts.edit(post, user, "Editado", null)
        comments.edit(comment, user, "editado")
        comments.delete(gone, user)

        val reader = student(null)
        assertEquals(1, posts.feed(id, reader, FeedSort.NEW, FeedPeriod.WEEK, null, 20).items.size)
        posts.get(post, reader)
        comments.list(post, reader, null, null)
        assertEquals(1, posts.search("Editado", id, null, null).items.size)
        posts.delete(post, user)
    }

    @Test
    fun `criterion 32 - listing categories costs the same statements for 1 and for 6 restricted categories`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        category(course())
        stats.clear()
        categories.list()
        val few = stats.prepareStatementCount
        repeat(5) { category(course(), course()) }
        stats.clear()
        categories.list()
        assertEquals(few, stats.prepareStatementCount)
        assertEquals(2, few)
    }

    @Test
    fun `criterion 32 - writing in a restricted category reads the course with one profile lookup`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        val ads = course()
        val few = category(ads)
        val many = category(ads, course(), course(), course(), course())
        val user = student(ads)
        newPost(few, user)
        stats.clear()
        newPost(few, user)
        val one = stats.prepareStatementCount
        stats.clear()
        newPost(many, user)
        assertEquals(one, stats.prepareStatementCount)
    }
}
