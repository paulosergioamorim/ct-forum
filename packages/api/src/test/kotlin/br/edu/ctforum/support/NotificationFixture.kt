package br.edu.ctforum.support

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.util.UUID
import kotlin.test.assertTrue

/** A user of a test: its `sub`, its nickname and the header that authenticates it. */
class TestUser(
    val sub: UUID,
    val nickname: String,
    val auth: String,
)

/** What the notification suites share: users, content created over HTTP, and waiting for the asynchronous listeners. */
abstract class NotificationFixture {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin by lazy { user(role = "ADMIN") }
    protected val categoryId: String by lazy { createCategory() }

    /** A user whose profile exists, so its nickname can be mentioned. */
    protected fun user(
        nickname: String = "n${UUID.randomUUID().toString().replace("-", "").takeLast(16)}",
        role: String = "STUDENT",
    ): TestUser {
        val sub = UUID.randomUUID()
        val auth = "Bearer ${TestTokens.token(sub = sub.toString(), username = nickname, roles = listOf(role))}"
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { status { isOk() } }
        return TestUser(sub, nickname, auth)
    }

    protected fun json(vararg fields: Pair<String, Any?>): String = mapper.writeValueAsString(mapOf(*fields))

    protected fun ResultActionsDsl.body(): JsonNode = mapper.readTree(andReturn().response.contentAsString)

    protected fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.code") { value(code) }
    }

    protected fun createCategory(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        return mvc
            .post("/api/v1/categories") {
                header("Authorization", admin.auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("name" to "ntf$id", "slug" to "ntf${id.takeLast(20)}")
            }.andExpect { status { isCreated() } }
            .body()["id"]
            .asString()
    }

    protected fun postRequest(
        author: TestUser,
        body: String,
        title: String = "Um título",
        category: String = categoryId,
    ) = mvc.post("/api/v1/categories/$category/posts") {
        header("Authorization", author.auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("title" to title, "body" to body)
    }

    protected fun publish(
        author: TestUser,
        body: String = "corpo",
        title: String = "Um título",
        category: String = categoryId,
    ): String = postRequest(author, body, title, category).andExpect { status { isCreated() } }.body()["id"].asString()

    protected fun commentRequest(
        postId: String,
        author: TestUser,
        body: String,
        parentId: String? = null,
    ) = mvc.post("/api/v1/posts/$postId/comments") {
        header("Authorization", author.auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("body" to body, "parentId" to parentId)
    }

    protected fun comment(
        postId: String,
        author: TestUser,
        body: String = "resposta",
        parentId: String? = null,
    ): String = commentRequest(postId, author, body, parentId).andExpect { status { isCreated() } }.body()["id"].asString()

    protected fun editRequest(
        target: String,
        id: String,
        author: TestUser,
        vararg fields: Pair<String, Any?>,
    ) = mvc.patch("/api/v1/$target/$id") {
        header("Authorization", author.auth)
        contentType = MediaType.APPLICATION_JSON
        content = json(*fields)
    }

    protected fun delete(
        target: String,
        id: String,
        author: TestUser,
    ) = mvc.delete("/api/v1/$target/$id") { header("Authorization", author.auth) }.andExpect { status { isNoContent() } }

    protected fun publications(): Int = count("select count(*) from event_publication")

    protected fun count(
        sql: String,
        vararg args: Any,
    ): Int = requireNotNull(jdbc.queryForObject(sql, Int::class.java, *args))

    protected fun await(
        what: String,
        timeout: Duration = Duration.ofSeconds(10),
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + timeout.toNanos()
        while (!condition()) {
            assertTrue(System.nanoTime() < deadline, "timed out waiting for $what")
            Thread.sleep(20)
        }
    }

    /** Every publication was consumed (a consumed one is deleted), so "no notification" can be asserted too. */
    protected fun settle() = await("the listeners to finish") { publications() == 0 }

    protected fun list(
        user: TestUser,
        query: String = "",
    ) = mvc.get("/api/v1/notifications$query") { header("Authorization", user.auth) }

    /** The user's notifications once the listeners are done. */
    protected fun inbox(user: TestUser): List<JsonNode> {
        settle()
        return list(user, "?limit=50")
            .andExpect { status { isOk() } }
            .body()["items"]
            .iterator()
            .asSequence()
            .toList()
    }
}
