package br.edu.ctforum.integration.profile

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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** `MeController`: HTTP contract of the caller's own profile. */
@IntegrationTest
@Import(TestJwtConfig::class)
class MeControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun bearer(sub: UUID) = bearer("STUDENT", sub = sub)

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun createdId(name: String): String {
        val response = create(name).andExpect { status { isCreated() } }.andReturn().response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun me(
        auth: String,
        body: String,
    ) = mvc.patch("/api/v1/me") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    /** Letters only and unique, so tests do not collide on the case-insensitive name. */
    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(12)

    private fun create(
        name: String,
        auth: String = admin,
    ) = mvc.post("/api/v1/courses") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("name" to name)
    }

    private fun me(
        sub: UUID,
        username: String?,
        roles: List<String> = listOf("STUDENT"),
    ) = mvc.get("/api/v1/me") {
        header("Authorization", "Bearer ${TestTokens.token(sub = sub.toString(), username = username, roles = roles)}")
    }

    private fun count(sub: UUID) = jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub)

    private fun patch(
        sub: UUID,
        json: String,
    ): ResultActionsDsl =
        mvc.patch("/api/v1/me") {
            header("Authorization", bearer(sub))
            contentType = org.springframework.http.MediaType.APPLICATION_JSON
            content = json
        }

    private fun nick(
        sub: UUID,
        nickname: String,
    ) = patch(sub, """{"nickname":"$nickname"}""")

    @Test
    fun `first call creates the profile and returns id, nickname and sorted roles without prefix`() {
        val sub = UUID.randomUUID()
        me(sub, "First.User", listOf("STUDENT", "ADMIN")).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(sub.toString()) }
            jsonPath("$.nickname") { value("first_user") }
            jsonPath("$.roles[0]") { value("ADMIN") }
            jsonPath("$.roles[1]") { value("STUDENT") }
        }
        assertEquals(1, count(sub))
    }

    @Test
    fun `me requires a token`() {
        mvc.get("/api/v1/me").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 1 - patch returns the new nickname with banned false and GET me agrees`() {
        val sub = UUID.randomUUID()
        val name = unique("Ana_")
        nick(sub, name).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(sub.toString()) }
            jsonPath("$.nickname") { value(name) }
            jsonPath("$.roles[0]") { value("STUDENT") }
            jsonPath("$.banned") { value(false) }
        }
        mvc.get("/api/v1/me") { header("Authorization", bearer(sub)) }.andExpect {
            jsonPath("$.nickname") { value(name) }
            jsonPath("$.banned") { value(false) }
        }
    }

    @Test
    fun `criterion 2 - length boundaries 2 and 31 fail, 3 and 30 pass`() {
        val sub = UUID.randomUUID()
        nick(sub, "ab").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
        nick(sub, "a".repeat(31)).andExpect { status { isBadRequest() } }
        nick(sub, unique("x").take(3)).andExpect { status { isOk() } }
        nick(sub, ("b" + UUID.randomUUID().toString().replace("-", "")).take(30)).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 2 - a space, a missing field and an empty body fail`() {
        val sub = UUID.randomUUID()
        nick(sub, "ana lima").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
        patch(sub, "{}").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
        patch(sub, """{"nickname":null}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `patch me requires a token`() {
        mvc
            .patch("/api/v1/me") {
                contentType = org.springframework.http.MediaType.APPLICATION_JSON
                content = """{"nickname":"abc"}"""
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 21 - patch me stores the course and me returns it, null before any choice`() {
        val id = createdId(unique("Curso"))
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.courseId") { value(null) } }
        me(auth, json("courseId" to id)).andExpect {
            status { isOk() }
            jsonPath("$.courseId") { value(id) }
        }
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.courseId") { value(id) } }
    }

    @Test
    fun `criterion 23 - each field is optional, neither is 400`() {
        val id = createdId(unique("Curso"))
        val auth = bearer("STUDENT")
        val nick = unique("nick_")
        me(auth, json("courseId" to id)).andExpect {
            status { isOk() }
            jsonPath("$.nickname") { isNotEmpty() }
        }
        me(auth, json("nickname" to nick)).andExpect {
            status { isOk() }
            jsonPath("$.nickname") { value(nick) }
            jsonPath("$.courseId") { value(id) }
        }
        me(auth, json("nickname" to null, "courseId" to null)).isProblem(400, "validation_failed")
        me(auth, "{}").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
            jsonPath("$.detail") { value("Send a nickname, a courseId, an about or a bio.") }
        }
        me(auth, json("nickname" to "a b")).isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 24 - a banned user gets 403 user_banned on PATCH me`() {
        val id = createdId(unique("Curso"))
        val sub = UUID.randomUUID()
        jdbc.update("INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())", sub, unique("ban_"))
        me(bearer("STUDENT", sub = sub), json("courseId" to id)).isProblem(403, "user_banned")
    }

    @Test
    fun `criterion 1 - about is trimmed and GET me returns it`() {
        val auth = bearer("STUDENT")
        me(auth, json("about" to "  Estudo Física  ")).andExpect {
            status { isOk() }
            jsonPath("$.about") { value("Estudo Física") }
        }
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.about") { value("Estudo Física") } }
    }

    @Test
    fun `criterion 2 - about of 160 characters passes, 161 and a line break fail`() {
        val auth = bearer("STUDENT")
        me(auth, json("about" to "a".repeat(160))).andExpect { status { isOk() } }
        me(auth, json("about" to "a".repeat(161))).isProblem(400, "validation_failed")
        me(auth, json("about" to "a\nb")).isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 3 - bio is stored as the Markdown sent`() {
        val auth = bearer("STUDENT")
        val bio = "# Oi\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\nVeja https://ufmg.br"
        me(auth, json("bio" to bio)).andExpect {
            status { isOk() }
            jsonPath("$.bio") { value(bio) }
        }
        me(auth, json("bio" to "x".repeat(5000))).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 4 - bio of 5001 characters, HTML and an image are refused, code is not`() {
        val auth = bearer("STUDENT")
        me(auth, json("bio" to "x".repeat(5001))).isProblem(400, "validation_failed")
        me(auth, json("bio" to "<b>x</b>")).isProblem(400, "html_not_allowed")
        me(auth, json("bio" to "![a](https://example.org/a.png)")).isProblem(400, "image_not_allowed")
        me(auth, json("bio" to "`<b>`")).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 5 - a mention in the bio notifies nobody`() {
        val target = UUID.randomUUID()
        jdbc.update("INSERT INTO user_profile (sub, nickname, created_at) VALUES (?, ?, now())", target, "alvo_bio")
        me(bearer("STUDENT"), json("bio" to "oi @alvo_bio")).andExpect { status { isOk() } }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM notification WHERE recipient_sub = ?", Int::class.java, target))
    }

    @Test
    fun `criterion 6 - an empty about or bio clears it, omitted or null leaves it`() {
        val auth = bearer("STUDENT")
        me(auth, json("about" to "sobre", "bio" to "texto")).andExpect { status { isOk() } }
        me(auth, json("nickname" to unique("nick_"))).andExpect {
            jsonPath("$.about") { value("sobre") }
            jsonPath("$.bio") { value("texto") }
        }
        me(auth, json("about" to null, "bio" to null, "nickname" to unique("nick_"))).andExpect {
            jsonPath("$.about") { value("sobre") }
            jsonPath("$.bio") { value("texto") }
        }
        me(auth, json("about" to "   ", "bio" to "")).andExpect {
            status { isOk() }
            jsonPath("$.about") { value(null) }
            jsonPath("$.bio") { value(null) }
        }
    }

    @Test
    fun `criterion 7 - about and bio each count as a field, none is 400`() {
        me(bearer("STUDENT"), json("about" to null, "bio" to null)).isProblem(400, "validation_failed")
        me(bearer("STUDENT"), json("bio" to "só a bio")).andExpect { status { isOk() } }
    }
}
