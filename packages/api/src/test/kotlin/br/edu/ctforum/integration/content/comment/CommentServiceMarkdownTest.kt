package br.edu.ctforum.integration.content.comment

import br.edu.ctforum.content.category.core.CategoryService
import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.profile.core.ProfileService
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

/** Markdown bodies refused or rewritten when a comment is written (plan markdown S2 and S3). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentServiceMarkdownTest {
    @Autowired
    lateinit var posts: PostService

    @Autowired
    lateinit var comments: CommentService

    @Autowired
    lateinit var categories: CategoryService

    @Autowired
    lateinit var profiles: ProfileService

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    /** Written into a refused body, so that storing it by mistake would notify someone. */
    private val mention by lazy {
        "@" + jdbc.queryForObject("SELECT nickname FROM user_profile WHERE sub = ?", String::class.java, content.user())
    }

    private fun notificationsBy(author: UUID) =
        jdbc.queryForObject("SELECT count(*) FROM notification WHERE actor_sub = ?", Int::class.java, author)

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

    private val postId by lazy { content.publish(categoryId) }

    private fun comment(
        author: UUID,
        body: String = "texto",
    ) = comments.create(postId, author, body, null, isStaff = false).id

    @Test
    fun `criterion 7 - HTML is refused on create and edit of a comment, nothing is stored and nobody is notified`() {
        val author = content.user()
        val id = comment(author, "antes")
        val stored = rows("comment", author)
        val told = notificationsBy(author)

        assertRefused(400, "html_not_allowed") { comment(author, "$mention\n\nList<String>") }
        assertRefused(400, "html_not_allowed") { comments.edit(id, author, "$mention\n\n<br/>") }

        assertEquals(stored, rows("comment", author))
        assertEquals(told, notificationsBy(author))
        assertEquals("antes", bodyOf("comment", id))
    }

    @Test
    fun `criterion 8 - HTML in code is stored as sent in a comment`() {
        val body = "`List<String>`\n\n```\n<script>x()</script>\n```"
        assertEquals(body, bodyOf("comment", comment(content.user(), body)))
    }

    @Test
    fun `criterion 10 - authorship, state and window of a comment are answered before the HTML`() {
        val author = content.user()
        val other = content.user()
        val id = comment(author)
        for (body in refusedBodies) assertRefused(403, "not_author") { comments.edit(id, other, body) }
        age("comment", id)
        for (body in refusedBodies) assertRefused(422, "edit_window_closed") { comments.edit(id, author, body) }
        comments.delete(id, author)
        for (body in refusedBodies) assertRefused(409, "content_removed") { comments.edit(id, author, body) }
    }

    @Test
    fun `criterion 12 - an image is refused in a comment, nothing is stored and nobody is notified`() {
        val author = content.user()
        val id = comment(author, "antes")
        val stored = rows("comment", author)
        val told = notificationsBy(author)

        assertRefused(400, "image_not_allowed") { comment(author, "$mention\n\n![a][r]\n\n[r]: /y.png") }
        assertRefused(400, "image_not_allowed") { comments.edit(id, author, "$mention\n\n![a](y.png)") }

        assertEquals(stored, rows("comment", author))
        assertEquals(told, notificationsBy(author))
        assertEquals("antes", bodyOf("comment", id))
    }

    @Test
    fun `criteria 13 and 16 - the response and the row of a comment have the body without the address`() {
        val author = content.user()
        val stored = "veja aqui e [ali](https://x)"
        val created = comments.create(postId, author, "veja [aqui](javascript:y()) e [ali](https://x)", null, isStaff = false)
        assertEquals(stored, created.body)
        assertEquals(stored, bodyOf("comment", created.id))
        assertEquals("javascript:y()", comments.edit(created.id, author, "<javascript:y()>").body)
        assertEquals("javascript:y()", bodyOf("comment", created.id))
    }

    @Test
    fun `criterion 18 - a comment left empty is 400`() {
        val author = content.user()
        val id = comment(author, "antes")
        val stored = rows("comment", author)
        val told = notificationsBy(author)

        assertRefused(400, "validation_failed") { comment(author, "[](javascript:y())") }
        assertRefused(400, "validation_failed") { comments.edit(id, author, "[r]: javascript:y") }

        assertEquals(stored, rows("comment", author))
        assertEquals(told, notificationsBy(author))
        assertEquals("antes", bodyOf("comment", id))
    }

    @Test
    fun `criterion 26 - a bare address of another scheme is refused in a comment, nothing is stored and nobody is notified`() {
        val author = content.user()
        val id = comment(author, "antes")
        val stored = rows("comment", author)
        val told = notificationsBy(author)

        assertRefused(400, "link_not_allowed") { comment(author, "$mention\n\n<javascript://x%0Aalert(1)>") }
        assertRefused(400, "link_not_allowed") { comments.edit(id, author, "$mention\n\nftp://x/y") }

        assertEquals(stored, rows("comment", author))
        assertEquals(told, notificationsBy(author))
        assertEquals("antes", bodyOf("comment", id))
    }
}
