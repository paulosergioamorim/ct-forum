package br.edu.ctforum.integration.attachment

import br.edu.ctforum.attachment.AttachmentService
import br.edu.ctforum.attachment.internal.AttachmentCleanup
import br.edu.ctforum.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.attachment.internal.UploadResponse
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.SampleFiles
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.Uploads
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The photo of a user (plan profile S3, criteria 13-22). */
@StorageIntegrationTest
class AvatarServiceTest {
    @Autowired
    lateinit var attachments: AttachmentServiceImpl

    @Autowired
    lateinit var contract: AttachmentService

    @Autowired
    lateinit var cleanup: AttachmentCleanup

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var clock: MovableClock

    @Autowired
    lateinit var transactions: PlatformTransactionManager

    private val files by lazy { AttachmentFixture(attachments, jdbc) }

    private fun owner() = UUID.randomUUID()

    private fun upload(
        owner: UUID,
        bytes: ByteArray = SampleFiles.png(SIZE),
        declared: String = "image/png",
    ): UploadResponse {
        val upload = attachments.requestAvatarUpload(owner, declared, bytes.size.toLong())
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, bytes))
        return upload
    }

    private fun inUse(owner: UUID) =
        jdbc.queryForList(
            "SELECT id FROM attachment WHERE owner_sub = ? AND purpose = 'AVATAR' AND status = 'LINKED'",
            UUID::class.java,
            owner,
        )

    @Test
    fun `criterion 13 - a JPEG, PNG or WebP of up to 2 MiB is a pending avatar with a presigned PUT`() {
        val owner = owner()
        listOf("image/jpeg", "image/png", "image/webp").forEach {
            val upload = attachments.requestAvatarUpload(owner, it, 2L * 1024 * 1024)
            assertTrue(upload.uploadUrl.startsWith("http"))
            assertEquals("PENDING", files.statusOf(upload.id))
            assertEquals("AVATAR", jdbc.queryForObject("SELECT purpose FROM attachment WHERE id = ?", String::class.java, upload.id))
        }
    }

    @Test
    fun `criterion 14 - other types and more than 2 MiB are refused`() {
        val owner = owner()
        assertRefused(422, "attachment_type_not_allowed") { attachments.requestAvatarUpload(owner, "image/gif", 10) }
        assertRefused(422, "attachment_type_not_allowed") { attachments.requestAvatarUpload(owner, "application/pdf", 10) }
        assertRefused(422, "attachment_too_large") { attachments.requestAvatarUpload(owner, "image/png", 2L * 1024 * 1024 + 1) }
    }

    @Test
    fun `criterion 15 - confirming makes the avatar and discards the one it replaces`() {
        val owner = owner()
        val first = upload(owner)
        val firstUrl = attachments.confirmAvatar(owner)
        assertTrue(firstUrl.startsWith("http"))
        assertEquals(listOf(first.id), inUse(owner))
        val second = upload(owner)
        attachments.confirmAvatar(owner)
        assertEquals(listOf(second.id), inUse(owner))
        assertEquals("DISCARDED", files.statusOf(first.id))
        assertNotNull(jdbc.queryForObject("SELECT purge_at FROM attachment WHERE id = ?", java.time.Instant::class.java, first.id))
        assertNull(jdbc.queryForObject("SELECT purge_at FROM attachment WHERE id = ?", java.time.Instant::class.java, second.id))
    }

    @Test
    fun `criterion 16 - nothing pending, nothing stored and another type are refused`() {
        val owner = owner()
        assertRefused(404, "attachment_not_found") { attachments.confirmAvatar(owner) }
        val unsent = attachments.requestAvatarUpload(owner, "image/png", SIZE.toLong())
        assertRefused(409, "attachment_not_uploaded") { attachments.confirmAvatar(owner) }
        assertEquals("PENDING", files.statusOf(unsent.id))
        val other = owner()
        val lie = upload(other, bytes = ByteArray(SIZE) { 1 })
        assertRefused(422, "attachment_content_mismatch") { attachments.confirmAvatar(other) }
        assertEquals("DISCARDED", files.statusOf(lie.id))
    }

    @Test
    fun `an avatar id cannot be confirmed or used as a file of a post`() {
        val owner = owner()
        val avatar = upload(owner)
        assertRefused(404, "attachment_not_found") { attachments.confirm(avatar.id, owner) }
        assertEquals("PENDING", files.statusOf(avatar.id))
    }

    @Test
    fun `criterion 17 - removing discards the avatar in use, and nothing in use is not an error`() {
        val owner = owner()
        attachments.removeAvatar(owner)
        val avatar = upload(owner)
        attachments.confirmAvatar(owner)
        attachments.removeAvatar(owner)
        assertEquals("DISCARDED", files.statusOf(avatar.id))
        assertTrue(inUse(owner).isEmpty())
        assertTrue(contract.avatarUrls(listOf(owner)).isEmpty())
    }

    @Test
    fun `criterion 18 - two confirmations at once leave one avatar in use`() {
        val owner = owner()
        upload(owner)
        files.together({ attachments.confirmAvatar(owner) }, { attachments.confirmAvatar(owner) })
        assertEquals(1, inUse(owner).size)
    }

    @Test
    fun `avatarUrls answers the avatars in use of many owners and leaves out the rest`() {
        val with = owner()
        val without = owner()
        upload(with)
        attachments.confirmAvatar(with)
        val urls = contract.avatarUrls(listOf(with, without))
        assertEquals(setOf(with), urls.keys)
        assertEquals(200, Uploads.get(urls.getValue(with)).statusCode())
    }

    @Test
    fun `criterion 21 - the export lists the avatar with a url and the erasure discards it`() {
        val owner = owner()
        val avatar = upload(owner)
        attachments.confirmAvatar(owner)
        val exported = contract.exportOf(owner).single()
        assertEquals(avatar.id, exported.id)
        assertNotNull(exported.url)
        val pseudonym = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO user_profile (sub, nickname, created_at, deleted) VALUES (?, ?, now(), true)",
            pseudonym,
            "p" + pseudonym.toString().take(8),
        )
        TransactionTemplate(transactions).executeWithoutResult { contract.erase(owner, pseudonym) }
        assertEquals("DISCARDED", files.statusOf(avatar.id))
    }

    @Test
    fun `criterion 22 - an avatar in use is kept by the cleanup and is not in the quota`() {
        val owner = owner()
        val avatar = upload(owner)
        attachments.confirmAvatar(owner)
        // 2 MiB of avatar and exactly the 500 MiB quota in videos: only fits when the avatar is not counted.
        repeat(5) { attachments.requestUpload(owner, "v$it.mp4", "video/mp4", 100L * 1024 * 1024, isStaff = false) }
        clock.advance(Duration.ofDays(3))
        cleanup.run()
        assertEquals("LINKED", files.statusOf(avatar.id))
        assertEquals(listOf(avatar.id), inUse(owner))
    }

    private companion object {
        const val SIZE = 64
    }
}
