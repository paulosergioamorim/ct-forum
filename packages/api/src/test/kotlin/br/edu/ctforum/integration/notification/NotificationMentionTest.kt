package br.edu.ctforum.integration.notification

import br.edu.ctforum.shared.FailedEventResubmission
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.post
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Plan notificacao-mencao S3, criteria 17-23, over HTTP; the parsing cases are in `ContentPolicyMentionTest`. */
@IntegrationTest
@Import(TestJwtConfig::class)
class NotificationMentionTest : NotificationFixture() {
    @Autowired
    lateinit var resubmission: FailedEventResubmission

    @Test
    fun `criterion 17 - a mention in a post or in a comment notifies, without case`() {
        val author = user()
        val inPost = user()
        val inComment = user()
        val postId = publish(author, "olá (@${inPost.nickname.uppercase()})")
        val commentId = comment(postId, author, "e você, @${inComment.nickname}?")

        val fromPost = inbox(inPost).single()
        assertEquals("MENTION", fromPost["type"].asString())
        assertEquals("POST", fromPost["sourceType"].asString())
        assertEquals(postId, fromPost["sourceId"].asString())
        assertEquals(postId, fromPost["postId"].asString())
        assertEquals(author.sub.toString(), fromPost["actor"]["id"].asString())
        val fromComment = inbox(inComment).single()
        assertEquals("MENTION", fromComment["type"].asString())
        assertEquals("COMMENT", fromComment["sourceType"].asString())
        assertEquals(commentId, fromComment["sourceId"].asString())
        assertEquals(postId, fromComment["postId"].asString())
    }

    @Test
    fun `criterion 6 - the preview of a post is its title and body, cut at 200 characters`() {
        val mentioned = user()
        val body = "@${mentioned.nickname} " + "x".repeat(300)
        publish(user(), body, title = "Dúvida")

        assertEquals("Dúvida\n$body".take(200), inbox(mentioned).single()["preview"].asString())
    }

    @Test
    fun `criterion 17 - an e-mail address and a longer nickname mention nobody`() {
        val mentioned = user()
        publish(user(), "a@${mentioned.nickname}.com e @${mentioned.nickname}_x")

        assertTrue(inbox(mentioned).isEmpty())
    }

    @Test
    fun `criterion 18 - a mention only in the title notifies nobody`() {
        val mentioned = user()
        publish(user(), "sem menção", title = "para @${mentioned.nickname}")

        assertTrue(inbox(mentioned).isEmpty())
    }

    @Test
    fun `criterion 19 - an unknown nickname and one's own publish normally and tell nobody`() {
        val author = user()
        publish(author, "@${author.nickname} e @ninguem_${UUID.randomUUID().toString().take(8)}")

        assertTrue(inbox(author).isEmpty())
    }

    @Test
    fun `criterion 20 - only the first ten mentioned are notified`() {
        val people = List(11) { user() }
        publish(user(), "@fantasma_x " + people.joinToString(" ") { "@${it.nickname} @${it.nickname}" })

        assertEquals(List(10) { 1 }, people.take(10).map { inbox(it).size })
        assertTrue(inbox(people.last()).isEmpty())
    }

    @Test
    fun `criterion 21 - who is answered and mentioned gets a single REPLY`() {
        val author = user()
        val postId = publish(author)
        comment(postId, user(), "@${author.nickname}, veja")

        assertEquals(listOf("REPLY"), inbox(author).map { it["type"].asString() })
    }

    @Test
    fun `criterion 22 - a mentioned user who cannot write in the category is notified anyway`() {
        val admin = user(role = "ADMIN")
        val courseId =
            mvc
                .post("/api/v1/courses") {
                    header("Authorization", admin.auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "curso ${UUID.randomUUID()}")
                }.andExpect { status { isCreated() } }
                .body()["id"]
                .asString()
        val restricted = createCategory()
        jdbc.update(
            "INSERT INTO category_course (category_id, course_id) VALUES (?, ?)",
            UUID.fromString(restricted),
            UUID.fromString(courseId),
        )
        val outsider = user()
        val postId = publish(admin, "chamando @${outsider.nickname}", category = restricted)

        commentRequest(postId, outsider, "não posso").isProblem(403, "course_not_allowed")
        assertEquals(postId, inbox(outsider).single()["sourceId"].asString())
    }

    @Test
    fun `criterion 23 - the notice goes to who held the nickname when it was written`() {
        val original = user()
        val newcomer = user()
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION refuse_mention() RETURNS TRIGGER LANGUAGE plpgsql AS
            ${'$'}${'$'} BEGIN RAISE EXCEPTION 'listener failure for the test'; END ${'$'}${'$'}
            """,
        )
        jdbc.execute(
            """
            CREATE TRIGGER refuse_mention BEFORE INSERT ON notification FOR EACH ROW
            WHEN (NEW.recipient_sub = '${original.sub}') EXECUTE FUNCTION refuse_mention()
            """,
        )
        try {
            publish(user(), "@${original.nickname}")
            await("the publication to fail") { count("SELECT count(*) FROM event_publication WHERE status = 'FAILED'") == 1 }
        } finally {
            jdbc.execute("DROP TRIGGER refuse_mention ON notification")
        }
        jdbc.update("UPDATE user_profile SET nickname = ? WHERE sub = ?", "old_${original.nickname}".take(30), original.sub)
        jdbc.update("UPDATE user_profile SET nickname = ? WHERE sub = ?", original.nickname, newcomer.sub)
        jdbc.update("UPDATE event_publication SET publication_date = now() - INTERVAL '2 minutes'")

        resubmission.resubmit()

        assertEquals(1, inbox(original).size)
        assertTrue(inbox(newcomer).isEmpty())
    }

    @Test
    fun `criterion 17 - a nickname stored with capitals is mentioned in any case`() {
        val mentioned = user()
        val stored = "MiXed${UUID.randomUUID().toString().replace("-", "").takeLast(12)}"
        jdbc.update("UPDATE user_profile SET nickname = ? WHERE sub = ?", stored, mentioned.sub)
        publish(user(), "@${stored.lowercase()}")

        assertEquals(1, inbox(mentioned).size)
    }

    @Test
    fun `criterion 6 - the cut of the preview does not split a character in two`() {
        val mentioned = user()
        val author = user()
        val start = "@${mentioned.nickname} "
        val postId = publish(author)
        comment(postId, author, start + "x".repeat(199 - start.length) + "\uD83D\uDE00 fim")
        settle()
        val title = "Dúvida"
        publish(author, start + "x".repeat(199 - title.length - 1 - start.length) + "\uD83D\uDE00 fim", title = title)

        val previews = inbox(mentioned).map { it["preview"].asString() }
        assertEquals(listOf(199, 199), previews.map { it.length })
        assertTrue(previews.all { it.endsWith("x") })
    }
}
