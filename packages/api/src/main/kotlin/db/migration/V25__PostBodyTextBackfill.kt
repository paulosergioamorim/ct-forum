@file:Suppress("ktlint:standard:filename")

package db.migration

import br.edu.ctforum.content.internal.MarkdownImpl
import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import java.util.UUID

/**
 * Fills `post.body_text` of the posts that already exist with the reading of the application (plan markdown door 4,
 * criterion 24). `body` is not touched. Flyway takes the version from the class name.
 */
@Suppress("ClassName", "ktlint:standard:class-naming")
class V25__PostBodyTextBackfill : BaseJavaMigration() {
    override fun migrate(context: Context) {
        val markdown = MarkdownImpl()
        val connection = context.connection
        val select = connection.prepareStatement("SELECT id, body FROM post WHERE id > ? ORDER BY id LIMIT $BATCH")
        val update = connection.prepareStatement("UPDATE post SET body_text = ? WHERE id = ?")
        select.use {
            update.use {
                var after = UUID(0, 0)
                do {
                    select.setObject(1, after)
                    var read = 0
                    select.executeQuery().use { rows ->
                        while (rows.next()) {
                            after = rows.getObject(1, UUID::class.java)
                            update.setString(1, markdown.plainText(rows.getString(2)))
                            update.setObject(2, after)
                            update.addBatch()
                            read++
                        }
                    }
                    update.executeBatch()
                } while (read == BATCH)
            }
        }
    }

    private companion object {
        const val BATCH = 500
    }
}
