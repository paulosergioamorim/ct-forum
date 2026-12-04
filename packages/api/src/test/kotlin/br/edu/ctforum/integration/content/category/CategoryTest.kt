package br.edu.ctforum.integration.content.category

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** Criteria 4-9 (S2). The category table is shared by the test classes of one context, so every name is unique. */
@IntegrationTest
@Import(TestJwtConfig::class)
class CategoryTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val student = bearer("STUDENT")
    private val moderator = bearer("STUDENT", "MODERATOR")

    private fun bearer(vararg roles: String) = "Bearer ${TestTokens.token(sub = UUID.randomUUID().toString(), roles = roles.toList())}"

    private fun uniq(length: Int = 12): String =
        UUID
            .randomUUID()
            .toString()
            .replace("-", "")
            .take(length)

    /** A name of exactly [length] characters that no other test has used. */
    private fun nameOf(length: Int) = (uniq() + "x".repeat(length)).take(length)

    private fun slugOf(length: Int) = ("s" + uniq() + "x".repeat(length)).take(length)

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun create(
        auth: String?,
        body: String,
    ) = mvc.post("/api/v1/categories") {
        auth?.let { header("Authorization", it) }
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun createOk(
        name: String = nameOf(12),
        slug: String = slugOf(12),
    ): String {
        val response = create(admin, json("name" to name, "slug" to slug)).andExpect { status { isCreated() } }.andReturn().response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun patch(
        id: Any,
        auth: String?,
        body: String,
    ) = mvc.patch("/api/v1/categories/$id") {
        auth?.let { header("Authorization", it) }
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun ResultActionsDsl.isValidationFailed() =
        andExpect {
            status { isBadRequest() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.status") { value(400) }
            jsonPath("$.code") { value("validation_failed") }
        }

    // --- criterion 4

    @Test
    fun `criterion 4 - admin creates a category with a UUID v7 id and an absent description becomes empty`() {
        val name = nameOf(10)
        val slug = slugOf(10)
        val body =
            create(admin, json("name" to name, "slug" to slug))
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.name") { value(name) }
                    jsonPath("$.slug") { value(slug) }
                    jsonPath("$.description") { value("") }
                }.andReturn()
                .response.contentAsString
        assertEquals(7, UUID.fromString(mapper.readTree(body)["id"].asString()).version())
    }

    @Test
    fun `criterion 4 - name is 3 to 60 characters after trim`() {
        create(admin, json("name" to "ab", "slug" to slugOf(10))).isValidationFailed()
        create(admin, json("name" to "  ab ", "slug" to slugOf(10))).isValidationFailed()
        create(admin, json("name" to "   ", "slug" to slugOf(10))).isValidationFailed()
        create(admin, json("name" to nameOf(3), "slug" to slugOf(10))).andExpect { status { isCreated() } }
        create(admin, json("name" to nameOf(60), "slug" to slugOf(10))).andExpect { status { isCreated() } }
        create(admin, json("name" to nameOf(61), "slug" to slugOf(10))).isValidationFailed()
        // blanks around 59 characters are trimmed away before the limit applies, and the name is stored trimmed
        val padded = nameOf(59)
        create(admin, json("name" to "  $padded  ", "slug" to slugOf(10)))
            .andExpect {
                status { isCreated() }
                jsonPath("$.name") { value(padded) }
            }
    }

    @Test
    fun `criterion 4 - slug is lowercase words joined by single hyphens, 3 to 60 characters`() {
        for (bad in listOf("ab", "Abc", "abc def", "-abc", "abc-", "ab--cd", "abc_def", "ábc", slugOf(61))) {
            create(admin, json("name" to nameOf(10), "slug" to bad)).isValidationFailed()
        }
        create(admin, json("name" to nameOf(10), "slug" to slugOf(3))).andExpect { status { isCreated() } }
        create(admin, json("name" to nameOf(10), "slug" to slugOf(60))).andExpect { status { isCreated() } }
        create(admin, json("name" to nameOf(10), "slug" to "a-${uniq(6)}-b2")).andExpect { status { isCreated() } }
    }

    @Test
    fun `criterion 4 - description is 0 to 300 characters`() {
        create(admin, json("name" to nameOf(10), "slug" to slugOf(10), "description" to "d".repeat(300)))
            .andExpect {
                status { isCreated() }
                jsonPath("$.description") { value("d".repeat(300)) }
            }
        create(admin, json("name" to nameOf(10), "slug" to slugOf(10), "description" to "d".repeat(301))).isValidationFailed()
        create(admin, json("name" to nameOf(10), "slug" to slugOf(10), "description" to ""))
            .andExpect { status { isCreated() } }
    }

    @Test
    fun `criterion 4 - a missing name or slug, or an empty body, is validation_failed`() {
        create(admin, "{}").isValidationFailed()
        create(admin, json("slug" to slugOf(10))).isValidationFailed()
        create(admin, json("name" to nameOf(10))).isValidationFailed()
        create(admin, """{"name":"x""").isValidationFailed()
    }

    // --- criterion 5

    @Test
    fun `criterion 5 - student and moderator get 403 forbidden on POST and PATCH, no token gets 401`() {
        val id = createOk()
        for (auth in listOf(student, moderator)) {
            create(auth, json("name" to nameOf(10), "slug" to slugOf(10))).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("forbidden") }
            }
            patch(id, auth, json("description" to "x")).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("forbidden") }
            }
        }
        create(null, json("name" to nameOf(10), "slug" to slugOf(10))).andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("unauthenticated") }
        }
        patch(id, null, json("description" to "x")).andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }

    // --- criterion 6

    @Test
    fun `criterion 6 - a name that differs only by case is category_name_taken`() {
        val name = "algebra${uniq()}"
        createOk(name = name)
        create(admin, json("name" to name.uppercase(), "slug" to slugOf(10))).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("category_name_taken") }
        }
    }

    @Test
    fun `criterion 6 - an existing slug is category_slug_taken, and the name is checked first`() {
        val name = nameOf(12)
        val slug = slugOf(12)
        createOk(name = name, slug = slug)
        create(admin, json("name" to nameOf(12), "slug" to slug)).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("category_slug_taken") }
        }
        create(admin, json("name" to name, "slug" to slug)).andExpect {
            jsonPath("$.code") { value("category_name_taken") }
        }
    }

    @Test
    fun `criterion 6 - PATCH to the own name is 200 even with other case, to another name is 409`() {
        val name = "Calculo${uniq()}"
        val id = createOk(name = name)
        val other = nameOf(12)
        createOk(name = other)
        patch(id, admin, json("name" to name)).andExpect { status { isOk() } }
        patch(id, admin, json("name" to name.uppercase())).andExpect {
            status { isOk() }
            jsonPath("$.name") { value(name.uppercase()) }
        }
        patch(id, admin, json("name" to other.uppercase())).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("category_name_taken") }
        }
    }

    // --- criterion 7

    @Test
    fun `criterion 7 - PATCH changes name and description and keeps the slug even when the body has one`() {
        val slug = slugOf(12)
        val id = createOk(slug = slug)
        val newName = nameOf(14)
        patch(id, admin, json("name" to newName, "description" to "novo", "slug" to "other-slug"))
            .andExpect {
                status { isOk() }
                jsonPath("$.id") { value(id) }
                jsonPath("$.name") { value(newName) }
                jsonPath("$.description") { value("novo") }
                jsonPath("$.slug") { value(slug) }
            }
        mvc.get("/api/v1/categories") { header("Authorization", student) }.andExpect {
            jsonPath("$[?(@.id == '$id')].slug") { value(slug) }
        }
    }

    @Test
    fun `criterion 7 - a field left out of the PATCH stays as it was, and the limits of the create apply`() {
        val name = nameOf(12)
        val id = createOk(name = name)
        patch(id, admin, json("description" to "só descrição"))
            .andExpect {
                status { isOk() }
                jsonPath("$.name") { value(name) }
                jsonPath("$.description") { value("só descrição") }
            }
        patch(id, admin, json("name" to "ab")).isValidationFailed()
        patch(id, admin, json("name" to nameOf(61))).isValidationFailed()
        patch(id, admin, json("description" to "d".repeat(301))).isValidationFailed()
        patch(id, admin, json("name" to nameOf(60), "description" to "d".repeat(300))).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 7 - an unknown category is 404 category_not_found`() {
        patch(UUID.randomUUID(), admin, json("name" to nameOf(10))).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("category_not_found") }
        }
    }

    // --- criterion 8

    @Test
    fun `criterion 8 - any logged in user lists categories by name ignoring case, and gets an empty list when none`() {
        jdbc.update("DELETE FROM comment_vote")
        jdbc.update("DELETE FROM comment")
        jdbc.update("DELETE FROM post_vote")
        jdbc.update("DELETE FROM post")
        jdbc.update("DELETE FROM category_course")
        jdbc.update("DELETE FROM category")
        mvc.get("/api/v1/categories") { header("Authorization", student) }.andExpect {
            status { isOk() }
            content { json("[]") }
        }
        createOk(name = "bravo", slug = "bravo")
        createOk(name = "Alpha", slug = "alpha")
        createOk(name = "charlie", slug = "charlie")
        createOk(name = "Beta", slug = "beta")
        mvc.get("/api/v1/categories") { header("Authorization", student) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(4) }
            jsonPath("$[0].name") { value("Alpha") }
            jsonPath("$[1].name") { value("Beta") }
            jsonPath("$[2].name") { value("bravo") }
            jsonPath("$[3].name") { value("charlie") }
            jsonPath("$[0].slug") { value("alpha") }
        }
        mvc.get("/api/v1/categories").andExpect { status { isUnauthorized() } }
    }

    // --- criterion 9

    @Test
    fun `criterion 9 - the admin ping route is gone and answers 404 not_found`() {
        mvc.get("/api/v1/admin/ping") { header("Authorization", admin) }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("not_found") }
        }
    }
}
