package br.edu.ctforum.integration.content.markdown

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan markdown S1 over HTTP, criteria 1, 2, 4 and 6; the reading cases are in `MarkdownMentionTest`. */
@IntegrationTest
@Import(TestJwtConfig::class)
class MarkdownMentionNotificationTest : NotificationFixture() {
    @Test
    fun `criteria 1 and 2 - a mention in code tells nobody, one in the text is told`() {
        val inCode = user()
        val inText = user()
        val author = user()
        val postId = publish(author, "`@${inCode.nickname}` e **@${inText.nickname}**")
        comment(postId, author, "```\n@${inCode.nickname}\n```")

        assertEquals(listOf(postId), inbox(inText).map { it["sourceId"].asString() })
        assertTrue(inbox(inCode).isEmpty())
    }

    @Test
    fun `criterion 4 - taking a mention out of code tells, putting it in bold does not tell again`() {
        val mentioned = user()
        val author = user()
        val postId = publish(author, "`@${mentioned.nickname}`")
        val commentId = comment(postId, author, "`@${mentioned.nickname}`")
        assertTrue(inbox(mentioned).isEmpty())

        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            for (body in listOf("@${mentioned.nickname}", "**@${mentioned.nickname}**")) {
                editRequest(target, id, author, "body" to body).andExpect { status { isOk() } }
                settle()
            }
        }

        assertEquals(setOf(postId, commentId), inbox(mentioned).map { it["sourceId"].asString() }.toSet())
        assertEquals(2, inbox(mentioned).size)
    }

    @Test
    fun `criterion 6 - the first line keeps its indentation, on create and on edit`() {
        val mentioned = user()
        val author = user()
        val code = "    @${mentioned.nickname}"
        val postId =
            postRequest(author, "\n  \n$code \n\n")
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.body") { value(code) }
                }.body()["id"]
                .asString()
        val commentId =
            commentRequest(postId, author, "\n$code\n")
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.body") { value(code) }
                }.body()["id"]
                .asString()
        for ((target, id) in listOf("posts" to postId, "comments" to commentId)) {
            editRequest(target, id, author, "body" to "\n$code  ").andExpect {
                status { isOk() }
                jsonPath("$.body") { value(code) }
            }
        }
        commentRequest(postId, author, " \n\t\n ").isProblem(400, "validation_failed")
        editRequest("comments", commentId, author, "body" to "\n \n").isProblem(400, "validation_failed")

        assertTrue(inbox(mentioned).isEmpty())
    }
}
