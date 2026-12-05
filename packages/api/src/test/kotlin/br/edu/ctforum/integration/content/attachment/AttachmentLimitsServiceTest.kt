package br.edu.ctforum.integration.content.attachment

import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.SampleFiles
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.Uploads
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

private const val IMAGE_MAX = 10485760L
private const val VIDEO_MAX = 104857600L
private const val QUOTA = 524288000L

/** Types, sizes, content, counts, download headers and quota (plan attachments S2, criteria 11, 12, 14, 15, 16, 18). */
@StorageIntegrationTest
class AttachmentLimitsServiceTest {
    @Autowired
    lateinit var attachments: AttachmentServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var clock: MovableClock

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private val samples =
        mapOf(
            "image/jpeg" to sample(0, byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())),
            "image/png" to SampleFiles.png(),
            "image/webp" to sample(0, "RIFF1234WEBP".toByteArray()),
            "image/gif" to sample(0, "GIF89a".toByteArray()),
            "application/pdf" to sample(0, "%PDF-1.7".toByteArray()),
            "video/mp4" to sample(4, "ftypmp42".toByteArray()),
            "video/webm" to sample(0, byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())),
        )

    private fun sample(
        offset: Int,
        bytes: ByteArray,
    ) = ByteArray(64).also { bytes.copyInto(it, offset) }

    private fun ask(
        owner: UUID,
        size: Long,
        type: String = "image/png",
        isStaff: Boolean = false,
    ) = attachments.requestUpload(owner, "arquivo", type, size, isStaff)

    private fun ready(
        owner: UUID,
        type: String = "image/png",
        fileName: String = "arquivo",
    ): UUID {
        val file = samples.getValue(type)
        val upload = attachments.requestUpload(owner, fileName, type, file.size.toLong(), isStaff = false)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, file))
        attachments.confirm(upload.id, owner)
        return upload.id
    }

    private fun publish(
        author: UUID,
        ids: List<UUID>,
    ) = posts.create(categoryId, author, "Um título", "corpo", isStaff = false, attachmentIds = ids)

    private fun statusOf(id: UUID) = jdbc.queryForObject("SELECT status FROM attachment WHERE id = ?", String::class.java, id)

    private fun rowsOf(owner: UUID): Int =
        jdbc.queryForObject("SELECT count(*) FROM attachment WHERE owner_sub = ?", Int::class.java, owner)!!

    private fun postsOf(author: UUID) = jdbc.queryForObject("SELECT count(*) FROM post WHERE author_sub = ?", Int::class.java, author)

    /** Leaves [owner] holding exactly [bytes], in files of at most 100 MiB. */
    private fun hold(
        owner: UUID,
        bytes: Long,
    ): List<UUID> =
        generateSequence(bytes) { it - VIDEO_MAX }
            .takeWhile { it > 0 }
            .map { ask(owner, minOf(it, VIDEO_MAX), "video/mp4").id }
            .toList()

    @Test
    fun `criterion 11 - every accepted type goes up and is confirmed, any other is refused`() {
        val owner = content.user()
        samples.keys.forEach { assertEquals("READY", statusOf(ready(owner, it)), it) }
        listOf("image/svg+xml", "text/html", "application/zip", "video/quicktime").forEach {
            assertRefused(422, "attachment_type_not_allowed") { ask(owner, 64, it) }
        }
        assertEquals(samples.size, rowsOf(owner))
    }

    @Test
    fun `criterion 12 - each type has its largest size`() {
        val owner = content.user()
        ask(owner, IMAGE_MAX)
        ask(owner, IMAGE_MAX, "application/pdf")
        ask(owner, VIDEO_MAX, "video/mp4")
        ask(owner, VIDEO_MAX, "video/webm")
        assertRefused(422, "attachment_too_large") { ask(owner, IMAGE_MAX + 1) }
        assertRefused(422, "attachment_too_large") { ask(owner, IMAGE_MAX + 1, "application/pdf") }
        assertRefused(422, "attachment_too_large") { ask(owner, VIDEO_MAX + 1, "video/mp4") }
        assertRefused(422, "attachment_too_large") { ask(content.user(), VIDEO_MAX + 1, "video/webm", isStaff = true) }
        assertEquals(4, rowsOf(owner))
    }

    @Test
    fun `criterion 14 - html declared as an image is refused, discarded and deleted`() {
        val owner = content.user()
        val html = "<html><script>alert(1)</script></html>".toByteArray()
        val upload = ask(owner, html.size.toLong())
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, html))

        assertRefused(422, "attachment_content_mismatch") { attachments.confirm(upload.id, owner) }

        val row = jdbc.queryForMap("SELECT status, purge_at, upload_expires_at FROM attachment WHERE id = ?", upload.id)
        assertEquals("DISCARDED", row["status"])
        assertEquals(clock.instant().truncatedTo(ChronoUnit.MICROS), (row["purge_at"] as java.sql.Timestamp).toInstant())
        assertEquals(true, (row["upload_expires_at"] as java.sql.Timestamp).toInstant().isAfter(clock.instant()))
        // The url takes bytes again only because the object is gone: with `If-None-Match: *` it would answer 412.
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, html))
        assertRefused(404, "attachment_not_found") { attachments.confirm(upload.id, owner) }
        assertRefused(422, "attachment_not_usable") { publish(owner, listOf(upload.id)) }
    }

    @Test
    fun `criterion 14 - a stored size other than the declared one is refused, discarded and deleted`() {
        val owner = content.user()
        val upload = ask(owner, 64)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
        // The signed url takes no other size, so the declaration is what moves.
        jdbc.update("UPDATE attachment SET size = 65 WHERE id = ?", upload.id)

        assertRefused(422, "attachment_content_mismatch") { attachments.confirm(upload.id, owner) }

        assertEquals("DISCARDED", statusOf(upload.id))
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
    }

    @Test
    fun `criterion 15 - five images, or one video and four images, make a post`() {
        val author = content.user()
        assertEquals(5, publish(author, List(5) { ready(author) }).attachments.size)
        val mixed = listOf(ready(author, "video/mp4")) + List(4) { ready(author) }
        assertEquals(mixed, publish(author, mixed).attachments.map { it.id })
    }

    @Test
    fun `criterion 15 - a sixth file or a second video refuses the whole creation`() {
        val author = content.user()
        val six = List(6) { ready(author) }
        assertRefused(422, "attachment_limit_exceeded") { publish(author, six) }
        val videos = listOf(ready(author, "video/mp4"), ready(author, "video/webm"))
        assertRefused(422, "attachment_limit_exceeded") { publish(author, videos) }
        assertEquals(0, postsOf(author))
        (six + videos).forEach { assertEquals("READY", statusOf(it)) }
    }

    @Test
    fun `criterion 16 - a PDF is downloaded under its name, images and videos are shown inline`() {
        val author = content.user()
        val ids =
            listOf(
                ready(author, "application/pdf", "relatório final.pdf"),
                ready(author, "image/png", "foto.png"),
                ready(author, "video/mp4", "aula.mp4"),
            )
        val (pdf, image, video) = publish(author, ids).attachments

        val download = Uploads.get(pdf.url)
        val disposition = download.headers().firstValue("Content-Disposition").orElse("")
        assertEquals(true, disposition.startsWith("attachment;"), disposition)
        assertEquals(true, "filename*=UTF-8''relat%C3%B3rio%20final.pdf" in disposition, disposition)
        assertContentEquals(samples.getValue("application/pdf"), download.body())
        listOf(image, video).forEach {
            assertEquals(
                "inline",
                Uploads
                    .get(it.url)
                    .headers()
                    .firstValue("Content-Disposition")
                    .orElse(""),
                it.fileName,
            )
        }
    }

    @Test
    fun `criterion 18 - a student fills the quota to the last byte and not beyond`() {
        val owner = content.user()
        hold(owner, QUOTA - 1000)
        val before = rowsOf(owner)
        assertRefused(422, "attachment_quota_exceeded") { ask(owner, 1001) }
        assertEquals(before, rowsOf(owner))
        ask(owner, 1000)
        assertRefused(422, "attachment_quota_exceeded") { ask(owner, 1) }
        ask(content.user(), 1001)
    }

    @Test
    fun `criterion 18 - every row counts whatever its state, until it is deleted`() {
        val owner = content.user()
        val ids = hold(owner, QUOTA)
        listOf("PENDING", "READY", "LINKED", "RETAINED", "DISCARDED").zip(ids).forEach { (status, id) ->
            jdbc.update("UPDATE attachment SET status = ? WHERE id = ?", status, id)
        }
        assertRefused(422, "attachment_quota_exceeded") { ask(owner, 1) }
        // What the cleanup does with a due file: only then are its bytes free.
        jdbc.update("DELETE FROM attachment WHERE id = ?", ids.last())
        ask(owner, VIDEO_MAX, "video/mp4")
        assertRefused(422, "attachment_quota_exceeded") { ask(owner, 1) }
    }

    @Test
    fun `criterion 18 - a moderator or an admin has no quota`() {
        val owner = content.user()
        hold(owner, QUOTA)
        ask(owner, VIDEO_MAX, "video/mp4", isStaff = true)
        assertRefused(422, "attachment_quota_exceeded") { ask(owner, 1) }
    }

    @Test
    fun `criterion 18 - of two concurrent requests that fit only one at a time, one passes`() {
        val owner = content.user()
        hold(owner, QUOTA - 1000)
        val before = rowsOf(owner)
        val barrier = CyclicBarrier(2)
        // Holds the first writer inside its transaction, so the second reads the bytes held meanwhile (AD-019).
        jdbc.execute(
            """
            CREATE FUNCTION slow_upload() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN PERFORM pg_sleep(0.5); RETURN NEW; END';
            CREATE TRIGGER slow_upload BEFORE INSERT ON attachment FOR EACH ROW EXECUTE FUNCTION slow_upload();
            """,
        )
        try {
            Executors.newFixedThreadPool(2).use { pool ->
                val results =
                    List(2) {
                        pool.submit<Result<Unit>> {
                            barrier.await()
                            runCatching { ask(owner, 1000) }.map { }
                        }
                    }.map { it.get() }
                assertEquals(1, results.count { it.isSuccess }, "$results")
                assertRefused(422, "attachment_quota_exceeded") { results.single { it.isFailure }.getOrThrow() }
            }
        } finally {
            jdbc.execute("DROP TRIGGER slow_upload ON attachment; DROP FUNCTION slow_upload();")
        }
        assertEquals(before + 1, rowsOf(owner))
    }
}
