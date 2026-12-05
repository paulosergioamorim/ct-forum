package br.edu.ctforum.integration.content.attachment

import br.edu.ctforum.content.attachment.internal.AttachmentCleanup
import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.attachment.internal.ObjectStorage
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.SampleFiles
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.Uploads
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val QUOTA = 524288000L
private const val VIDEO_MAX = 104857600L

/** Rules that need the limits together with the edit or the cleanup (plan attachments criteria 14, 15 and 18). */
@StorageIntegrationTest
class AttachmentCombinedServiceTest {
    @Autowired
    lateinit var attachments: AttachmentServiceImpl

    @Autowired
    lateinit var cleanup: AttachmentCleanup

    @Autowired
    lateinit var storage: ObjectStorage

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
    private val files by lazy { AttachmentFixture(attachments, jdbc) }
    private val categoryId by lazy { content.category() }

    private fun video(owner: UUID): UUID {
        val file = ByteArray(64).also { "ftypmp42".toByteArray().copyInto(it, 4) }
        val upload = attachments.requestUpload(owner, "aula.mp4", "video/mp4", file.size.toLong(), isStaff = false)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, file))
        attachments.confirm(upload.id, owner)
        return upload.id
    }

    private fun publish(
        author: UUID,
        ids: List<UUID>,
    ) = posts.create(categoryId, author, "Um título", "corpo", isStaff = false, attachmentIds = ids).id

    private fun edit(
        post: UUID,
        author: UUID,
        ids: List<UUID>,
    ) = posts.edit(post, author, null, null, ids)

    private fun idsOf(
        post: UUID,
        viewer: UUID,
    ) = posts.get(post, viewer).attachments.map { it.id }

    @Test
    fun `criterion 15 - an edit that would leave six files or two videos changes nothing`() {
        val author = content.user()
        val kept = List(4) { files.ready(author) } + video(author)
        val post = publish(author, kept)
        val extra = files.ready(author)
        val secondVideo = video(author)

        assertRefused(422, "attachment_limit_exceeded") { edit(post, author, kept + extra) }
        assertRefused(422, "attachment_limit_exceeded") { edit(post, author, kept.drop(1) + secondVideo) }

        assertEquals(kept, idsOf(post, author))
        assertNull(posts.get(post, author).editedAt)
        assertEquals("READY", files.statusOf(extra))
        assertEquals("READY", files.statusOf(secondVideo))
    }

    @Test
    fun `criterion 15 - an edit may swap all five files, or the video, because what leaves does not count`() {
        val author = content.user()
        val post = publish(author, List(4) { files.ready(author) } + video(author))
        val fresh = List(4) { files.ready(author) } + video(author)

        edit(post, author, fresh)

        assertEquals(fresh, idsOf(post, author))
    }

    @Test
    fun `criterion 14 - an upload to the same url after a rejection leaves no object once the cleanup ran`() {
        val owner = content.user()
        val html = "<html>".toByteArray().copyOf(64)
        val upload = attachments.requestUpload(owner, "foto.png", "image/png", 64, isStaff = false)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, html))
        assertRefused(422, "attachment_content_mismatch") { attachments.confirm(upload.id, owner) }
        val key = files.keyOf(upload.id)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))

        // The url still works, so the row that remembers the object stays.
        cleanup.run()
        assertEquals("DISCARDED", files.statusOf(upload.id))

        clock.advance(Duration.ofMinutes(5).plusSeconds(1))
        cleanup.run()
        assertNull(files.statusOf(upload.id))
        assertNull(storage.sizeOf(key))
    }

    @Test
    fun `criterion 18 - after the cleanup deletes a file its bytes can be used again`() {
        val owner = content.user()
        repeat(5) { attachments.requestUpload(owner, "aula.mp4", "video/mp4", VIDEO_MAX, isStaff = false) }
        assertEquals(QUOTA, 5 * VIDEO_MAX)
        assertRefused(422, "attachment_quota_exceeded") {
            attachments.requestUpload(owner, "foto.png", "image/png", 1, isStaff = false)
        }

        clock.advance(Duration.ofHours(24).plusSeconds(1))
        cleanup.run()

        attachments.requestUpload(owner, "foto.png", "image/png", 1, isStaff = false)
    }
}
