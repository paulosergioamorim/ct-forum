package br.edu.ctforum.integration.content.markdown

import br.edu.ctforum.shared.DomainEvent
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import org.springframework.test.web.servlet.get
import java.util.UUID
import kotlin.test.assertEquals

/** Plan markdown S2 over HTTP, criteria 7, 8, 10 and 11; the reading cases are in `MarkdownAcceptTest`. */
@IntegrationTest
@RecordApplicationEvents
@Import(TestJwtConfig::class)
class MarkdownWriteTest : NotificationFixture() {
    @Autowired
    lateinit var published: ApplicationEvents

    private fun events(): Long = published.stream(DomainEvent::class.java).count()

    private fun rows(author: TestUser): Int =
        count("SELECT count(*) FROM post WHERE author_sub = ?", author.sub) +
            count("SELECT count(*) FROM comment WHERE author_sub = ?", author.sub)

    private fun bodyOf(
        table: String,
        id: String,
    ): String? = jdbc.queryForObject("SELECT body FROM $table WHERE id = ?", String::class.java, UUID.fromString(id))

    @Test
    fun `criterion 7 - HTML is refused on create and edit, nothing is stored or published`() {
        val author = user()
        val postId = publish(author, "antes")
        val commentId = comment(postId, author, "antes")
        val stored = rows(author)
        val sent = events()

        postRequest(author, "<script>x()</script>").isProblem(400, "html_not_allowed")
        commentRequest(postId, author, "List<String>").isProblem(400, "html_not_allowed")
        editRequest("posts", postId, author, "title" to "Outro título", "body" to "<b>a</b>").isProblem(400, "html_not_allowed")
        editRequest("comments", commentId, author, "body" to "<br/>").isProblem(400, "html_not_allowed")

        assertEquals(stored, rows(author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("post", postId))
        assertEquals("antes", bodyOf("comment", commentId))
        mvc.get("/api/v1/posts/$postId") { header("Authorization", author.auth) }.andExpect {
            jsonPath("$.title") { value("Um título") }
            jsonPath("$.editedAt") { value(null) }
        }
    }

    @Test
    fun `criterion 8 - HTML in code is stored as sent`() {
        val author = user()
        val body = "`List<String>`\n\n```\n<script>x()</script>\n```"
        val postId = publish(author, body)

        assertEquals(body, bodyOf("post", postId))
        assertEquals(body, bodyOf("comment", comment(postId, author, body)))
    }

    @Test
    fun `criterion 10 - authorship, state and window are answered before the HTML`() {
        val author = user()
        val other = user()
        val postId = publish(author)
        val commentId = comment(postId, author)
        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            for (body in listOf("<b>a</b>", "![a](https://x/y.png)")) {
                editRequest(target, id, other, "body" to body).isProblem(403, "not_author")
            }
        }

        jdbc.update("UPDATE post SET created_at = now() - INTERVAL '16 minutes' WHERE id = ?", UUID.fromString(postId))
        jdbc.update("UPDATE comment SET created_at = now() - INTERVAL '16 minutes' WHERE id = ?", UUID.fromString(commentId))
        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            for (body in listOf("<b>a</b>", "![a](https://x/y.png)")) {
                editRequest(target, id, author, "body" to body).isProblem(422, "edit_window_closed")
            }
        }

        delete("comments", commentId, author)
        delete("posts", postId, author)
        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            for (body in listOf("<b>a</b>", "![a](https://x/y.png)")) {
                editRequest(target, id, author, "body" to body).isProblem(409, "content_removed")
            }
        }
    }

    @Test
    fun `criterion 11 - the title of an old post with HTML or an image is edited alone`() {
        val author = user()
        val postId = publish(author)
        val old = "<b>antigo</b> ![a](https://x/y.png)"
        jdbc.update("UPDATE post SET body = ? WHERE id = ?", old, UUID.fromString(postId))

        editRequest("posts", postId, author, "title" to "Título novo").andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Título novo") }
            jsonPath("$.body") { value(old) }
        }
    }

    @Test
    fun `criterion 12 - an image is refused, nothing is stored or published`() {
        val author = user()
        val postId = publish(author, "antes")
        val commentId = comment(postId, author, "antes")
        val stored = rows(author)
        val sent = events()

        postRequest(author, "![a](https://x/y.png)").isProblem(400, "image_not_allowed")
        commentRequest(postId, author, "![a][r]\n\n[r]: /y.png").isProblem(400, "image_not_allowed")
        editRequest("posts", postId, author, "body" to "![a](y.png)").isProblem(400, "image_not_allowed")
        editRequest("comments", commentId, author, "body" to "![a](y.png)").isProblem(400, "image_not_allowed")

        assertEquals(stored, rows(author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("post", postId))
        assertEquals("antes", bodyOf("comment", commentId))
    }

    @Test
    fun `criteria 13 and 16 - the response and the row have the body without the address`() {
        val author = user()
        val sentBody = "veja [aqui](javascript:y()) e [ali](https://x)"
        val storedBody = "veja aqui e [ali](https://x)"
        val postId =
            postRequest(author, sentBody)
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.body") { value(storedBody) }
                }.body()["id"]
                .asString()
        val commentId =
            commentRequest(postId, author, sentBody)
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.body") { value(storedBody) }
                }.body()["id"]
                .asString()
        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            assertEquals(storedBody, bodyOf(target.dropLast(1), id))
            editRequest(target, id, author, "body" to "<javascript:y()>").andExpect {
                status { isOk() }
                jsonPath("$.body") { value("javascript:y()") }
            }
            assertEquals("javascript:y()", bodyOf(target.dropLast(1), id))
        }
    }

    @Test
    fun `criterion 18 - a comment left empty is 400, a post may be left empty`() {
        val author = user()
        val postId = publish(author)
        val commentId = comment(postId, author, "antes")
        val stored = rows(author)
        val sent = events()

        commentRequest(postId, author, "[](javascript:y())").isProblem(400, "validation_failed")
        editRequest("comments", commentId, author, "body" to "[r]: javascript:y").isProblem(400, "validation_failed")

        assertEquals(stored, rows(author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("comment", commentId))
        assertEquals("", bodyOf("post", publish(author, "[](javascript:y())")))
    }

    @Test
    fun `a table with too many cells is 400, and one already stored does not break the notifications`() {
        val huge = "|".repeat(816) + "\n" + "-|".repeat(815) + "\n" + "x\n".repeat(1226) + "x"
        val mentioned = user()
        val author = user()
        val postId = publish(author)
        val commentId = comment(postId, author, "@${mentioned.nickname}")

        postRequest(author, huge).isProblem(400, "validation_failed")
        commentRequest(postId, author, huge).isProblem(400, "validation_failed")
        editRequest("comments", commentId, author, "body" to huge).isProblem(400, "validation_failed")

        settle()
        jdbc.update("UPDATE comment SET body = ? WHERE id = ?", huge, UUID.fromString(commentId))
        assertEquals(1, inbox(mentioned).size)
    }

    @Test
    fun `criterion 26 - a bare address of another scheme is 400, nothing is stored or published`() {
        val author = user()
        val postId = publish(author, "antes")
        val commentId = comment(postId, author, "antes")
        val stored = rows(author)
        val sent = events()

        postRequest(author, "ftp://x/y").isProblem(400, "link_not_allowed")
        commentRequest(postId, author, "<javascript://x%0Aalert(1)>").isProblem(400, "link_not_allowed")
        editRequest("posts", postId, author, "body" to "ftp://x/y").isProblem(400, "link_not_allowed")
        editRequest("comments", commentId, author, "body" to "ftp://x/y").isProblem(400, "link_not_allowed")

        assertEquals(stored, rows(author))
        assertEquals(sent, events())
        assertEquals("antes", bodyOf("post", postId))
        assertEquals("antes", bodyOf("comment", commentId))
    }
}
