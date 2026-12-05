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
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.time.Duration
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** `AttachmentService` and the attachments of a post (plan attachments S1, criteria 1-9). */
@StorageIntegrationTest
class AttachmentServiceTest {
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

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private fun ask(
        owner: UUID,
        size: Int = 64,
        type: String = "image/png",
    ) = attachments.requestUpload(owner, "foto.png", type, size.toLong(), isStaff = false)

    private fun ready(owner: UUID): UUID {
        val file = SampleFiles.png()
        val upload = ask(owner, file.size)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, file))
        attachments.confirm(upload.id, owner)
        return upload.id
    }

    private fun publish(
        author: UUID,
        ids: List<UUID>,
        body: String = "corpo",
    ) = posts.create(categoryId, author, "Um título", body, isStaff = false, attachmentIds = ids)

    private fun statusOf(id: UUID) = jdbc.queryForObject("SELECT status FROM attachment WHERE id = ?", String::class.java, id)

    private fun postsOf(author: UUID) = jdbc.queryForObject("SELECT count(*) FROM post WHERE author_sub = ?", Int::class.java, author)

    @Test
    fun `criterion 1 - the upload url takes the bytes with the two headers and expires in 5 minutes`() {
        val owner = content.user()
        val upload = ask(owner)
        assertEquals(mapOf("Content-Type" to "image/png", "If-None-Match" to "*"), upload.uploadHeaders)
        assertEquals(clock.instant().plus(Duration.ofMinutes(5)).truncatedTo(ChronoUnit.MICROS), upload.expiresAt)
        assertEquals(true, "X-Amz-Expires=300" in upload.uploadUrl)
        assertEquals("PENDING", statusOf(upload.id))
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
    }

    @Test
    fun `criterion 1 - the url takes no other size, no other type and no second upload`() {
        val upload = ask(content.user())
        assertEquals(403, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png(65)))
        assertEquals(403, Uploads.put(upload.uploadUrl, upload.uploadHeaders + ("Content-Type" to "text/html"), SampleFiles.png()))
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
        assertEquals(412, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
    }

    @Test
    fun `criterion 2 - confirming marks the file ready, and again is accepted`() {
        val owner = content.user()
        val id = ready(owner)
        assertEquals("READY", statusOf(id))
        assertEquals("foto.png", attachments.confirm(id, owner).fileName)
        publish(owner, listOf(id))
        assertEquals(64, attachments.confirm(id, owner).size)
        assertEquals("LINKED", statusOf(id))
    }

    @Test
    fun `criterion 3 - confirming before the bytes arrive is 409 and the file stays pending`() {
        val owner = content.user()
        val upload = ask(owner)
        assertRefused(409, "attachment_not_uploaded") { attachments.confirm(upload.id, owner) }
        assertEquals("PENDING", statusOf(upload.id))
    }

    @Test
    fun `criterion 4 - an absent attachment and someone else's are not found`() {
        val upload = ask(content.user())
        assertRefused(404, "attachment_not_found") { attachments.confirm(upload.id, content.user()) }
        assertRefused(404, "attachment_not_found") { attachments.confirm(UUID.randomUUID(), content.user()) }
    }

    @Test
    fun `criterion 5 - a post carries its attachments in the order sent, with an empty body too`() {
        val author = content.user()
        val first = ready(author)
        val second = ready(author)
        val created = publish(author, listOf(second, first), body = "")
        assertEquals(listOf(second, first), created.attachments.map { it.id })
        assertEquals(listOf(second, first), posts.get(created.id, content.user()).attachments.map { it.id })
    }

    @Test
    fun `criterion 6 - one unusable id refuses the whole creation`() {
        val author = content.user()
        val mine = ready(author)
        val pending = ask(author).id
        val others = ready(content.user())
        val used = ready(author)
        publish(author, listOf(used))
        val before = postsOf(author)
        listOf(UUID.randomUUID(), pending, others, used, mine).forEach { bad ->
            assertRefused(422, "attachment_not_usable") { publish(author, listOf(mine, bad)) }
        }
        assertEquals(before, postsOf(author))
        assertEquals("READY", statusOf(mine))
    }

    @Test
    fun `criterion 6 - the same file in two concurrent creations goes to exactly one post`() {
        val author = content.user()
        val id = ready(author)
        val barrier = CyclicBarrier(2)
        // Holds the first writer inside its transaction, so the second really meets it (AD-019).
        jdbc.execute(
            """
            CREATE FUNCTION slow_link() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN PERFORM pg_sleep(0.3); RETURN NEW; END';
            CREATE TRIGGER slow_link BEFORE UPDATE ON attachment FOR EACH ROW EXECUTE FUNCTION slow_link();
            """,
        )
        try {
            Executors.newFixedThreadPool(2).use { pool ->
                val results =
                    List(2) {
                        pool.submit<Result<Unit>> {
                            barrier.await()
                            runCatching { publish(author, listOf(id)) }.map { }
                        }
                    }.map { it.get() }
                assertEquals(1, results.count { it.isSuccess })
            }
        } finally {
            jdbc.execute("DROP TRIGGER slow_link ON attachment; DROP FUNCTION slow_link();")
        }
        assertEquals(1, postsOf(author))
    }

    @Test
    fun `criterion 7 - the reader downloads with the signed url, and nobody without the signature`() {
        val author = content.user()
        val post = publish(author, listOf(ready(author)))
        val file = posts.get(post.id, content.user()).attachments.single()
        assertEquals(clock.instant().plus(Duration.ofMinutes(5)).truncatedTo(ChronoUnit.MICROS), file.urlExpiresAt)
        assertEquals(true, "X-Amz-Expires=300" in file.url)
        assertContentEquals(SampleFiles.png(), Uploads.get(file.url).body())
        assertEquals(403, Uploads.get(file.url.substringBefore('?')).statusCode())
    }

    @Test
    fun `criterion 8 - a post that is not active shows no attachment`() {
        val author = content.user()
        val deleted = publish(author, listOf(ready(author))).id
        posts.delete(deleted, author)
        assertEquals(emptyList(), posts.get(deleted, author).attachments)
        val removed = publish(author, listOf(ready(author))).id
        posts.removeByModerator(removed)
        assertEquals(emptyList(), posts.get(removed, author).attachments)
    }

    @Test
    fun `criterion 9 - reading a post with 5 attachments costs the statements of a post with 1`() {
        val author = content.user()
        val one = publish(author, listOf(ready(author))).id
        val five = publish(author, List(5) { ready(author) }).id
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        val costs =
            listOf(one, five).map {
                stats.clear()
                posts.get(it, author)
                stats.prepareStatementCount
            }
        assertEquals(costs[0], costs[1])
    }
}
