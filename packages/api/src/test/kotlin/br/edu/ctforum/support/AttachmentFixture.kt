package br.edu.ctforum.support

import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.assertEquals

/** Files made through the service and the storage, and a look at their rows. Not a bean, like [ContentFixture]. */
class AttachmentFixture(
    private val attachments: AttachmentServiceImpl,
    private val jdbc: JdbcTemplate,
) {
    /** A file whose upload was asked and nothing else. */
    fun pending(owner: UUID) = attachments.requestUpload(owner, "foto.png", "image/png", SIZE.toLong(), isStaff = false)

    /** A file whose bytes are in the storage and were confirmed. */
    fun ready(owner: UUID): UUID {
        val upload = pending(owner)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png(SIZE)))
        attachments.confirm(upload.id, owner)
        return upload.id
    }

    /** The status of the row, or null when there is none. */
    fun statusOf(id: UUID): String? = jdbc.queryForList("SELECT status FROM attachment WHERE id = ?", String::class.java, id).firstOrNull()

    fun keyOf(id: UUID): String =
        requireNotNull(jdbc.queryForObject("SELECT storage_key FROM attachment WHERE id = ?", String::class.java, id))

    /** Runs both calls at once while every update of an attachment is slow, so they really meet (AD-019). */
    fun together(
        first: () -> Unit,
        second: () -> Unit,
    ): List<Result<Unit>> {
        jdbc.execute(
            """
            CREATE FUNCTION slow_attachment() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN PERFORM pg_sleep(0.3); RETURN NEW; END';
            CREATE TRIGGER slow_attachment BEFORE UPDATE ON attachment FOR EACH ROW EXECUTE FUNCTION slow_attachment();
            """,
        )
        try {
            val barrier = CyclicBarrier(2)
            return Executors.newFixedThreadPool(2).use { pool ->
                listOf(first, second)
                    .map { call ->
                        pool.submit<Result<Unit>> {
                            barrier.await()
                            runCatching(call)
                        }
                    }.map { it.get() }
            }
        } finally {
            jdbc.execute("DROP TRIGGER slow_attachment ON attachment; DROP FUNCTION slow_attachment();")
        }
    }

    private companion object {
        const val SIZE = 64
    }
}
