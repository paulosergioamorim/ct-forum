package br.edu.ctforum.integration.content.markdown

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.get
import java.util.UUID
import kotlin.test.assertEquals

/** Plan markdown S5, criteria 22, 23 and 25; the migration of existing posts is in `MarkdownSearchMigrationTest`. */
@IntegrationTest
@Import(TestJwtConfig::class)
class MarkdownSearchTest : NotificationFixture() {
    /** Letters only, so the Portuguese stemmer leaves a token no other test uses. */
    private fun token(): String =
        "qz" +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(10)

    private fun search(word: String): List<String> =
        mvc
            .get("/api/v1/posts/search?q=$word&categoryId=$categoryId") { header("Authorization", user().auth) }
            .andExpect { status { isOk() } }
            .body()["items"]
            .iterator()
            .asSequence()
            .map { it["id"].asString() }
            .toList()

    @Test
    fun `criterion 22 - a term only in a link address finds nothing`() {
        val (path, host, reference, title) = List(4) { token() }
        publish(user(), "[aqui](https://x.com/$path) e [ali](https://$host.com \"$title\") [r]\n\n[r]: /$reference")

        for (word in listOf(path, host, reference, title, "$host.com")) assertEquals(emptyList(), search(word), word)
    }

    @Test
    fun `criterion 23 - a term in the displayed text or in code finds the post, without accents`() {
        val (bold, linked, inline, fenced) = List(4) { token() }
        val id = publish(user(), "**$bold** [$linked](https://x.com) `$inline`\n\n```\n$fenced\n```\n\n*cál*culo")

        for (word in listOf(bold, linked, inline, fenced, "calculo", "cálculo")) assertEquals(listOf(id), search(word), word)
    }

    @Test
    fun `criterion 25 - an edit moves the search to the new text`() {
        val (old, new) = List(2) { token() }
        val author = user()
        val id = publish(author, "texto $old")
        assertEquals(listOf(id), search(old))

        editRequest("posts", id, author, "body" to "**$new** [x](https://x.com/$old)").andExpect { status { isOk() } }

        assertEquals(emptyList(), search(old))
        assertEquals(listOf(id), search(new))
        editRequest("posts", id, author, "title" to "Só o título").andExpect { status { isOk() } }
        assertEquals(listOf(id), search(new))
    }
}
