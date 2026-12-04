package br.edu.ctforum.integration.content.markdown

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import kotlin.test.assertEquals

/** Plan markdown S4 over HTTP, criteria 19-21: notifications and the moderation queue. */
@IntegrationTest
@Import(TestJwtConfig::class)
class MarkdownPreviewTest : NotificationFixture() {
    private fun report(
        target: String,
        id: String,
    ) = mvc
        .post("/api/v1/$target/$id/reports") {
            header("Authorization", user().auth)
            contentType = MediaType.APPLICATION_JSON
            content = json("reason" to "SPAM")
        }.andExpect { status { isNoContent() } }

    private fun queued(targetId: String): JsonNode {
        val moderator = user(role = "MODERATOR")
        var cursor: String? = null
        do {
            val query = "?limit=50" + (cursor?.let { "&cursor=$it" } ?: "")
            val page = mvc.get("/api/v1/moderation/reports$query") { header("Authorization", moderator.auth) }.body()
            page["items"].firstOrNull { it["targetId"].asString() == targetId }?.let { return it }
            cursor = page["nextCursor"].takeUnless { it.isNull }?.asString()
        } while (cursor != null)
        error("no case for $targetId")
    }

    @Test
    fun `criteria 19 and 20 - both lists show the text without markup`() {
        val mentioned = user()
        val author = user()
        val body = "**oi** @${mentioned.nickname} [aqui](https://x)\n\n> use `List<String>`"
        val text = "oi @${mentioned.nickname} aqui use List<String>"
        val postId = publish(author, body, title = "**Título**")
        val commentId = comment(postId, author, body)
        report("posts", postId)
        report("comments", commentId)

        val previews = inbox(mentioned).associate { it["sourceId"].asString() to it["preview"].asString() }
        assertEquals(mapOf(postId to "**Título**\n$text", commentId to text), previews)
        assertEquals("**Título**\n$text", queued(postId)["preview"].asString())
        assertEquals(text, queued(commentId)["preview"].asString())
    }

    @Test
    fun `criterion 21 - the limits count the text, after the markup is gone`() {
        val mentioned = user()
        val author = user()
        val start = "@${mentioned.nickname} "
        val text = start + "a".repeat(199 - start.length) + "😀fim"
        val body = "[@${mentioned.nickname}](https://x.com/${"p".repeat(300)}) **${"a".repeat(199 - start.length)}**\uD83D\uDE00fim"
        val title = "Dúvida"
        val postId = publish(author, body, title = title)
        val commentId = comment(postId, author, body)
        report("posts", postId)
        report("comments", commentId)

        val cut = text.take(199)
        val previews = inbox(mentioned).associate { it["sourceId"].asString() to it["preview"].asString() }
        assertEquals("$title\n$cut".take(200), previews[postId])
        assertEquals(cut, previews[commentId])
        assertEquals("$title\n$cut", queued(postId)["preview"].asString())
        assertEquals(cut, queued(commentId)["preview"].asString())
    }
}
