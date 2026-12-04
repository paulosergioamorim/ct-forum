package br.edu.ctforum.integration.content.comment

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/** Criterion 38: the rules of criteria 31-37 applied to comments. */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentVoteTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val postId: String by lazy { createPost() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun idOf(result: ResultActionsDsl) = mapper.readTree(result.andReturn().response.contentAsString)["id"].asString()

    private fun createPost(): String {
        val name = UUID.randomUUID().toString().replace("-", "")
        val category =
            idOf(
                mvc
                    .post("/api/v1/categories") {
                        header("Authorization", admin)
                        contentType = MediaType.APPLICATION_JSON
                        content = json("name" to "cvote$name", "slug" to "cvote${name.take(20)}")
                    }.andExpect { status { isCreated() } },
            )
        return idOf(
            mvc
                .post("/api/v1/categories/$category/posts") {
                    header("Authorization", bearer("STUDENT"))
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post dos comentários")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun comment(
        auth: String = bearer("STUDENT"),
        parent: String? = null,
    ): String =
        idOf(
            mvc
                .post("/api/v1/posts/$postId/comments") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("body" to "comentário", "parentId" to parent)
                }.andExpect { status { isCreated() } },
        )

    private fun voteOf(
        id: Any,
        auth: String,
        value: Int,
    ) = mvc.put("/api/v1/comments/$id/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("value" to value)
    }

    private fun unvote(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/comments/$id/vote") { header("Authorization", auth) }

    private fun ResultActionsDsl.isVote(
        score: Int,
        myVote: Int,
    ) = andExpect {
        status { isOk() }
        jsonPath("$.score") { value(score) }
        jsonPath("$.myVote") { value(myVote) }
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun scoreOf(id: String) = jdbc.queryForObject("SELECT score FROM comment WHERE id = ?", Int::class.java, UUID.fromString(id))!!

    private fun voteRows(id: String) =
        jdbc.queryForObject("SELECT count(*) FROM comment_vote WHERE comment_id = ?", Int::class.java, UUID.fromString(id))!!

    // --- criterion 31 on comments

    @Test
    fun `criterion 38 - the first vote counts, a different value moves the score by 2, the same value changes nothing`() {
        val id = comment()
        val me = bearer("STUDENT")
        voteOf(id, me, 1).isVote(1, 1)
        voteOf(id, me, -1).isVote(-1, -1)
        voteOf(id, me, -1).isVote(-1, -1)
        unvote(id, me).isVote(0, 0)
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 38 - votes of different users add up and a vote of -1 first gives -1`() {
        val id = comment()
        voteOf(id, bearer("STUDENT"), 1).isVote(1, 1)
        voteOf(id, bearer("STUDENT"), 1).isVote(2, 1)
        voteOf(id, bearer("STUDENT"), -1).isVote(1, -1)
        assertEquals(1, scoreOf(id))
        assertEquals(3, voteRows(id))
    }

    // --- criterion 32

    @Test
    fun `criterion 38 - delete without a vote answers 200 and leaves the score as the other votes made it`() {
        val id = comment()
        voteOf(id, bearer("STUDENT"), 1)
        unvote(id, bearer("STUDENT")).isVote(1, 0)
        assertEquals(1, scoreOf(id))
    }

    // --- criterion 33

    @Test
    fun `criterion 38 - a value other than 1 or -1 is 400 validation_failed and changes nothing`() {
        val id = comment()
        val me = bearer("STUDENT")
        for (bad in listOf("0", "2", "-2", "null")) {
            mvc
                .put("/api/v1/comments/$id/vote") {
                    header("Authorization", me)
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"value":$bad}"""
                }.isProblem(400, "validation_failed")
        }
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 38 - an unknown comment is 404 comment_not_found on put and delete, and no token is 401`() {
        val missing = UUID.randomUUID()
        voteOf(missing, bearer("STUDENT"), 1).isProblem(404, "comment_not_found")
        unvote(missing, bearer("STUDENT")).isProblem(404, "comment_not_found")
        mvc
            .put("/api/v1/comments/${comment()}/vote") {
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 38 - a deleted or removed comment is 409 content_removed on put and delete`() {
        val author = bearer("STUDENT")
        val deleted = comment(author)
        val removed = comment(author)
        mvc.delete("/api/v1/comments/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        for (id in listOf(deleted, removed)) {
            voteOf(id, bearer("STUDENT"), 1).isProblem(409, "content_removed")
            unvote(id, bearer("STUDENT")).isProblem(409, "content_removed")
        }
    }

    @Test
    fun `criterion 38 - a banned user gets user_banned on put and delete, ahead of validation`() {
        val id = comment()
        val sub = UUID.randomUUID()
        val banned = bearer("STUDENT", sub = sub)
        voteOf(id, banned, 1).andExpect { status { isOk() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        mvc
            .put("/api/v1/comments/$id/vote") {
                header("Authorization", banned)
                contentType = MediaType.APPLICATION_JSON
                content = """{"value":7}"""
            }.isProblem(403, "user_banned")
        unvote(id, banned).isProblem(403, "user_banned")
    }

    // --- criterion 34

    @Test
    fun `criterion 38 - the author may vote on their own comment`() {
        val author = bearer("STUDENT")
        voteOf(comment(author), author, 1).isVote(1, 1)
    }

    // --- criterion 35

    @Test
    fun `criterion 38 - the comment list shows the sum of the votes and the myVote of whoever reads, replies included`() {
        val author = bearer("STUDENT")
        val root = comment(author)
        val reply = comment(author, parent = root)
        val ana = bearer("STUDENT")
        voteOf(root, ana, 1)
        voteOf(root, bearer("STUDENT"), 1)
        voteOf(reply, ana, -1)

        fun list(reader: String) = mvc.get("/api/v1/posts/$postId/comments?limit=50") { header("Authorization", reader) }

        val rootIndex = "$.items[?(@.id=='$root')]"
        list(ana).andExpect {
            jsonPath("$rootIndex.score") { value(2) }
            jsonPath("$rootIndex.myVote") { value(1) }
            jsonPath("$rootIndex.replies[0].score") { value(-1) }
            jsonPath("$rootIndex.replies[0].myVote") { value(-1) }
        }
        list(bearer("STUDENT")).andExpect {
            jsonPath("$rootIndex.score") { value(2) }
            jsonPath("$rootIndex.myVote") { value(0) }
            jsonPath("$rootIndex.replies[0].myVote") { value(0) }
        }
    }

    @Test
    fun `criterion 38 - the vote is in the response of PATCH and of a new comment is 0`() {
        val author = bearer("STUDENT")
        val id = comment(author)
        voteOf(id, author, -1)
        mvc
            .patch("/api/v1/comments/$id") {
                header("Authorization", author)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "editado")
            }.andExpect {
                jsonPath("$.myVote") { value(-1) }
                jsonPath("$.score") { value(-1) }
            }
    }

    // --- criterion 36

    /** Sleeps inside every write to the vote and score tables, so a read-then-write implementation always loses updates. */
    private fun <T> withSlowWrites(block: () -> T): T {
        jdbc.execute(
            "CREATE OR REPLACE FUNCTION slow_write() RETURNS TRIGGER AS \$\$ BEGIN PERFORM pg_sleep(0.1); RETURN NEW; END \$\$ LANGUAGE plpgsql",
        )
        jdbc.execute("CREATE TRIGGER slow_cvote BEFORE INSERT OR UPDATE ON comment_vote FOR EACH ROW EXECUTE FUNCTION slow_write()")
        jdbc.execute("CREATE TRIGGER slow_cscore BEFORE UPDATE ON comment FOR EACH ROW EXECUTE FUNCTION slow_write()")
        try {
            return block()
        } finally {
            jdbc.execute("DROP TRIGGER slow_cvote ON comment_vote")
            jdbc.execute("DROP TRIGGER slow_cscore ON comment")
        }
    }

    private fun <T> allAtOnce(
        count: Int,
        task: (Int) -> T,
    ): List<T> {
        val barrier = CyclicBarrier(count)
        val pool = Executors.newFixedThreadPool(count)
        try {
            val futures =
                (0 until count).map { i ->
                    pool.submit<T> {
                        barrier.await(10, TimeUnit.SECONDS)
                        task(i)
                    }
                }
            return futures.map { it.get(60, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun `criterion 38 - 20 users voting 1 at the same time give score 20 and 20 rows`() {
        val id = comment()
        val tokens = List(20) { bearer("STUDENT") }
        withSlowWrites { allAtOnce(20) { voteOf(id, tokens[it], 1).andExpect { status { isOk() } } } }
        assertEquals(20, scoreOf(id))
        assertEquals(20, voteRows(id))
    }

    @Test
    fun `criterion 38 - the same user sending 1 and -1 at the same time ends with one row and a matching score`() {
        val id = comment()
        val me = bearer("STUDENT")
        withSlowWrites { allAtOnce(2) { voteOf(id, me, if (it == 0) 1 else -1).andExpect { status { isOk() } } } }
        assertEquals(1, voteRows(id))
        val value = jdbc.queryForObject("SELECT value FROM comment_vote WHERE comment_id = ?", Int::class.java, UUID.fromString(id))!!
        assertEquals(value, scoreOf(id))
    }

    // --- criterion 37

    @Test
    fun `criterion 38 - deleting or removing a comment keeps its votes and score, and it stays in the tree`() {
        val author = bearer("STUDENT")
        val deleted = comment(author)
        val removed = comment(author)
        for (id in listOf(deleted, removed)) {
            voteOf(id, bearer("STUDENT"), 1)
            voteOf(id, bearer("STUDENT"), 1)
            voteOf(id, bearer("STUDENT"), -1)
        }
        mvc.delete("/api/v1/comments/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        jdbc.update("UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        for (id in listOf(deleted, removed)) {
            assertEquals(3, voteRows(id))
            assertEquals(1, scoreOf(id))
        }
        mvc.get("/api/v1/posts/$postId/comments?limit=50") { header("Authorization", author) }.andExpect {
            jsonPath("$.items[?(@.id=='$deleted')].score") { value(1) }
            jsonPath("$.items[?(@.id=='$removed')].score") { value(1) }
            jsonPath("$.items[?(@.id=='$removed')].status") { value("REMOVED_BY_MODERATOR") }
        }
    }
}
