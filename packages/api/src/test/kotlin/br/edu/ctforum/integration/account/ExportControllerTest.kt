package br.edu.ctforum.integration.account

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.util.UUID
import kotlin.test.assertEquals

/** `GET /api/v1/me/export` over HTTP (plan lgpd criteria 1 and 4, and the `Surface` row). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ExportControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }

    private fun export(token: String) = mvc.get("/api/v1/me/export") { header("Authorization", "Bearer $token") }

    @Test
    fun `criteria 1 and 4 - the export answers 200 with the identity of the token, the data and its origin`() {
        val sub = content.user("exp_${UUID.randomUUID().toString().take(8)}")
        val post = content.publish(content.category(), "Meu título", "meu corpo", sub)
        val token = TestTokens.token(sub = sub.toString(), username = "ana", name = "Ana Souza", email = "ana@uni.edu.br")

        export(token).andExpect {
            status { isOk() }
            content { contentTypeCompatibleWith("application/json") }
            jsonPath("$.generatedAt") { exists() }
            jsonPath("$.identity.name") { value("Ana Souza") }
            jsonPath("$.identity.email") { value("ana@uni.edu.br") }
            jsonPath("$.identity.username") { value("ana") }
            jsonPath("$.profile.nickname") { exists() }
            jsonPath("$.posts[0].id") { value(post.toString()) }
            jsonPath("$.posts[0].title") { value("Meu título") }
            jsonPath("$.posts[0].body") { value("meu corpo") }
            jsonPath("$.posts[0].status") { value("ACTIVE") }
            jsonPath("$.posts[0].createdAt") { exists() }
            listOf("comments", "votes", "attachments", "reports", "notifications", "moderationActions").forEach {
                jsonPath("$.$it") { isEmpty() }
            }
            jsonPath("$.sections.length()") { value(10) }
            jsonPath("$.sections[0].section") { value("identity") }
            jsonPath("$.sections[0].source") { isNotEmpty() }
            jsonPath("$.sections[0].purpose") { isNotEmpty() }
        }
    }

    @Test
    fun `criterion 1 - a claim the token does not carry is null, and reading creates no profile`() {
        val sub = UUID.randomUUID()

        export(TestTokens.token(sub = sub.toString(), username = null)).andExpect {
            status { isOk() }
            jsonPath("$.identity.name") { value(null) }
            jsonPath("$.identity.email") { value(null) }
            jsonPath("$.identity.username") { value(null) }
            jsonPath("$.profile") { value(null) }
            jsonPath("$.posts") { isEmpty() }
        }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
    }

    @Test
    fun `a banned user may export, and without a token the answer is 401`() {
        val sub = content.user()
        profiles.ban(sub)

        export(TestTokens.token(sub = sub.toString())).andExpect {
            status { isOk() }
            jsonPath("$.profile.bannedAt") { isNotEmpty() }
        }
        mvc.get("/api/v1/me/export").andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }
}
