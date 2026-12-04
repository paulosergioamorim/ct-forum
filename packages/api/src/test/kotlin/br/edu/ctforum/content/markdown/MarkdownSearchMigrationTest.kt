package br.edu.ctforum.content.markdown

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.assertEquals

/** Plan markdown criterion 24: posts written before the migration stay searchable, and their `body` is not changed. */
class MarkdownSearchMigrationTest {
    private val old = "**cálculo** [aqui](https://x.com/enderecoescondido) <b>negrito</b> `trecho`"

    private fun Connection.one(sql: String): String =
        createStatement().use { statement ->
            statement.executeQuery(sql).use {
                it.next()
                it.getString(1)
            }
        }

    @Test
    fun `existing posts are filled with the reading of the application`() {
        PostgreSQLContainer("postgres:18-alpine").use { db ->
            db.start()
            val flyway = Flyway.configure().dataSource(db.jdbcUrl, db.username, db.password)
            flyway.target("23").load().migrate()
            DriverManager.getConnection(db.jdbcUrl, db.username, db.password).use { connection ->
                val category = UUID.randomUUID()
                connection.createStatement().use {
                    it.execute("insert into category (id, name, slug) values ('$category', 'antiga', 'antiga')")
                }
                // more than one batch of the backfill
                connection
                    .prepareStatement(
                        """
                        insert into post (id, category_id, author_sub, title, body, status, created_at)
                        select uuidv7(), '$category', gen_random_uuid(), 'Antigo ' || n, ?,
                               case when n = 1 then 'DELETED_BY_AUTHOR' else 'ACTIVE' end, now()
                        from generate_series(1, 1201) n
                        """,
                    ).use {
                        it.setString(1, old)
                        it.execute()
                    }

                // a body written as free text can ask for more table cells than the parser allows
                val huge = "|".repeat(816) + "\n" + "-|".repeat(815) + "\n" + "x\n".repeat(1226) + "tabelagigante"
                connection
                    .prepareStatement(
                        """
                        insert into post (id, category_id, author_sub, title, body, created_at)
                        values (uuidv7(), '$category', gen_random_uuid(), 'Tabela', ?, now())
                        """,
                    ).use {
                        it.setString(1, huge)
                        it.execute()
                    }

                flyway.target("latest").load().migrate()

                fun matching(word: String) =
                    connection.one("select count(*) from post where search_vector @@ websearch_to_tsquery('portuguese_unaccent', '$word')")
                assertEquals("1", matching("tabelagigante"))
                assertEquals("1201", matching("calculo"))
                assertEquals("1201", matching("trecho"))
                assertEquals("1201", matching("negrito"))
                assertEquals("1", matching("1201"))
                assertEquals("0", matching("enderecoescondido"))
                assertEquals("1201", connection.one("select count(*) from post where body_text = 'cálculo aqui negrito trecho'"))
                connection.prepareStatement("select count(*) from post where body = ?").use {
                    it.setString(1, old)
                    it.executeQuery().use { rows ->
                        rows.next()
                        assertEquals(1201, rows.getInt(1))
                    }
                }
            }
        }
    }
}
