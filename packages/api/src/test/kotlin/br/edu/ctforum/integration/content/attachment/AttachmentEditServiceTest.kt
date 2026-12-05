package br.edu.ctforum.integration.content.attachment

import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The author changing the attachments of a post (plan attachments S3, criteria 19-20). */
@StorageIntegrationTest
class AttachmentEditServiceTest {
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
    private val files by lazy { AttachmentFixture(attachments, jdbc) }
    private val categoryId by lazy { content.category() }

    private fun publish(
        author: UUID,
        ids: List<UUID>,
    ) = posts.create(categoryId, author, "Um título", "corpo", isStaff = false, attachmentIds = ids).id

    /** `createdAt` of a post comes from the movable clock, so the 15 minutes are counted on it. */
    private fun change(
        post: UUID,
        actor: UUID,
        ids: List<UUID>?,
        title: String? = null,
    ) = posts.edit(post, actor, title, null, ids)

    private fun listed(post: UUID) = posts.get(post, UUID.randomUUID()).attachments.map { it.id }

    @Test
    fun `criterion 19 - the ids sent become the whole list, in their order, and editedAt is set`() {
        val author = content.user()
        val kept = files.ready(author)
        val left = files.ready(author)
        val moved = files.ready(author)
        val post = publish(author, listOf(kept, left, moved))
        val added = files.ready(author)
        val edited = change(post, author, listOf(moved, added, kept))
        assertEquals(listOf(moved, added, kept), edited.attachments.map { it.id })
        assertEquals(listOf(moved, added, kept), listed(post))
        assertNotNull(edited.editedAt)
        assertEquals("Um título", edited.title)
        assertEquals("corpo", edited.body)
        assertEquals("DISCARDED", files.statusOf(left))
        assertEquals(
            true,
            jdbc.queryForObject("SELECT purge_at IS NOT NULL FROM attachment WHERE id = ?", Boolean::class.java, left),
        )
        assertEquals("LINKED", files.statusOf(added))
    }

    @Test
    fun `criterion 19 - an empty list removes all, and no list leaves them`() {
        val author = content.user()
        val first = files.ready(author)
        val second = files.ready(author)
        val post = publish(author, listOf(first, second))
        assertEquals(listOf(first, second), change(post, author, null, title = "Outro título").attachments.map { it.id })
        assertEquals(emptyList(), change(post, author, emptyList()).attachments)
        assertEquals(listOf("DISCARDED", "DISCARDED"), listOf(first, second).map(files::statusOf))
        assertEquals(emptyList(), listed(post))
    }

    @Test
    fun `criterion 19 - an edit with an unusable id changes nothing`() {
        val author = content.user()
        val onPost = files.ready(author)
        val takenOff = files.ready(author)
        val post = publish(author, listOf(takenOff, onPost))
        change(post, author, listOf(onPost))
        val before = jdbc.queryForObject("SELECT edited_at FROM post WHERE id = ?", java.sql.Timestamp::class.java, post)
        clock.advance(Duration.ofSeconds(1))
        val fresh = files.ready(author)
        val elsewhere = files.ready(author)
        publish(author, listOf(elsewhere))
        val others = files.ready(content.user())
        val pending = files.pending(author).id
        listOf(UUID.randomUUID(), takenOff, elsewhere, others, pending, fresh).forEach { bad ->
            assertRefused(422, "attachment_not_usable") { change(post, author, listOf(fresh, bad), title = "Não muda") }
        }
        assertEquals(listOf(onPost), listed(post))
        assertEquals("READY", files.statusOf(fresh))
        assertEquals("LINKED", files.statusOf(elsewhere))
        assertEquals("Um título", posts.get(post, author).title)
        assertEquals(before, jdbc.queryForObject("SELECT edited_at FROM post WHERE id = ?", java.sql.Timestamp::class.java, post))
    }

    @Test
    fun `criterion 20 - another user cannot change the attachments`() {
        val author = content.user()
        val id = files.ready(author)
        val post = publish(author, listOf(id))
        assertRefused(403, "not_author") { change(post, content.user(), emptyList()) }
        assertEquals("LINKED", files.statusOf(id))
        assertNull(posts.get(post, author).editedAt)
    }

    @Test
    fun `criterion 20 - the attachments change up to 15 minutes and not after`() {
        val author = content.user()
        val id = files.ready(author)
        val post = publish(author, listOf(id))
        clock.advance(Duration.ofMinutes(15))
        assertEquals(listOf(id), change(post, author, listOf(id)).attachments.map { it.id })
        clock.advance(Duration.ofSeconds(1))
        assertRefused(422, "edit_window_closed") { change(post, author, emptyList()) }
        assertEquals("LINKED", files.statusOf(id))
    }

    @Test
    fun `criterion 20 - a deleted or removed post takes no change of attachments`() {
        val author = content.user()
        val deleted = publish(author, emptyList())
        posts.delete(deleted, author)
        val removed = publish(author, emptyList())
        posts.removeByModerator(removed)
        val fresh = files.ready(author)
        listOf(deleted, removed).forEach { post -> assertRefused(409, "content_removed") { change(post, author, listOf(fresh)) } }
        assertEquals("READY", files.statusOf(fresh))
    }

    @Test
    fun `criterion 19 - of two edits at once the list is one of them, never both`() {
        val author = content.user()
        val post = publish(author, emptyList())
        val first = files.ready(author)
        val second = files.ready(author)
        val results = files.together({ change(post, author, listOf(first)) }, { change(post, author, listOf(second)) })
        assertTrue(results.all { it.isSuccess }, "$results")
        val left = listed(post)
        assertEquals(1, left.size)
        val other = listOf(first, second).single { it != left.single() }
        assertEquals("DISCARDED", files.statusOf(other))
    }
}
