package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get

/** With the docs on, as `bootRun` and the tests run them, a stranger reads them (criterion 6 of security-hardening). */
@IntegrationTest
class DocsOnTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Test
    fun `criterion 6 - with the docs on they answer without a token`() {
        mvc.get("/v3/api-docs").andExpect { status { isOk() } }
        mvc.get("/docs").andExpect { status { isOk() } }
    }
}
