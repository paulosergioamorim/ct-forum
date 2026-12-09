package br.edu.ctforum.integration.content.post

import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Connection
import java.util.UUID
import kotlin.test.assertContains
import kotlin.test.assertFalse

/**
 * The first page of a category feed is the "after the keyset" statement with a keyset larger than any row. Its plan
 * must still walk the index of the order, with no sort step (criteria 4, 8 and 12). Sequential scans are off so the
 * planner shows which index it can use, whatever the size of the test table.
 */
@IntegrationTest
class PostFeedPlanTest {
    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val category = UUID.randomUUID()

    private fun planOf(sql: String): String {
        val plan =
            jdbc.execute { connection: Connection ->
                connection.createStatement().use { statement ->
                    statement.execute("SET enable_seqscan = off")
                    val rows = statement.executeQuery("EXPLAIN $sql")
                    generateSequence { if (rows.next()) rows.getString(1) else null }.joinToString("\n")
                }
            }
        return plan.orEmpty()
    }

    @Test
    fun `criterion 4 - the first page of the new feed of a category reads post_category_new_idx without a sort`() {
        val plan =
            planOf(
                """
                SELECT * FROM post
                WHERE category_id = '$category' AND status = 'ACTIVE' AND id < '${UUID(-1L, -1L)}'
                ORDER BY id DESC LIMIT 21
                """,
            )
        assertContains(plan, "post_category_new_idx")
        assertFalse(plan.contains("Sort"), plan)
    }

    @Test
    fun `criterion 8 - the first page of the top feed of a category reads post_category_top_idx without a sort`() {
        val plan =
            planOf(
                """
                SELECT * FROM post
                WHERE category_id = '$category' AND status = 'ACTIVE' AND created_at >= now()
                    AND (score < ${Int.MAX_VALUE} OR (score = ${Int.MAX_VALUE} AND id < '${UUID(-1L, -1L)}'))
                ORDER BY score DESC, id DESC LIMIT 21
                """,
            )
        assertContains(plan, "post_category_top_idx")
        assertFalse(plan.contains("Sort"), plan)
    }

    @Test
    fun `criterion 12 - the first page of the hot feed of a category reads post_category_hot_idx without a sort`() {
        val plan =
            planOf(
                """
                SELECT * FROM post
                WHERE category_id = '$category' AND status = 'ACTIVE'
                    AND (hot_rank < ${Double.MAX_VALUE} OR (hot_rank = ${Double.MAX_VALUE} AND id < '${UUID(-1L, -1L)}'))
                ORDER BY hot_rank DESC, id DESC LIMIT 21
                """,
            )
        assertContains(plan, "post_category_hot_idx")
        assertFalse(plan.contains("Sort"), plan)
    }
}
