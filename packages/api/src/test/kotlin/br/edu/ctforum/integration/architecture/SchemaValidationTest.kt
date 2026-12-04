package br.edu.ctforum.integration.architecture

import br.edu.ctforum.ForumApiApplication
import org.junit.jupiter.api.Test
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Plan criterion 20: the application refuses to start when the schema does not match the entities. */
class SchemaValidationTest {
    @Test
    fun `application fails to start when the database schema is missing`() {
        PostgreSQLContainer("postgres:18-alpine").use { empty ->
            empty.start()
            val failure =
                assertFailsWith<Exception> {
                    SpringApplicationBuilder(ForumApiApplication::class.java)
                        .web(WebApplicationType.SERVLET)
                        // Command-line arguments outrank application.yaml (default properties would not).
                        .run(
                            "--server.port=0",
                            "--spring.datasource.url=${empty.jdbcUrl}",
                            "--spring.datasource.username=${empty.username}",
                            "--spring.datasource.password=${empty.password}",
                            "--spring.flyway.enabled=false", // no migrations: Hibernate validation must reject the empty schema
                            "--spring.security.oauth2.resourceserver.jwt.issuer-uri=http://localhost:1/realms/none",
                        )
                }
            val reasons = generateSequence<Throwable>(failure) { it.cause }.mapNotNull { it.message }.joinToString(" | ")
            // Hibernate names whichever entity table it checks first, so the test no longer pins `user_profile`.
            assertTrue(
                "Schema validation: missing table" in reasons,
                "startup must fail on the missing table, not for another reason: $reasons",
            )
        }
    }
}
