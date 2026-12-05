package br.edu.ctforum.integration.content.category

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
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
import java.util.UUID
import kotlin.test.assertEquals

/** `CategoryService`: names, slugs and edits (criteria 6 and 7). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CategoryServiceTest {
    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }

    private fun uniq() =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(12)

    private fun create(
        name: String = "n${uniq()}",
        slug: String = "s${uniq()}",
    ) = categories.create(name, slug, "", null).id

    @Test
    fun `criterion 6 - a name that differs only by case is category_name_taken`() {
        val name = "algebra${uniq()}"
        create(name = name)
        assertRefused(409, "category_name_taken") { create(name = name.uppercase()) }
    }

    @Test
    fun `criterion 6 - an existing slug is category_slug_taken, and the name is checked first`() {
        val name = "n${uniq()}"
        val slug = "s${uniq()}"
        create(name = name, slug = slug)
        assertRefused(409, "category_slug_taken") { create(slug = slug) }
        assertRefused(409, "category_name_taken") { create(name = name, slug = slug) }
    }

    @Test
    fun `criterion 6 - PATCH to the own name is 200 even with other case, to another name is 409`() {
        val name = "Calculo${uniq()}"
        val id = create(name = name)
        val other = "n${uniq()}"
        create(name = other)
        categories.update(id, name, null, null)
        assertEquals(name.uppercase(), categories.update(id, name.uppercase(), null, null).name)
        assertRefused(409, "category_name_taken") { categories.update(id, other.uppercase(), null, null) }
    }

    @Test
    fun `criterion 7 - an unknown category is 404 category_not_found`() {
        assertRefused(404, "category_not_found") { categories.update(UUID.randomUUID(), "n${uniq()}", null, null) }
    }

    @Test
    fun `list orders the categories by name ignoring case`() {
        val tag = "ord${uniq()}"
        val b = create(name = "$tag bravo")
        val a = create(name = "$tag Alpha")
        val c = create(name = "$tag charlie")

        assertEquals(listOf(a, b, c), categories.list().filter { it.name.startsWith(tag) }.map { it.id })
    }
}
