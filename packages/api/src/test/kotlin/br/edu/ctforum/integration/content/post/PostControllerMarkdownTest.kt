package br.edu.ctforum.integration.content.post

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import kotlin.test.assertTrue

/** The first line of a body keeps its indentation: the trimming is of the request (plan markdown criterion 6). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostControllerMarkdownTest : NotificationFixture() {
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
