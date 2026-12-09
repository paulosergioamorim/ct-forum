package br.edu.ctforum.integration.content.comment

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentResponse
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** `CommentService`: the tree, its pages and its states (criteria 24-30). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentServiceTest {
    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private fun add(
        postId: UUID,
        text: String = "comentário",
        parentId: UUID? = null,
        author: UUID = content.user(),
    ): UUID = comments.create(postId, author, text, parentId, isStaff = false).id

    /** A fresh post, so each test owns its tree. */
    private fun newPost() = content.publish(categoryId, title = "Post de teste")

    /** A chain of [levels] comments, each replying to the previous; returns the ids from level 1 down. */
    private fun chain(
        postId: UUID,
        levels: Int,
    ): List<UUID> {
        val ids = mutableListOf<UUID>()
        repeat(levels) { ids += add(postId, "nível ${it + 1}", ids.lastOrNull()) }
        return ids
    }

    private fun page(
        postId: UUID,
        cursor: String? = null,
        limit: Int? = null,
    ) = comments.list(postId, content.user(), cursor, limit)

    private fun List<CommentResponse>.ids() = map { it.id }

    private val CommentResponse.children get() = requireNotNull(replies)

    private fun setStatus(
        id: UUID,
        status: String,
    ) = jdbc.update("UPDATE comment SET status = ? WHERE id = ?", status, id)

    @Test
    fun `criterion 24 - a reply has the depth of its parent plus one and keeps the root of the tree`() {
        val postId = newPost()
        val ids = chain(postId, 3)
        for ((index, id) in ids.withIndex()) {
            val row = jdbc.queryForMap("SELECT depth, parent_id, root_id FROM comment WHERE id = ?", id)
            assertEquals(index + 1, (row["depth"] as Number).toInt())
            assertEquals(if (index == 0) null else ids[index - 1], row["parent_id"])
            assertEquals(ids[0], row["root_id"])
        }
        val reply = comments.create(postId, content.user(), "r", ids[1], isStaff = false)
        assertEquals(3, reply.depth)
        assertEquals(ids[1], reply.parentId)
    }

    @Test
    fun `criterion 24 - ids of comments follow creation order, which the cursor relies on`() {
        val postId = newPost()
        val ids = List(5) { add(postId, "c$it") }
        assertEquals(ids.sorted(), ids)
    }

    @Test
    fun `criterion 26 - a parent that does not exist is 404 comment_not_found`() {
        val postId = newPost()
        assertRefused(404, "comment_not_found") { add(postId, "órfão", UUID.randomUUID()) }
    }

    @Test
    fun `criterion 26 - a parent of another post is 404 comment_not_found and nothing is stored`() {
        val postA = newPost()
        val postB = newPost()
        val inA = add(postA, "em A")
        assertRefused(404, "comment_not_found") { add(postB, "cruzado", inA) }
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comment WHERE post_id = ?", Int::class.java, postB))
    }

    @Test
    fun `criterion 26 - a parent at level 5 gives depth 6, a parent at level 6 gives 422 max_depth_exceeded`() {
        val postId = newPost()
        val ids = chain(postId, 5)
        val sixth = comments.create(postId, content.user(), "nível 6", ids[4], isStaff = false)
        assertEquals(6, sixth.depth)
        assertRefused(422, "max_depth_exceeded") { add(postId, "nível 7", sixth.id) }
        assertEquals(6, jdbc.queryForObject("SELECT count(*) FROM comment WHERE post_id = ?", Int::class.java, postId))
    }

    @Test
    fun `criterion 27 - an unknown post is 404 post_not_found`() {
        assertRefused(404, "post_not_found") { add(UUID.randomUUID(), "no vazio") }
    }

    @Test
    fun `criterion 27 - a deleted or removed post is 409 content_removed`() {
        for (status in listOf("DELETED_BY_AUTHOR", "REMOVED_BY_MODERATOR")) {
            val postId = newPost()
            jdbc.update("UPDATE post SET status = ? WHERE id = ?", status, postId)
            assertRefused(409, "content_removed") { add(postId, "tarde demais") }
        }
    }

    @Test
    fun `criterion 27 - a deleted or removed parent is 409 content_removed, an active one is fine`() {
        val postId = newPost()
        val parent = add(postId, "pai")
        add(postId, "filho", parent)
        for (status in listOf("DELETED_BY_AUTHOR", "REMOVED_BY_MODERATOR")) {
            setStatus(parent, status)
            assertRefused(409, "content_removed") { add(postId, "filho", parent) }
        }
    }

    @Test
    fun `criterion 28 - roots come oldest first, each with its whole subtree oldest first, with author nicknames`() {
        val postId = newPost()
        val ana = content.user("ana")
        val beto = content.user("beto")
        val r1 = add(postId, "raiz 1", author = ana)
        val r2 = add(postId, "raiz 2", author = beto)
        val a = add(postId, "r1 filho a", r1, beto)
        val b = add(postId, "r1 filho b", r1, ana)
        val a1 = add(postId, "a neto", a, ana)
        val r2a = add(postId, "r2 filho", r2, ana)
        val a1x = add(postId, "a bisneto", a1, beto)
        val late = add(postId, "r1 filho c", r1, beto)

        val items = page(postId).items
        assertEquals(listOf(r1, r2), items.ids())
        val first = items[0]
        val child = first.children[0]
        assertEquals(listOf(a, b, late), first.children.ids())
        assertEquals(listOf(a1), child.children.ids())
        assertEquals(listOf(a1x), child.children[0].children.ids())
        assertEquals(emptyList(), first.children[1].children)
        assertEquals(listOf(r2a), items[1].children.ids())
        assertEquals(listOf(1, 2, 3, 4), listOf(first, child, child.children[0], child.children[0].children[0]).map { it.depth })
        assertEquals("ana", first.author?.nickname)
        assertEquals("beto", child.author?.nickname)
        assertEquals(r1, child.parentId)
    }

    @Test
    fun `criterion 28 - only the comments of the asked post are listed`() {
        val postA = newPost()
        val postB = newPost()
        val inA = add(postA, "em A")
        add(postB, "em B")
        assertEquals(listOf(inA), page(postA).items.ids())
    }

    @Test
    fun `criterion 28 - 25 roots with limit 20 give 20 then 5, without repeating or skipping`() {
        val postId = newPost()
        val roots = List(25) { add(postId, "raiz $it") }
        // A reply must not count as a root nor shift the pagination.
        add(postId, "resposta", roots[3])

        val first = page(postId, limit = 20)
        assertEquals(roots.take(20), first.items.ids())
        assertNotNull(first.nextCursor)
        val second = page(postId, first.nextCursor, 20)
        assertEquals(roots.drop(20), second.items.ids())
        assertNull(second.nextCursor)
        // Default page size is 20.
        assertEquals(20, page(postId).items.size)
    }

    @Test
    fun `criterion 28 - a page that ends exactly on the last root has no next cursor`() {
        val postId = newPost()
        val roots = List(3) { add(postId, "raiz $it") }
        val all = page(postId, limit = 3)
        assertEquals(roots, all.items.ids())
        assertNull(all.nextCursor)
        val partial = page(postId, limit = 2)
        assertEquals(roots.take(2), partial.items.ids())
        assertEquals(listOf(roots[2]), page(postId, partial.nextCursor, 2).items.ids())
    }

    @Test
    fun `criterion 28 - the service refuses a limit outside 1 to 50 and an unknown post`() {
        val postId = newPost()
        for (bad in listOf(0, -1, 51)) assertRefused(400, "validation_failed") { page(postId, limit = bad) }
        assertRefused(404, "post_not_found") { page(UUID.randomUUID()) }
    }

    @Test
    fun `criterion 28 - a tampered cursor is 400 invalid_cursor`() {
        val postId = newPost()
        val url = { text: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray()) }
        val id = UUID.randomUUID()
        val bad = listOf("%%%", "abc", url("hello"), "", url("$id"), url("notifications:$id"), url("top:3:$id"), url("comments:3:$id"))
        for (cursor in bad) {
            assertRefused(400, "invalid_cursor") { page(postId, cursor) }
        }
    }

    @Test
    fun `criterion 29 - a deleted or removed comment keeps its place, replies and score with no body or author`() {
        for (status in listOf("DELETED_BY_AUTHOR", "REMOVED_BY_MODERATOR")) {
            val postId = newPost()
            val before = add(postId, "antes")
            val root = add(postId, "vai sumir")
            val child = add(postId, "resposta", root)
            val grandchild = add(postId, "neta", child)
            val after = add(postId, "depois")
            jdbc.update("UPDATE comment SET score = 7 WHERE id = ?", child)
            setStatus(child, status)

            val items = page(postId).items
            assertEquals(listOf(before, root, after), items.ids())
            val placeholder = items[1].children[0]
            assertEquals(child, placeholder.id)
            assertEquals(2, placeholder.depth)
            assertEquals(root, placeholder.parentId)
            assertEquals(status, placeholder.status.name)
            assertNull(placeholder.body)
            assertNull(placeholder.author)
            assertEquals(7, placeholder.score)
            assertEquals(listOf(grandchild), placeholder.children.ids())
            assertEquals("neta", placeholder.children[0].body)
            // The siblings around it are untouched.
            assertEquals("vai sumir", items[1].body)
        }
    }

    @Test
    fun `criterion 29 - a placeholder root also keeps its replies`() {
        val postId = newPost()
        val root = add(postId, "raiz apagada")
        add(postId, "resposta", root)
        setStatus(root, "DELETED_BY_AUTHOR")
        val item = page(postId).items[0]
        assertEquals(root, item.id)
        assertNull(item.body)
        assertNull(item.author)
        assertEquals(1, item.children.size)
    }

    @Test
    fun `criterion 30 - someone who is not the author gets not_author on edit and delete`() {
        val id = add(newPost(), "meu")
        val other = content.user()
        assertRefused(403, "not_author") { comments.edit(id, other, "invadido") }
        assertRefused(403, "not_author") { comments.delete(id, other) }
    }

    @Test
    fun `criterion 30 - a comment that is not active is 409 content_removed for its author, on edit and delete`() {
        val postId = newPost()
        val author = content.user()
        val gone = add(postId, "já apagado", author = author)
        comments.delete(gone, author)
        assertRefused(409, "content_removed") { comments.edit(gone, author, "volta") }
        assertRefused(409, "content_removed") { comments.delete(gone, author) }

        val removed = add(postId, "removido", author = author)
        setStatus(removed, "REMOVED_BY_MODERATOR")
        assertRefused(409, "content_removed") { comments.edit(removed, author, "volta") }
        assertRefused(409, "content_removed") { comments.delete(removed, author) }
    }

    private fun age(
        table: String,
        id: UUID,
        minutes: Int,
        seconds: Double = 0.0,
    ) = jdbc.update("UPDATE $table SET created_at = now() - make_interval(mins => ?, secs => ?) WHERE id = ?", minutes, seconds, id)

    @Test
    fun `criterion 3 - comments follow the same window`() {
        val author = content.user()
        val inside = add(newPost(), "texto", author = author)
        age("comment", inside, 14, 50.0)
        comments.edit(inside, author, "novo")

        val outside = add(newPost(), "texto", author = author)
        age("comment", outside, 16)
        assertRefused(422, "edit_window_closed") { comments.edit(outside, author, "novo") }
        assertEquals("texto", jdbc.queryForObject("SELECT body FROM comment WHERE id = ?", String::class.java, outside))
        assertNull(jdbc.queryForObject("SELECT edited_at FROM comment WHERE id = ?", java.sql.Timestamp::class.java, outside))
    }

    @Test
    fun `criterion 4 - deleting a two day old comment is allowed`() {
        val author = content.user()
        val id = add(newPost(), author = author)
        age("comment", id, 2 * 24 * 60)
        comments.delete(id, author)
    }

    @Test
    fun `the author edits a comment and editedAt is filled`() {
        val postId = newPost()
        val author = content.user()
        val id = add(postId, "original", author = author)

        val edited = comments.edit(id, author, "corrigido")

        assertEquals("corrigido", edited.body)
        assertNotNull(edited.editedAt)
        assertEquals("corrigido", page(postId).items.single().body)
    }

    @Test
    fun `a comment deleted by its author stays in the tree with its replies`() {
        val postId = newPost()
        val author = content.user()
        val id = add(postId, "apagar", author = author)
        add(postId, "resposta", id)

        comments.delete(id, author)

        val item = page(postId).items.single()
        assertEquals("DELETED_BY_AUTHOR", item.status.name)
        assertEquals(1, item.children.size)
    }
}
