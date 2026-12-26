package br.edu.ctforum.integration.web

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.Locale
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How a request that cannot be accepted says what is wrong with it (AD-044). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ValidationProblemTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = "Bearer ${TestTokens.token(sub = UUID.randomUUID().toString(), username = "adm", roles = listOf("ADMIN"))}"

    private fun send(
        path: String,
        body: String,
        language: String? = null,
    ) = mvc.post("/api/v1/$path") {
        header("Authorization", admin)
        language?.let { header("Accept-Language", it) }
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    /** The problem of a 400, with what every one of them keeps. */
    private fun ResultActionsDsl.problem(): JsonNode {
        val response =
            andExpect {
                status { isBadRequest() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.status") { value(400) }
                jsonPath("$.title") { value("Bad Request") }
                jsonPath("$.code") { value("validation_failed") }
            }.andReturn().response
        return mapper.readTree(response.getContentAsString(Charsets.UTF_8))
    }

    private fun JsonNode.detail(): String = this["detail"].asString()

    private fun JsonNode.errors(): List<Pair<String, String>> =
        this["errors"]
            ?.iterator()
            ?.asSequence()
            ?.map { it["field"].asString() to it["detail"].asString() }
            ?.toList()
            .orEmpty()

    @Test
    fun `a broken constraint names its field with the message of the annotation`() {
        val problem = send("courses", """{"name":"AB"}""").problem()

        assertEquals("The request has invalid fields.", problem.detail())
        assertEquals(listOf("name" to "size must be between 3 and 80"), problem.errors())
        assertEquals(listOf("name" to "must not be null"), send("courses", "{}").problem().errors())
    }

    @Test
    fun `every broken constraint is listed, ordered by field`() {
        val problem = send("categories", """{"slug":"A","name":"x"}""").problem()

        assertEquals(listOf("name", "slug", "slug"), problem.errors().map { it.first })
        assertEquals("size must be between 3 and 60", problem.errors()[0].second)
        assertTrue(problem.errors()[1].second.startsWith("must match"))
        assertEquals("size must be between 3 and 60", problem.errors()[2].second)
    }

    @Test
    fun `the messages are English whatever the language asked for or of the machine`() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("pt-BR"))
        try {
            for (language in listOf(null, "pt-BR", "fr")) {
                assertEquals(listOf("name" to "must not be null"), send("courses", "{}", language).problem().errors(), "$language")
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `bad JSON is told by line and column, without errors`() {
        val trailing = send("courses", """{"name":"Direito",}""").problem()
        assertTrue(trailing.detail().startsWith("The request body is not valid JSON (line 1, column "), trailing.detail())
        assertEquals(emptyList(), trailing.errors())

        // a line break typed inside a string, as when Markdown is pasted into the JSON
        val rawBreak = send("courses", "{\n\"name\":\"linha1\nlinha2\"}").problem()
        assertTrue(rawBreak.detail().startsWith("The request body is not valid JSON (line 2, column "), rawBreak.detail())
    }

    @Test
    fun `a value of the wrong type names its field and no class of the application`() {
        val me =
            mvc
                .patch("/api/v1/me") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"courseId":"abc"}"""
                }.problem()
        assertEquals("The request has invalid fields.", me.detail())
        assertEquals(listOf("courseId" to "invalid value"), me.errors())

        val inList = send("categories", """{"name":"Geral","slug":"geral","allowedCourseIds":["abc"]}""").problem()
        assertEquals(listOf("allowedCourseIds[0]" to "invalid value"), inList.errors())
        for (problem in listOf(me, inList)) assertFalse("br.edu" in problem.toString() || "java." in problem.toString())
    }

    @Test
    fun `a value of another type is refused, not converted`() {
        assertEquals(listOf("name" to "invalid value"), send("courses", """{"name":false}""").problem().errors())
        assertEquals(listOf("name" to "invalid value"), send("courses", """{"name":123}""").problem().errors())
        val emptyId = send("categories", """{"name":"Geral","slug":"geral","allowedCourseIds":[""]}""").problem()
        assertEquals(listOf("allowedCourseIds[0]" to "invalid value"), emptyId.errors())
        for (size in listOf("1.5", "\"1\"", "true")) {
            val avatar = send("me/avatar", """{"contentType":"image/png","size":$size}""").problem()
            assertEquals(listOf("size" to "invalid value"), avatar.errors(), size)
        }
        val report = send("posts/${UUID.randomUUID()}/reports", """{"reason":0}""").problem()
        assertEquals(listOf("reason" to "invalid value"), report.errors())
    }

    @Test
    fun `a text with the character U+0000, which Postgres cannot store, is refused`() {
        assertEquals(listOf("name" to "invalid value"), send("courses", """{"name":"Direito\u0000"}""").problem().errors())
        mvc.get("/api/v1/posts/search?q={q}", "aula\u0000") { header("Authorization", admin) }.problem()
    }

    @Test
    fun `a body of another shape or no body at all says so`() {
        assertEquals("The request body does not have the expected shape.", send("courses", "[]").problem().detail())
        assertEquals("The request body is missing or could not be read.", send("courses", "").problem().detail())
    }
}
