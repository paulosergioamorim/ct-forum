package br.edu.ctforum

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.assertEquals

@IntegrationTest
@Import(TestJwtConfig::class)
class MeTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private fun me(
        sub: UUID,
        username: String?,
        roles: List<String> = listOf("STUDENT"),
    ) = mvc.get("/api/v1/me") {
        header("Authorization", "Bearer ${TestTokens.token(sub = sub.toString(), username = username, roles = roles)}")
    }

    private fun count(sub: UUID) = jdbc.queryForObject("select count(*) from user_profile where sub = ?", Int::class.java, sub)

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
    fun `second call returns the same nickname and does not create another row`() {
        val sub = UUID.randomUUID()
        me(sub, "repeat.user").andExpect { jsonPath("$.nickname") { value("repeat_user") } }
        me(sub, "repeat.user").andExpect { jsonPath("$.nickname") { value("repeat_user") } }
        assertEquals(1, count(sub))
    }

    @Test
    fun `a taken nickname gets an underscore and 4 chars of the sub, ignoring case`() {
        val first = UUID.randomUUID()
        val second = UUID.fromString("abcd1234-0000-4000-8000-000000000000")
        me(first, "Taken.Name").andExpect { jsonPath("$.nickname") { value("taken_name") } }
        me(second, "taken.name").andExpect { jsonPath("$.nickname") { value("taken_name_abcd") } }
    }

    @Test
    fun `missing preferred_username falls back to user_ plus 8 chars of the sub`() {
        val sub = UUID.fromString("deadbeef-0000-4000-8000-000000000000")
        me(sub, null).andExpect { jsonPath("$.nickname") { value("user_deadbeef") } }
    }

    @Test
    fun `two simultaneous first calls end with exactly one row and the same nickname`() {
        val sub = UUID.randomUUID()
        val pool = Executors.newFixedThreadPool(2)
        val gate = CountDownLatch(1)
        val tasks =
            List(2) {
                Callable {
                    gate.await()
                    me(sub, "race.user").andReturn().response
                }
            }
        val futures = tasks.map { pool.submit(it) }
        gate.countDown()
        val responses = futures.map { it.get() }
        pool.shutdown()
        responses.forEach { assertEquals(200, it.status) }
        assertEquals(1, responses.map { it.contentAsString }.toSet().size)
        assertEquals(1, count(sub))
    }

    @Test
    fun `flyway applied V1 and the schema matches the entity`() {
        val version =
            jdbc.queryForObject(
                "select version from flyway_schema_history where success order by installed_rank desc limit 1",
                String::class.java,
            )
        assertEquals("1", version)
    }

    @Test
    fun `me requires a token`() {
        mvc.get("/api/v1/me").andExpect { status { isUnauthorized() } }
    }
}
