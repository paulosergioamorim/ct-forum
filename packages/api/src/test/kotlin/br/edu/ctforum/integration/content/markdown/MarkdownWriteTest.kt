package br.edu.ctforum.integration.content.markdown

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.util.UUID
import kotlin.test.assertEquals

/** A stored table over the limit does not break the notifications; moves to the notification suites in S5. */
@IntegrationTest
@Import(TestJwtConfig::class)
class MarkdownWriteTest : NotificationFixture() {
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
}
