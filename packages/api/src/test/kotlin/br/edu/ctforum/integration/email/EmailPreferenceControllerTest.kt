package br.edu.ctforum.integration.email

import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.NotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.put
import kotlin.test.assertEquals

/** `/me/email-preferences`: the global switch and the switch of each type (S2, criteria 1-8). */
@IntegrationTest
@Import(TestJwtConfig::class)
class EmailPreferenceControllerTest : NotificationFixture() {
    private fun read(user: TestUser) = mvc.get("/api/v1/me/email-preferences") { header("Authorization", user.auth) }

    private fun setGlobal(
        user: TestUser,
        body: String,
    ) = mvc.put("/api/v1/me/email-preferences") {
        header("Authorization", user.auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun setType(
        user: TestUser,
        type: String,
        body: String,
    ) = mvc.put("/api/v1/me/email-preferences/types/$type") {
        header("Authorization", user.auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun ResultActionsDsl.ok() = andExpect { status { isOk() } }.body()

    private fun switches(user: TestUser): Map<String, Boolean> =
        read(user).ok()["types"].associate {
            it["type"].asString() to
                it["enabled"].asBoolean()
        }

    @Test
    fun `criterion 1 - with no rows everything is on, every type listed`() {
        val body = read(user()).ok()

        assertEquals(true, body["enabled"].asBoolean())
        assertEquals(EmailType.entries.map { it.name }, body["types"].toList().map { it["type"].asString() })
        assertEquals(true, body["types"].toList().all { it["enabled"].asBoolean() })
    }

    @Test
    fun `criterion 2 - the global switch is read back`() {
        val me = user()

        assertEquals(false, setGlobal(me, """{"enabled":false}""").ok()["enabled"].asBoolean())
        assertEquals(false, read(me).ok()["enabled"].asBoolean())
        assertEquals(true, setGlobal(me, """{"enabled":true}""").ok()["enabled"].asBoolean())
        assertEquals(true, read(me).ok()["enabled"].asBoolean())
    }

    @Test
    fun `criterion 3 - one type is switched and the others stay on, a repeat keeps one row`() {
        val me = user()
        val other = user()

        val answer = setType(me, "REPLY", """{"enabled":false}""").ok()
        setType(me, "REPLY", """{"enabled":false}""").ok()

        assertEquals("REPLY", answer["type"].asString())
        assertEquals(false, answer["enabled"].asBoolean())
        assertEquals(mapOf("REPLY" to false, "MENTION" to true, "MODERATION" to true), switches(me))
        assertEquals(1, count("SELECT count(*) FROM email_type_preference WHERE sub = ?", me.sub))
        assertEquals(true, switches(other).values.all { it })
        setType(me, "REPLY", """{"enabled":true}""").ok()
        assertEquals(true, switches(me).values.all { it })
    }

    @Test
    fun `criterion 4 - the global switch off and on keeps the type switches, and a type can still be changed while it is off`() {
        val me = user()
        setType(me, "REPLY", """{"enabled":false}""").ok()

        setGlobal(me, """{"enabled":false}""").ok()
        assertEquals(false, switches(me)["REPLY"])
        setType(me, "MENTION", """{"enabled":false}""").ok()
        setGlobal(me, """{"enabled":true}""").ok()

        assertEquals(mapOf("REPLY" to false, "MENTION" to false, "MODERATION" to true), switches(me))
        assertEquals(2, count("SELECT count(*) FROM email_type_preference WHERE sub = ?", me.sub))
    }

    @Test
    fun `criterion 5 - a body without a boolean is a 400`() {
        val me = user()

        listOf("{}", """{"enabled":null}""", """{"enabled":"sim"}""", "").forEach {
            setGlobal(me, it).isProblem(400, "validation_failed")
            setType(me, "REPLY", it).isProblem(400, "validation_failed")
        }
        assertEquals(0, count("SELECT count(*) FROM email_type_preference WHERE sub = ?", me.sub))
    }

    @Test
    fun `criterion 6 - an unknown type is a 404`() {
        val me = user()

        setType(me, "NEWSLETTER", """{"enabled":false}""").isProblem(404, "email_type_not_found")
        setType(me, "reply", """{"enabled":false}""").isProblem(404, "email_type_not_found")
    }

    @Test
    fun `criterion 7 - no token is a 401`() {
        mvc.get("/api/v1/me/email-preferences").andExpect { status { isUnauthorized() } }
        mvc
            .put("/api/v1/me/email-preferences") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"enabled":false}"""
            }.andExpect { status { isUnauthorized() } }
        mvc
            .put("/api/v1/me/email-preferences/types/REPLY") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"enabled":false}"""
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `a banned user reads but does not write`() {
        val me = user()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", me.sub)

        setGlobal(me, """{"enabled":false}""").isProblem(403, "user_banned")
        setType(me, "REPLY", """{"enabled":false}""").isProblem(403, "user_banned")
        assertEquals(true, read(me).ok()["enabled"].asBoolean())
    }
}
