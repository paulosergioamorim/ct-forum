package br.edu.ctforum.integration.content.post

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.content.post.internal.SearchResult
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.CursorPage
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** `PostService.search` (criteria 7-14). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostServiceSearchTest {
    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val reader by lazy { content.user() }

    /** Letters only, so the Portuguese stemmer leaves a token no other test uses. */
    private fun token(): String =
        "qz" +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(10)

    private fun publish(
        category: UUID,
        title: String,
        body: String = "",
        author: UUID = content.user(),
    ) = content.publish(category, title, body, author)

    private fun search(
        q: String?,
        category: UUID? = null,
        cursor: String? = null,
        limit: Int? = null,
    ) = posts.search(q, category, cursor, limit)

    private fun CursorPage<SearchResult>.ids() = items.map { it.id }

    @Test
    fun `criterion 7 - stems match, other words do not, and the hit has the documented shape`() {
        val cat = content.category()
        val word = token()
        val hit = publish(cat, "Aulas de $word")
        publish(cat, "Calendário de provas")
        val page = search(word, cat)
        assertEquals(listOf(hit), page.ids())
        val item = page.items[0]
        assertEquals(cat, item.categoryId)
        assertNotNull(item.author?.nickname)
        assertEquals(0, item.score)
        assertNull(page.nextCursor)

        val stem = publish(cat, "Aulas de cálculo $word")
        assertEquals(setOf(hit, stem), search("aula", cat).ids().toSet())
    }

    @Test
    fun `criterion 7 - a match in the body counts, more relevant first, ties by id descending`() {
        val cat = content.category()
        val word = token()
        val weak = publish(cat, "Um assunto $word", "sem mais nada")
        val strong = publish(cat, word, "$word $word $word")
        assertEquals(listOf(strong, weak), search(word, cat).ids())

        val tieWord = token()
        val a = publish(cat, "Empate $tieWord")
        val b = publish(cat, "Empate $tieWord")
        assertEquals(listOf(b, a), search(tieWord, cat).ids())
    }

    @Test
    fun `criterion 7 - a word only in the body finds the post`() {
        val cat = content.category()
        val word = token()
        val id = publish(cat, "Título sem a palavra", "corpo com $word")
        assertEquals(listOf(id), search(word, cat).ids())
    }

    @Test
    fun `criterion 7 - accents do not matter, in either direction`() {
        val cat = content.category()
        val word = token()
        val accented = publish(cat, "Cálculo e avaliação $word")
        val plain = publish(cat, "Calculo e avaliacao $word")
        val both = setOf(accented, plain)
        assertEquals(both, search("calculo", cat).ids().toSet())
        assertEquals(both, search("cálculo", cat).ids().toSet())
        assertEquals(both, search("avaliacao", cat).ids().toSet())
    }

    @Test
    fun `criterion 8 - categoryId filters and an unknown category is 404`() {
        val one = content.category()
        val two = content.category()
        val word = token()
        val inOne = publish(one, word)
        val inTwo = publish(two, word)
        assertEquals(listOf(inOne), search(word, one).ids())
        assertEquals(setOf(inOne, inTwo), search(word).ids().toSet())
        assertRefused(404, "category_not_found") { search(word, UUID.randomUUID()) }
    }

    @Test
    fun `criterion 9 - deleted and removed posts are out, posts of a banned author stay`() {
        val cat = content.category()
        val word = token()
        val author = content.user()
        val kept = publish(cat, word, author = author)
        val deleted = publish(cat, word)
        val removed = publish(cat, word)
        jdbc.update("UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE id = ?", deleted)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", removed)
        profiles.ban(author)
        assertEquals(listOf(kept), search(word, cat).ids())
    }

    @Test
    fun `criterion 10 - an edit moves the post to its new text at once`() {
        val cat = content.category()
        val old = token()
        val new = token()
        val author = content.user()
        val id = publish(cat, "Texto $old", author = author)
        assertEquals(listOf(id), search(old, cat).ids())
        posts.edit(id, author, "Texto $new", null)
        assertEquals(emptyList(), search(old, cat).ids())
        assertEquals(listOf(id), search(new, cat).ids())
    }

    @Test
    fun `criterion 11 - q is 2 to 100 characters after trim`() {
        for (bad in listOf(null, "", "  ", "a", " a ", "a".repeat(101))) {
            assertRefused(400, "validation_failed") { search(bad) }
        }
        search("ab")
        search("a".repeat(100))
    }

    @Test
    fun `criterion 12 - pages follow the cursor without repeating or skipping, limit is 1 to 50`() {
        val cat = content.category()
        val word = token()
        val ids = mutableListOf<UUID>()
        repeat(3) { ids += publish(cat, "$word $word") }
        repeat(4) { ids += publish(cat, "Texto $word") }
        val all = search(word, cat, limit = 50).ids()
        assertEquals(7, all.size)
        assertEquals(ids.toSet(), all.toSet())

        val seen = mutableListOf<UUID>()
        var cursor: String? = null
        var pages = 0
        do {
            val page = search(word, cat, cursor, 3)
            seen += page.ids()
            cursor = page.nextCursor
            pages++
        } while (cursor != null)
        assertEquals(3, pages)
        assertEquals(all, seen)

        for (bad in listOf(0, 51)) assertRefused(400, "validation_failed") { search(word, limit = bad) }
        val url = { value: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray()) }
        val id = UUID.randomUUID()
        val bad =
            listOf(
                "%%%",
                url("x:$id"),
                url("$id"),
                url("new:$id"),
                url("top:3:$id"),
                url("hot:1.0:$id"),
                url("search:Infinity:$id"),
                url("search:NaN:$id"),
            )
        for (cursor in bad) assertRefused(400, "invalid_cursor") { search(word, cursor = cursor) }
        search(word, cursor = url("search:1.5E-7:$id"))
    }

    @Test
    fun `criterion 12 - a page that ends exactly on the last hit has no next cursor`() {
        val cat = content.category()
        val word = token()
        repeat(6) { publish(cat, "Texto $word") }
        val first = search(word, cat, limit = 3)
        assertEquals(3, first.items.size)
        val second = search(word, cat, first.nextCursor, 3)
        assertEquals(3, second.items.size)
        assertNull(second.nextCursor)
        assertNull(search(word, cat, limit = 6).nextCursor)
    }

    @Test
    fun `criterion 13 - no match is 200 with an empty page`() {
        val page = search(token())
        assertEquals(emptyList(), page.items)
        assertNull(page.nextCursor)
    }

    @Test
    fun `criterion 14 - a page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        val cat = content.category()
        val word = token()
        publish(cat, word)
        stats.clear()
        search(word, cat, limit = 1)
        val onePost = stats.prepareStatementCount

        repeat(19) { publish(cat, "$word $it") }
        stats.clear()
        val page = search(word, cat, limit = 20)
        val twentyPosts = stats.prepareStatementCount

        assertEquals(20, page.items.size)
        // category exists + search + authors and their avatars (one batch each)
        assertEquals(4, onePost)
        assertEquals(onePost, twentyPosts)
    }

    @Test
    fun `criterion 23 - a term in the text or in code finds the post`() {
        val cat = content.category()
        val (bold, linked, inline, fenced) = List(4) { token() }
        val id = publish(cat, "Um título", "**$bold** [$linked](https://x.com) `$inline`\n\n```\n$fenced\n```")

        for (word in listOf(bold, linked, inline, fenced)) assertEquals(listOf(id), search(word, cat).ids(), word)
    }

    @Test
    fun `criterion 25 - an edit moves the search to the new text`() {
        val cat = content.category()
        val (old, new) = List(2) { token() }
        val author = content.user()
        val id = publish(cat, "Um título", "texto $old", author)
        assertEquals(listOf(id), search(old, cat).ids())

        posts.edit(id, author, null, "**$new** x")

        assertEquals(emptyList(), search(old, cat).ids())
        assertEquals(listOf(id), search(new, cat).ids())
        posts.edit(id, author, "Só o título", null)
        assertEquals(listOf(id), search(new, cat).ids())
    }
}
