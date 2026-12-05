package br.edu.ctforum.integration.content.post

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.DomainEvent
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Markdown bodies refused or rewritten when a post is written (plan markdown S2 and S3). */
@IntegrationTest
@RecordApplicationEvents
@Import(TestJwtConfig::class)
class PostServiceMarkdownTest {
    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var published: ApplicationEvents

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private fun events(): Long = published.stream(DomainEvent::class.java).count()

    private fun rows(
        table: String,
        author: UUID,
    ) = jdbc.queryForObject("SELECT count(*) FROM $table WHERE author_sub = ?", Int::class.java, author)

    private fun bodyOf(
        table: String,
        id: UUID,
    ): String? = jdbc.queryForObject("SELECT body FROM $table WHERE id = ?", String::class.java, id)

    private fun age(
        table: String,
        id: UUID,
    ) = jdbc.update("UPDATE $table SET created_at = now() - INTERVAL '16 minutes' WHERE id = ?", id)

    private val refusedBodies = listOf("<b>a</b>", "![a](https://x/y.png)")

    private fun publish(
        author: UUID,
        body: String = "corpo",
    ) = content.publish(categoryId, body = body, author = author)

    @Test
    fun `criterion 7 - HTML is refused on create and edit of a post, nothing is stored or published`() {
        val author = content.user()
        val id = publish(author, "antes")
        val stored = rows("post", author)
        val sent = events()

        assertRefused(400, "html_not_allowed") { publish(author, "<script>x()</script>") }
        assertRefused(400, "html_not_allowed") { posts.edit(id, author, "Outro título", "<b>a</b>") }

        assertEquals(stored, rows("post", author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("post", id))
        val kept = posts.get(id, author)
        assertEquals("Um título", kept.title)
        assertNull(kept.editedAt)
    }

    @Test
    fun `criterion 8 - HTML in code is stored as sent in a post`() {
        val body = "`List<String>`\n\n```\n<script>x()</script>\n```"
        assertEquals(body, bodyOf("post", publish(content.user(), body)))
    }

    @Test
    fun `criterion 10 - authorship, state and window of a post are answered before the HTML`() {
        val author = content.user()
        val other = content.user()
        val id = publish(author)
        for (body in refusedBodies) assertRefused(403, "not_author") { posts.edit(id, other, null, body) }
        age("post", id)
        for (body in refusedBodies) assertRefused(422, "edit_window_closed") { posts.edit(id, author, null, body) }
        posts.delete(id, author)
        for (body in refusedBodies) assertRefused(409, "content_removed") { posts.edit(id, author, null, body) }
    }

    @Test
    fun `criterion 11 - the title of an old post with HTML or an image is edited alone`() {
        val author = content.user()
        val id = publish(author)
        val old = "<b>antigo</b> ![a](https://x/y.png)"
        jdbc.update("UPDATE post SET body = ? WHERE id = ?", old, id)

        val edited = posts.edit(id, author, "Título novo", null)
        assertEquals("Título novo", edited.title)
        assertEquals(old, edited.body)
    }

    @Test
    fun `criterion 12 - an image is refused in a post, nothing is stored or published`() {
        val author = content.user()
        val id = publish(author, "antes")
        val stored = rows("post", author)
        val sent = events()

        assertRefused(400, "image_not_allowed") { publish(author, "![a](https://x/y.png)") }
        assertRefused(400, "image_not_allowed") { posts.edit(id, author, null, "![a](y.png)") }

        assertEquals(stored, rows("post", author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("post", id))
    }

    @Test
    fun `criteria 13 and 16 - the response and the row of a post have the body without the address`() {
        val author = content.user()
        val stored = "veja aqui e [ali](https://x)"
        val created = posts.create(categoryId, author, "Um título", "veja [aqui](javascript:y()) e [ali](https://x)", isStaff = false)
        assertEquals(stored, created.body)
        assertEquals(stored, bodyOf("post", created.id))
        assertEquals("javascript:y()", posts.edit(created.id, author, null, "<javascript:y()>").body)
        assertEquals("javascript:y()", bodyOf("post", created.id))
    }

    @Test
    fun `criterion 18 - a post may be left empty`() {
        assertEquals("", bodyOf("post", publish(content.user(), "[](javascript:y())")))
    }

    @Test
    fun `a table with too many cells is 400 for a post`() {
        val huge = "|".repeat(816) + "\n" + "-|".repeat(815) + "\n" + "x\n".repeat(1226) + "x"
        assertRefused(400, "validation_failed") { publish(content.user(), huge) }
    }

    @Test
    fun `criterion 26 - a bare address of another scheme is refused in a post, nothing is stored or published`() {
        val author = content.user()
        val id = publish(author, "antes")
        val stored = rows("post", author)
        val sent = events()

        assertRefused(400, "link_not_allowed") { publish(author, "ftp://x/y") }
        assertRefused(400, "link_not_allowed") { posts.edit(id, author, null, "ftp://x/y") }

        assertEquals(stored, rows("post", author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("post", id))
    }
}
