package br.edu.ctforum.integration.content.post

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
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
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** `PostService`: reading, editing and deleting posts (criteria 10-17). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostServiceTest {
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

    @Test
    fun `criterion 10 - ids of posts follow creation order, which the cursor of the feed relies on`() {
        val author = content.user()
        val ids = List(3) { content.publish(categoryId, author = author) }
        assertEquals(ids.sorted(), ids)
    }

    @Test
    fun `criterion 12 - an unknown category is 404 category_not_found`() {
        assertRefused(404, "category_not_found") { content.publish(UUID.randomUUID(), title = "Órfão") }
    }

    @Test
    fun `criterion 13 - an unknown id is post_not_found`() {
        assertRefused(404, "post_not_found") { posts.get(UUID.randomUUID(), content.user()) }
    }

    @Test
    fun `criterion 14 - the author edits title and body and editedAt is filled`() {
        val author = content.user()
        val id = content.publish(categoryId, title = "Original", body = "corpo original", author = author)
        val edited = posts.edit(id, author, "Novo título", "novo corpo")
        assertEquals("Novo título", edited.title)
        assertEquals("novo corpo", edited.body)
        assertNotNull(edited.editedAt)
        // a field left out stays as it was
        val titleOnly = posts.edit(id, author, "Só título", null)
        assertEquals("Só título", titleOnly.title)
        assertEquals("novo corpo", titleOnly.body)
        val emptied = posts.edit(id, author, null, "")
        assertEquals("Só título", emptied.title)
        assertEquals("", emptied.body)
        assertEquals("Só título", posts.get(id, author).title)
    }

    @Test
    fun `criterion 14 - a failed edit leaves editedAt empty`() {
        val author = content.user()
        val id = content.publish(categoryId, author = author)
        assertRefused(400, "validation_failed") { posts.edit(id, author, null, null) }
        assertNull(posts.get(id, author).editedAt)
    }

    @Test
    fun `criterion 14 - editing an unknown post is 404 post_not_found`() {
        assertRefused(404, "post_not_found") { posts.edit(UUID.randomUUID(), content.user(), "abc", null) }
    }

    @Test
    fun `criterion 15 - someone who is not the author gets not_author on edit and delete`() {
        val id = content.publish(categoryId, title = "Meu post")
        val other = content.user()
        assertRefused(403, "not_author") { posts.edit(id, other, "Sequestrado", null) }
        assertRefused(403, "not_author") { posts.delete(id, other) }
        val kept = posts.get(id, other)
        assertEquals("Meu post", kept.title)
        assertEquals(ContentStatus.ACTIVE, kept.status)
    }

    @Test
    fun `criterion 16 - delete answers 204 and the post becomes a placeholder`() {
        val author = content.user()
        val id = content.publish(categoryId, title = "Vai sumir", body = "segredo", author = author)
        posts.delete(id, author)
        val gone = posts.get(id, content.user())
        assertEquals(ContentStatus.DELETED_BY_AUTHOR, gone.status)
        assertNull(gone.title)
        assertNull(gone.body)
        assertNull(gone.author)
        assertEquals(id, gone.id)
        assertEquals(categoryId, gone.categoryId)
    }

    @Test
    fun `criterion 17 - editing or deleting a deleted or removed post is 409 content_removed`() {
        val author = content.user()
        val deleted = content.publish(categoryId, author = author)
        posts.delete(deleted, author)
        val removed = content.publish(categoryId, author = author)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        for (id in listOf(deleted, removed)) {
            assertRefused(409, "content_removed") { posts.edit(id, author, "Ressuscitado", null) }
            assertRefused(409, "content_removed") { posts.delete(id, author) }
        }
        val placeholder = posts.get(removed, author)
        assertEquals(ContentStatus.REMOVED_BY_MODERATOR, placeholder.status)
        assertNull(placeholder.title)
        assertNull(placeholder.author)
    }

    @Test
    fun `criterion 17 - deleting twice keeps the first state and does not touch editedAt`() {
        val author = content.user()
        val id = content.publish(categoryId, author = author)
        posts.delete(id, author)
        val before = jdbc.queryForObject("SELECT status FROM post WHERE id = ?", String::class.java, id)
        assertRefused(409, "content_removed") { posts.delete(id, author) }
        assertEquals(before, jdbc.queryForObject("SELECT status FROM post WHERE id = ?", String::class.java, id))
        assertNull(jdbc.queryForObject("SELECT edited_at FROM post WHERE id = ?", java.sql.Timestamp::class.java, id))
        assertNotEquals("ACTIVE", before)
    }

    private fun age(
        table: String,
        id: UUID,
        minutes: Int,
        seconds: Double = 0.0,
    ) = jdbc.update("UPDATE $table SET created_at = now() - make_interval(mins => ?, secs => ?) WHERE id = ?", minutes, seconds, id)

    @Test
    fun `criterion 1 - a post edited inside the window is accepted`() {
        val author = content.user()
        val id = content.publish(categoryId, author = author)
        age("post", id, 14, 50.0)
        posts.edit(id, author, "Novo título", null)
    }

    @Test
    fun `criterion 2 - a post edited after the window is 422 and unchanged, and an earlier edit does not extend it`() {
        val author = content.user()
        val id = content.publish(categoryId, author = author)
        posts.edit(id, author, "Novo título", null)
        age("post", id, 16)
        assertRefused(422, "edit_window_closed") { posts.edit(id, author, "Outro título", null) }
        assertEquals("Novo título", jdbc.queryForObject("SELECT title FROM post WHERE id = ?", String::class.java, id))
        jdbc.update("UPDATE post SET title = 'Um título' WHERE id = ?", id)
        assertRefused(422, "edit_window_closed") { posts.edit(id, author, "Novo título", null) }
        assertEquals("Um título", jdbc.queryForObject("SELECT title FROM post WHERE id = ?", String::class.java, id))
    }

    @Test
    fun `criterion 4 - deleting a two day old post is allowed`() {
        val author = content.user()
        val id = content.publish(categoryId, author = author)
        age("post", id, 2 * 24 * 60)
        posts.delete(id, author)
    }

    @Test
    fun `criterion 5 - not_author and content_removed come before the window`() {
        val author = content.user()
        val id = content.publish(categoryId, author = author)
        age("post", id, 24 * 60)
        assertRefused(403, "not_author") { posts.edit(id, content.user(), "Novo título", null) }
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", id)
        assertRefused(409, "content_removed") { posts.edit(id, author, "Novo título", null) }
    }
}
