package br.edu.ctforum.integration.web

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

@IntegrationTest
@Import(TestJwtConfig::class)
class HealthAndErrorsTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Test
    fun `health is public and reports UP`() {
        mvc.get("/health").andExpect {
            status { isOk() }
            jsonPath("$.status") { value("UP") }
        }
    }

    @Test
    fun `unknown route returns problem json with not_found code`() {
        mvc.get("/nope") { header("Authorization", "Bearer ${TestTokens.token()}") }.andExpect {
            status { isNotFound() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("not_found") }
        }
    }

    @Test
    fun `error bodies carry title, detail and code`() {
        mvc.get("/nope") { header("Authorization", "Bearer ${TestTokens.token()}") }.andExpect {
            jsonPath("$.status") { value(404) }
            jsonPath("$.title") { isNotEmpty() }
            jsonPath("$.detail") { isNotEmpty() }
            jsonPath("$.code") { value("not_found") }
        }
    }

    @Test
    fun `wrong method returns 405 method_not_allowed, not 500`() {
        mvc.post("/health").andExpect {
            status { isMethodNotAllowed() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("method_not_allowed") }
            header { exists("Allow") }
        }
    }

    @Test
    fun `unsupported Accept returns 406 not_acceptable, not 500`() {
        mvc.get("/health") { accept = MediaType.APPLICATION_XML }.andExpect {
            status { isNotAcceptable() }
            jsonPath("$.code") { value("not_acceptable") }
        }
    }
}
