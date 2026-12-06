package br.edu.ctforum.integration.moderation

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.Connection
import java.sql.DriverManager
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.assertEquals

/** Plan lgpd criterion 28: content removed before the migration takes its removal time from the moderation record. */
class RemovalTimeMigrationTest {
    private fun Connection.run(sql: String) {
        createStatement().use { it.execute(sql) }
    }

    private fun Connection.removedAt(
        table: String,
        id: UUID,
    ): Instant? =
        createStatement().use { statement ->
            statement.executeQuery("SELECT removed_at FROM $table WHERE id = '$id'").use {
                it.next()
                it.getObject(1, OffsetDateTime::class.java)?.toInstant()
            }
        }

    @Test
    fun `existing removals take their time from the moderation record, and nothing else takes one`() {
        PostgreSQLContainer("postgres:18-alpine").use { db ->
            db.start()
            val flyway = Flyway.configure().dataSource(db.jdbcUrl, db.username, db.password)
            flyway.target("32").load().migrate()
            DriverManager.getConnection(db.jdbcUrl, db.username, db.password).use { connection ->
                val category = UUID.randomUUID()
                connection.run("INSERT INTO category (id, name, slug) VALUES ('$category', 'antiga', 'antiga')")

                fun post(status: String) =
                    UUID.randomUUID().also {
                        connection.run(
                            """
                            INSERT INTO post (id, category_id, author_sub, title, body, status, created_at)
                            VALUES ('$it', '$category', gen_random_uuid(), 'Antigo', 'corpo', '$status', now())
                            """,
                        )
                    }

                fun comment(
                    on: UUID,
                    status: String,
                ) = UUID.randomUUID().also {
                    connection.run(
                        """
                        INSERT INTO comment (id, post_id, root_id, depth, author_sub, body, status, created_at)
                        VALUES ('$it', '$on', '$it', 1, gen_random_uuid(), 'corpo', '$status', now())
                        """,
                    )
                }

                fun record(
                    action: String,
                    type: String,
                    target: UUID,
                    at: String,
                ) = connection.run(
                    """
                    INSERT INTO moderation_action (id, actor_sub, action, target_type, target_id, reason, created_at)
                    VALUES (gen_random_uuid(), gen_random_uuid(), '$action', '$type', '$target', 'motivo', '$at')
                    """,
                )

                val removedPost = post("REMOVED_BY_MODERATOR")
                val activePost = post("ACTIVE")
                val deletedPost = post("DELETED_BY_AUTHOR")
                val removedComment = comment(activePost, "REMOVED_BY_MODERATOR")
                val activeComment = comment(activePost, "ACTIVE")
                record("REMOVE_POST", "POST", removedPost, "2026-01-02T03:04:05.123456Z")
                record("REMOVE_COMMENT", "COMMENT", removedComment, "2026-02-03T04:05:06.654321Z")
                record("BAN", "USER", UUID.randomUUID(), "2026-03-01T00:00:00Z")

                flyway.target("latest").load().migrate()

                assertEquals(Instant.parse("2026-01-02T03:04:05.123456Z"), connection.removedAt("post", removedPost))
                assertEquals(Instant.parse("2026-02-03T04:05:06.654321Z"), connection.removedAt("comment", removedComment))
                assertEquals(null, connection.removedAt("post", activePost))
                assertEquals(null, connection.removedAt("post", deletedPost))
                assertEquals(null, connection.removedAt("comment", activeComment))
            }
        }
    }
}
