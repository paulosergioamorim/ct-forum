package br.edu.ctforum.integration.account

import br.edu.ctforum.account.internal.ExportService
import br.edu.ctforum.account.internal.IdentityResponse
import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.Uploads
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The files in the export and their download urls (plan lgpd criteria 1 and 3). */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class ExportAttachmentServiceTest {
    @Autowired
    lateinit var exports: ExportService

    @Autowired
    lateinit var attachments: AttachmentServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var clock: MovableClock

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val files by lazy { AttachmentFixture(attachments, jdbc) }
    private val categoryId by lazy { content.category() }

    private fun publish(
        author: UUID,
        file: UUID,
    ) = posts.create(categoryId, author, "Um título", "corpo", isStaff = false, attachmentIds = listOf(file)).id

    @Test
    fun `criterion 3 - a file that is on a post, ready or retained has a url of 5 minutes, and no other has one`() {
        val owner = content.user()
        val pending = files.pending(owner).id
        val ready = files.ready(owner)
        val linked = files.ready(owner).also { publish(owner, it) }
        val retained = files.ready(owner)
        moderation.removePost(UUID.randomUUID(), publish(owner, retained), "motivo")
        val discarded = files.ready(owner)
        posts.delete(publish(owner, discarded), owner)
        files.ready(content.user())

        val export = exports.export(owner, IdentityResponse(null, null, null))

        assertEquals(
            listOf(
                pending to "PENDING",
                ready to "READY",
                linked to "LINKED",
                retained to "RETAINED",
                discarded to "DISCARDED",
            ),
            export.attachments.map { it.id to it.status },
        )
        val byId = export.attachments.associateBy { it.id }
        listOf(ready, linked, retained).forEach { id ->
            val file = byId.getValue(id)
            val url = assertNotNull(file.url, "${file.status} has a url")
            assertEquals(clock.instant().plus(Duration.ofMinutes(5)), file.urlExpiresAt)
            assertTrue("X-Amz-Expires=300" in url, url)
            val download = Uploads.get(url)
            assertEquals(200, download.statusCode())
            assertEquals(file.size, download.body().size.toLong())
        }
        listOf(pending, discarded).forEach { id ->
            val file = byId.getValue(id)
            assertNull(file.url, "${file.status} has no url")
            assertNull(file.urlExpiresAt)
        }
    }
}
