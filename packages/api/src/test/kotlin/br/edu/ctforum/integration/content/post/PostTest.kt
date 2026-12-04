package br.edu.ctforum.integration.content.post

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
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Criteria 10-17 (S3). */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val categoryId: String by lazy { createCategory() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
        username: String = "u_${sub.toString().take(8)}",
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = username, roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun createCategory(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "cat$id", "slug" to "cat${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun createPost(
        auth: String,
        body: String,
        category: Any = categoryId,
    ) = mvc.post("/api/v1/categories/$category/posts") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun publish(
        auth: String,
        title: String = "Um título",
        body: String? = "corpo",
    ): String {
        val response = createPost(auth, json("title" to title, "body" to body)).andExpect { status { isCreated() } }.andReturn().response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun edit(
        id: Any,
        auth: String,
        body: String,
    ) = mvc.patch("/api/v1/posts/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun remove(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/posts/$id") { header("Authorization", auth) }

    private fun fetch(
        id: Any,
        auth: String,
    ) = mvc.get("/api/v1/posts/$id") { header("Authorization", auth) }

    private fun ResultActionsDsl.isValidationFailed() =
        andExpect {
            status { isBadRequest() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("validation_failed") }
        }

    // --- criterion 10

    @Test
    fun `criterion 10 - a user who never called me publishes a post and gets the full Post shape`() {
        val sub = UUID.randomUUID()
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
        val auth = bearer("STUDENT", sub = sub, username = "Ana.Lima")
        val response =
            createPost(auth, json("title" to "Primeiro post", "body" to "olá"))
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.categoryId") { value(categoryId) }
                    jsonPath("$.title") { value("Primeiro post") }
                    jsonPath("$.body") { value("olá") }
                    jsonPath("$.status") { value("ACTIVE") }
                    jsonPath("$.score") { value(0) }
                    jsonPath("$.myVote") { value(0) }
                    jsonPath("$.editedAt") { value(null) }
                    jsonPath("$.author.id") { value(sub.toString()) }
                    jsonPath("$.author.nickname") { value("ana_lima") }
                    jsonPath("$.createdAt") { exists() }
                }.andReturn()
                .response.contentAsString
        val id = UUID.fromString(mapper.readTree(response)["id"].asString())
        assertEquals(7, id.version())
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
        assertEquals(sub, jdbc.queryForObject("SELECT author_sub FROM post WHERE id = ?", UUID::class.java, id))
    }

    @Test
    fun `criterion 10 - ids of posts follow creation order, which the cursor of the feed relies on`() {
        val auth = bearer("STUDENT")
        val ids = List(3) { UUID.fromString(publish(auth)) }
        assertEquals(ids.sorted(), ids)
    }

    @Test
    fun `criterion 10 - a banned user cannot publish and gets user_banned before validation`() {
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        publish(auth)
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        createPost(auth, "{}").andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }
    }

    @Test
    fun `criterion 10 - no token is 401`() {
        mvc
            .post("/api/v1/categories/$categoryId/posts") {
                contentType = MediaType.APPLICATION_JSON
                content = json("title" to "Sem token")
            }.andExpect { status { isUnauthorized() } }
    }

    // --- criterion 11

    @Test
    fun `criterion 11 - title is 3 to 150 characters after trim`() {
        val auth = bearer("STUDENT")
        createPost(auth, json("title" to "  ab ")).isValidationFailed()
        createPost(auth, json("title" to "   ")).isValidationFailed()
        createPost(auth, json("title" to "a".repeat(2))).isValidationFailed()
        createPost(auth, json("title" to "abc")).andExpect { status { isCreated() } }
        createPost(auth, json("title" to "t".repeat(150))).andExpect { status { isCreated() } }
        createPost(auth, json("title" to "t".repeat(151))).isValidationFailed()
        createPost(auth, json("title" to "  ${"t".repeat(150)}  "))
            .andExpect {
                status { isCreated() }
                jsonPath("$.title") { value("t".repeat(150)) }
            }
        createPost(auth, "{}").isValidationFailed()
    }

    @Test
    fun `criterion 11 - body is at most 10000 characters and an absent body becomes empty`() {
        val auth = bearer("STUDENT")
        createPost(auth, json("title" to "Sem corpo"))
            .andExpect {
                status { isCreated() }
                jsonPath("$.body") { value("") }
            }
        createPost(auth, json("title" to "Corpo máximo", "body" to "b".repeat(10000))).andExpect { status { isCreated() } }
        createPost(auth, json("title" to "Corpo demais", "body" to "b".repeat(10001))).isValidationFailed()
    }

    // --- criterion 12

    @Test
    fun `criterion 12 - an unknown category is 404 category_not_found`() {
        createPost(bearer("STUDENT"), json("title" to "Órfão"), category = UUID.randomUUID()).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("category_not_found") }
        }
    }

    // --- criterion 13

    @Test
    fun `criterion 13 - any logged in user reads a post, an unknown id is 404 post_not_found`() {
        val id = publish(bearer("STUDENT", username = "writer"), title = "Leitura", body = "texto")
        fetch(id, bearer("STUDENT")).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(id) }
            jsonPath("$.title") { value("Leitura") }
            jsonPath("$.body") { value("texto") }
            jsonPath("$.author.nickname") { value("writer") }
            jsonPath("$.score") { value(0) }
            jsonPath("$.myVote") { value(0) }
        }
        fetch(UUID.randomUUID(), bearer("STUDENT")).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("post_not_found") }
        }
        mvc.get("/api/v1/posts/$id").andExpect { status { isUnauthorized() } }
    }

    // --- criterion 14

    @Test
    fun `criterion 14 - the author edits title and body and editedAt is filled`() {
        val auth = bearer("STUDENT")
        val id = publish(auth, title = "Original", body = "corpo original")
        edit(id, auth, json("title" to "Novo título", "body" to "novo corpo")).andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Novo título") }
            jsonPath("$.body") { value("novo corpo") }
            jsonPath("$.editedAt") { isNotEmpty() }
        }
        // a field left out stays as it was
        edit(id, auth, json("title" to "Só título")).andExpect {
            jsonPath("$.title") { value("Só título") }
            jsonPath("$.body") { value("novo corpo") }
        }
        edit(id, auth, json("body" to "")).andExpect {
            jsonPath("$.title") { value("Só título") }
            jsonPath("$.body") { value("") }
        }
        fetch(id, auth).andExpect { jsonPath("$.title") { value("Só título") } }
    }

    @Test
    fun `criterion 14 - the limits of criterion 11 hold on edit, and a body with neither field is 400`() {
        val auth = bearer("STUDENT")
        val id = publish(auth)
        edit(id, auth, json("title" to "ab")).isValidationFailed()
        edit(id, auth, json("title" to "  ab ")).isValidationFailed()
        edit(id, auth, json("title" to "t".repeat(151))).isValidationFailed()
        edit(id, auth, json("body" to "b".repeat(10001))).isValidationFailed()
        edit(id, auth, json("title" to "abc")).andExpect { status { isOk() } }
        edit(id, auth, json("title" to "t".repeat(150))).andExpect { status { isOk() } }
        edit(id, auth, json("body" to "b".repeat(10000))).andExpect { status { isOk() } }
        edit(id, auth, "{}").isValidationFailed()
        edit(id, auth, json("slug" to "x")).isValidationFailed()
    }

    @Test
    fun `criterion 14 - a failed edit leaves editedAt empty`() {
        val auth = bearer("STUDENT")
        val id = publish(auth)
        edit(id, auth, "{}").isValidationFailed()
        fetch(id, auth).andExpect { jsonPath("$.editedAt") { value(null) } }
    }

    @Test
    fun `criterion 14 - editing an unknown post is 404 post_not_found`() {
        edit(UUID.randomUUID(), bearer("STUDENT"), json("title" to "abc")).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("post_not_found") }
        }
    }

    // --- criterion 15

    @Test
    fun `criterion 15 - anyone but the author gets 403 not_author on edit and delete, moderator and admin included`() {
        val id = publish(bearer("STUDENT"), title = "Meu post")
        for (other in listOf(bearer("STUDENT"), bearer("STUDENT", "MODERATOR"), bearer("STUDENT", "ADMIN"))) {
            edit(id, other, json("title" to "Sequestrado")).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("not_author") }
            }
            remove(id, other).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("not_author") }
            }
        }
        fetch(id, admin).andExpect {
            jsonPath("$.title") { value("Meu post") }
            jsonPath("$.status") { value("ACTIVE") }
        }
    }

    // --- criterion 16

    @Test
    fun `criterion 16 - delete answers 204 and the post becomes a placeholder`() {
        val auth = bearer("STUDENT")
        val id = publish(auth, title = "Vai sumir", body = "segredo")
        remove(id, auth).andExpect { status { isNoContent() } }
        fetch(id, bearer("STUDENT")).andExpect {
            status { isOk() }
            jsonPath("$.status") { value("DELETED_BY_AUTHOR") }
            jsonPath("$.title") { value(null) }
            jsonPath("$.body") { value(null) }
            jsonPath("$.author") { value(null) }
            jsonPath("$.id") { value(id) }
            jsonPath("$.categoryId") { value(categoryId) }
        }
    }

    // --- criterion 17

    @Test
    fun `criterion 17 - editing or deleting a deleted or removed post is 409 content_removed`() {
        val auth = bearer("STUDENT")
        val deleted = publish(auth)
        remove(deleted, auth).andExpect { status { isNoContent() } }
        val removed = publish(auth)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        for (id in listOf(deleted, removed)) {
            edit(id, auth, json("title" to "Ressuscitado")).andExpect {
                status { isConflict() }
                jsonPath("$.code") { value("content_removed") }
            }
            remove(id, auth).andExpect {
                status { isConflict() }
                jsonPath("$.code") { value("content_removed") }
            }
        }
        fetch(removed, auth).andExpect {
            jsonPath("$.status") { value("REMOVED_BY_MODERATOR") }
            jsonPath("$.title") { value(null) }
            jsonPath("$.author") { value(null) }
        }
    }

    @Test
    fun `criterion 17 - deleting twice keeps the first state and does not touch editedAt`() {
        val auth = bearer("STUDENT")
        val id = publish(auth)
        remove(id, auth).andExpect { status { isNoContent() } }
        val before = jdbc.queryForObject("SELECT status FROM post WHERE id = ?", String::class.java, UUID.fromString(id))
        remove(id, auth).andExpect { status { isConflict() } }
        assertEquals(before, jdbc.queryForObject("SELECT status FROM post WHERE id = ?", String::class.java, UUID.fromString(id)))
        assertNull(jdbc.queryForObject("SELECT edited_at FROM post WHERE id = ?", java.sql.Timestamp::class.java, UUID.fromString(id)))
        assertNotEquals("ACTIVE", before)
    }
}
