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
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.TestPropertySource
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Objects that no row names (plan attachments door 5). A context of its own: the age of an object is told by the storage,
 * so the clock must not have been moved far ahead by other suites.
 */
@StorageIntegrationTest
@TestPropertySource(properties = ["forum.test.context=strays"])
class AttachmentStrayServiceTest {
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

    private fun moveTo(instant: Instant) = clock.advance(Duration.between(clock.instant(), instant))

    @Test
    fun `criterion 14 - an upload that ends after its row is gone is deleted once it is 24 hours old, and no file in use is`() {
        val owner = content.user()
        val kept = files.ready(owner)
        val post = posts.create(content.category(), owner, "Um título", "corpo", isStaff = false, attachmentIds = listOf(kept)).id
        val late = files.pending(owner)
        val key = files.keyOf(late.id)
        clock.advance(Duration.ofHours(25))
        cleanup.run()
        assertNull(files.statusOf(late.id))
        // The signature goes by the system time, so the url still works: the same as a slow upload ending now.
        assertEquals(200, Uploads.put(late.uploadUrl, late.uploadHeaders, SampleFiles.png()))
        val written = Instant.now()

        moveTo(written.plus(Duration.ofHours(23)))
        cleanup.run()
        assertNotNull(storage.sizeOf(key))

        moveTo(written.plus(Duration.ofHours(25)))
        cleanup.run()
        assertNull(storage.sizeOf(key))
        assertNotNull(storage.sizeOf(files.keyOf(kept)))
        assertEquals(1, posts.get(post, owner).attachments.size)
    }
}
