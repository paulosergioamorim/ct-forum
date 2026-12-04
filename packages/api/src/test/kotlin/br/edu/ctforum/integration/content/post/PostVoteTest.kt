package br.edu.ctforum.integration.content.post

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

/** Criteria 31-37 (S6, posts only; criterion 38 belongs to the comment votes). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostVoteTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val categoryId: String by lazy { createCategory() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun createCategory(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "vote$id", "slug" to "vote${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun publish(auth: String = bearer("STUDENT")): String {
        val response =
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post votado")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun vote(
        id: Any,
        auth: String,
        body: String,
    ) = mvc.put("/api/v1/posts/$id/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun voteOf(
        id: Any,
        auth: String,
        value: Int,
    ) = vote(id, auth, json("value" to value))

    private fun unvote(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/posts/$id/vote") { header("Authorization", auth) }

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

    private fun scoreOf(id: String) = jdbc.queryForObject("SELECT score FROM post WHERE id = ?", Int::class.java, UUID.fromString(id))!!

    private fun voteRows(id: String) =
        jdbc.queryForObject("SELECT count(*) FROM post_vote WHERE post_id = ?", Int::class.java, UUID.fromString(id))!!

    // --- criterion 31

    @Test
    fun `criterion 31 - the first vote counts, a different value moves the score by 2, the same value changes nothing`() {
        val id = publish()
        val me = bearer("STUDENT")
        voteOf(id, me, 1).isVote(score = 1, myVote = 1)
        voteOf(id, me, 1).isVote(score = 1, myVote = 1)
        voteOf(id, me, -1).isVote(score = -1, myVote = -1) // 1 -> -1 is a move of 2
        voteOf(id, me, -1).isVote(score = -1, myVote = -1)
        unvote(id, me).isVote(score = 0, myVote = 0)
        assertEquals(0, voteRows(id))
    }

    @Test
    fun `criterion 31 - a first vote of -1 gives score -1, and votes of different users add up`() {
        val id = publish()
        voteOf(id, bearer("STUDENT"), -1).isVote(score = -1, myVote = -1)
        voteOf(id, bearer("STUDENT"), 1).isVote(score = 0, myVote = 1)
        voteOf(id, bearer("STUDENT"), 1).isVote(score = 1, myVote = 1)
        assertEquals(1, scoreOf(id))
        assertEquals(3, voteRows(id))
    }

    // --- criterion 32

    @Test
    fun `criterion 32 - delete without a vote answers 200 and leaves the score as the other votes made it`() {
        val id = publish()
        voteOf(id, bearer("STUDENT"), 1).isVote(score = 1, myVote = 1)
        unvote(id, bearer("STUDENT")).isVote(score = 1, myVote = 0)
        assertEquals(1, scoreOf(id))
    }

    @Test
    fun `criterion 32 - delete of a negative vote raises the score back`() {
        val id = publish()
        val me = bearer("STUDENT")
        voteOf(id, me, -1).isVote(score = -1, myVote = -1)
        unvote(id, me).isVote(score = 0, myVote = 0)
    }

    // --- criterion 33

    @Test
    fun `criterion 33 - a value other than 1 or -1 is 400 validation_failed and changes nothing`() {
        val id = publish()
        val me = bearer("STUDENT")
        for (body in listOf(
            json("value" to 0),
            json("value" to 2),
            json("value" to -2),
            json("value" to null),
            "{}",
            """{"value":"up"}""",
        )) {
            vote(id, me, body).isProblem(400, "validation_failed")
        }
        assertEquals(0, voteRows(id))
        assertEquals(0, scoreOf(id))
    }

    @Test
    fun `criterion 33 - an unknown post is 404 post_not_found on put and delete`() {
        val me = bearer("STUDENT")
        voteOf(UUID.randomUUID(), me, 1).isProblem(404, "post_not_found")
        unvote(UUID.randomUUID(), me).isProblem(404, "post_not_found")
    }

    @Test
    fun `criterion 33 - a deleted or removed post is 409 content_removed on put and delete`() {
        val author = bearer("STUDENT")
        val deleted = publish(author)
        mvc.delete("/api/v1/posts/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        val removed = publish(author)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        val me = bearer("STUDENT")
        for (id in listOf(deleted, removed)) {
            voteOf(id, me, 1).isProblem(409, "content_removed")
            unvote(id, me).isProblem(409, "content_removed")
        }
        assertEquals(0, voteRows(deleted) + voteRows(removed))
    }

    @Test
    fun `criterion 33 - no token is 401`() {
        val id = publish()
        mvc
            .put("/api/v1/posts/$id/vote") {
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isUnauthorized() } }
        mvc.delete("/api/v1/posts/$id/vote").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 33 - a banned user gets user_banned on put and delete, ahead of validation`() {
        val id = publish()
        val sub = UUID.randomUUID()
        val banned = bearer("STUDENT", sub = sub)
        voteOf(id, banned, 1).isVote(score = 1, myVote = 1)
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        vote(id, banned, "{}").isProblem(403, "user_banned")
        voteOf(id, banned, -1).isProblem(403, "user_banned")
        unvote(id, banned).isProblem(403, "user_banned")
        assertEquals(1, scoreOf(id))
    }

    // --- criterion 34

    @Test
    fun `criterion 34 - the author may vote on their own post`() {
        val author = bearer("STUDENT")
        val id = publish(author)
        voteOf(id, author, 1).isVote(score = 1, myVote = 1)
    }

    // --- criterion 35

    @Test
    fun `criterion 35 - GET post shows the sum of the votes and the myVote of whoever reads`() {
        val id = publish()
        val up1 = bearer("STUDENT")
        val up2 = bearer("STUDENT")
        val down = bearer("STUDENT")
        val none = bearer("STUDENT")
        voteOf(id, up1, 1)
        voteOf(id, up2, 1)
        voteOf(id, down, -1)
        for ((reader, mine) in listOf(up1 to 1, up2 to 1, down to -1, none to 0)) {
            mvc.get("/api/v1/posts/$id") { header("Authorization", reader) }.andExpect {
                jsonPath("$.score") { value(1) }
                jsonPath("$.myVote") { value(mine) }
            }
        }
        assertEquals(
            1,
            jdbc.queryForObject("SELECT sum(value) FROM post_vote WHERE post_id = ?", Int::class.java, UUID.fromString(id)),
        )
    }

    @Test
    fun `criterion 35 - the vote is in the response of PATCH for the author who voted`() {
        val author = bearer("STUDENT")
        val id = publish(author)
        voteOf(id, author, -1)
        mvc
            .patch("/api/v1/posts/$id") {
                header("Authorization", author)
                contentType = MediaType.APPLICATION_JSON
                content = json("title" to "Editado")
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
        jdbc.execute("CREATE TRIGGER slow_vote BEFORE INSERT OR UPDATE ON post_vote FOR EACH ROW EXECUTE FUNCTION slow_write()")
        jdbc.execute("CREATE TRIGGER slow_score BEFORE UPDATE ON post FOR EACH ROW EXECUTE FUNCTION slow_write()")
        try {
            return block()
        } finally {
            jdbc.execute("DROP TRIGGER slow_vote ON post_vote")
            jdbc.execute("DROP TRIGGER slow_score ON post")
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
    fun `criterion 36 - 20 users voting 1 at the same time give score 20 and 20 rows`() {
        val id = publish()
        val tokens = List(20) { bearer("STUDENT") }
        withSlowWrites {
            allAtOnce(20) { voteOf(id, tokens[it], 1).andExpect { status { isOk() } } }
        }
        assertEquals(20, scoreOf(id))
        assertEquals(20, voteRows(id))
        assertEquals(20, jdbc.queryForObject("SELECT sum(value) FROM post_vote WHERE post_id = ?", Int::class.java, UUID.fromString(id)))
    }

    @Test
    fun `criterion 36 - 20 users flipping and removing votes at the same time keep score equal to the sum`() {
        val id = publish()
        val tokens = List(20) { bearer("STUDENT") }
        tokens.forEach { voteOf(id, it, 1) }
        withSlowWrites {
            allAtOnce(20) { i ->
                when (i % 3) {
                    0 -> voteOf(id, tokens[i], -1)
                    1 -> unvote(id, tokens[i])
                    else -> voteOf(id, tokens[i], 1)
                }.andExpect { status { isOk() } }
            }
        }
        val sum =
            jdbc.queryForObject(
                "SELECT coalesce(sum(value), 0) FROM post_vote WHERE post_id = ?",
                Int::class.java,
                UUID.fromString(id),
            )
        assertEquals(sum, scoreOf(id))
        assertEquals((0 until 20).count { it % 3 != 1 }, voteRows(id))
    }

    @Test
    fun `criterion 36 - the same user sending 1 and -1 at the same time ends with one row and a matching score`() {
        val id = publish()
        val me = bearer("STUDENT")
        withSlowWrites {
            allAtOnce(2) { voteOf(id, me, if (it == 0) 1 else -1).andExpect { status { isOk() } } }
        }
        assertEquals(1, voteRows(id))
        val value = jdbc.queryForObject("SELECT value FROM post_vote WHERE post_id = ?", Int::class.java, UUID.fromString(id))!!
        assertEquals(value, scoreOf(id))
    }

    @Test
    fun `criterion 36 - the same user sending the same vote 10 times at the same time counts once`() {
        val id = publish()
        val me = bearer("STUDENT")
        withSlowWrites { allAtOnce(10) { voteOf(id, me, 1).andExpect { status { isOk() } } } }
        assertEquals(1, voteRows(id))
        assertEquals(1, scoreOf(id))
    }

    // --- criterion 37

    @Test
    fun `criterion 37 - deleting or removing a post keeps its votes and score`() {
        val author = bearer("STUDENT")
        val deleted = publish(author)
        val removed = publish(author)
        for (id in listOf(deleted, removed)) {
            voteOf(id, bearer("STUDENT"), 1)
            voteOf(id, bearer("STUDENT"), 1)
            voteOf(id, bearer("STUDENT"), -1)
        }
        mvc.delete("/api/v1/posts/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        for ((id, status) in listOf(deleted to "DELETED_BY_AUTHOR", removed to "REMOVED_BY_MODERATOR")) {
            assertEquals(3, voteRows(id))
            assertEquals(1, scoreOf(id))
            mvc.get("/api/v1/posts/$id") { header("Authorization", author) }.andExpect {
                jsonPath("$.status") { value(status) }
                jsonPath("$.score") { value(1) }
            }
        }
    }
}
