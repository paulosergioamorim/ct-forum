package br.edu.ctforum.integration.web

import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@IntegrationTest
class OpenApiContractTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private fun generated(): String =
        mvc
            .get("/v3/api-docs")
            .andExpect { status { isOk() } }
            .andReturn()
            .response.contentAsString

    @Test
    fun `docs describe the routes, the keycloak PKCE scheme and the shared error schema`() {
        val spec = mapper.readTree(generated())
        val paths = spec["paths"]
        assertTrue(paths.has("/health") && paths.has("/api/v1/me") && paths.has("/api/v1/categories"))
        assertTrue(!paths.has("/api/v1/admin/ping"))
        val flow = spec["components"]["securitySchemes"]["keycloak"]["flows"]["authorizationCode"]
        assertEquals("SHA-256", flow["x-usePkce"].asString())
        assertEquals("forum-web", flow["x-scalar-client-id"].asString())
        assertTrue(flow["authorizationUrl"].asString().endsWith("/protocol/openid-connect/auth"))
        assertTrue(spec["components"]["schemas"]["ProblemDetail"]["properties"].has("code"))
        val create = paths["/api/v1/categories"]["post"]["responses"]
        listOf("201", "400", "401", "403", "409", "500").forEach { assertTrue(create.has(it), "POST /categories documents $it") }
        assertTrue(!paths["/health"]["get"]["responses"].has("401"))
    }

    @Test
    fun `committed openapi json matches the generated spec`() {
        val file = File(System.getProperty("openapi.file"))
        val pretty = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(generated())) + "\n"
        if (System.getProperty("openapi.update") == "true") {
            file.writeText(pretty)
            return
        }
        assertTrue(file.exists(), "openapi.json is missing - run ./gradlew updateOpenApi")
        assertEquals(
            mapper.readTree(file.readText()),
            mapper.readTree(pretty),
            "openapi.json is out of date - run ./gradlew updateOpenApi and commit the result",
        )
    }

    @Test
    fun `criterion 20 - the counted routes document 429 rate_limited with Retry-After and no other route does`() {
        val spec = mapper.readTree(generated())
        // The counted writes are listed; every GET under /api/v1 is counted as a read or a search (AD-066), so none is.
        val countedWrites =
            setOf(
                "post /api/v1/categories/{categoryId}/posts",
                "post /api/v1/posts/{postId}/comments",
                "put /api/v1/posts/{id}/vote",
                "put /api/v1/comments/{id}/vote",
                "post /api/v1/posts/{id}/reports",
                "post /api/v1/comments/{id}/reports",
                "post /api/v1/attachments",
                "post /api/v1/me/avatar",
            )
        val reads = mutableSetOf<String>()
        val documented = mutableSetOf<String>()
        spec["paths"].properties().forEach { (path, item) ->
            item.properties().forEach { (method, op) ->
                if (method == "get" && path.startsWith("/api/v1/")) reads += "$method $path"
                if (op["responses"]?.has("429") == true) {
                    documented += "$method $path"
                    val response = op["responses"]["429"]
                    assertTrue(response["headers"].has("Retry-After"), "$method $path documents Retry-After")
                    assertEquals(
                        "#/components/schemas/ProblemDetail",
                        response["content"]["application/problem+json"]["schema"]["\$ref"].asString(),
                    )
                }
            }
        }
        assertTrue(reads.size > 10 && "get /api/v1/me/export" in reads, "$reads")
        assertEquals(countedWrites + reads, documented)
        assertTrue("get /health" !in documented)
        val codes = spec["components"]["schemas"]["ProblemDetail"]["properties"]["code"]["enum"]
        assertTrue((0 until codes.size()).any { codes[it].asString() == "rate_limited" })
    }

    private data class Operation(
        val name: String,
        val node: JsonNode,
    )

    private fun spec(): JsonNode = mapper.readTree(generated())

    private fun operations(spec: JsonNode): List<Operation> =
        spec["paths"].properties().flatMap { (path, item) ->
            item.properties().map { (method, op) -> Operation("$method $path", op) }
        }

    private fun JsonNode.schemaRef(mediaType: String): String? =
        this["content"]
            ?.get(mediaType)
            ?.get("schema")
            ?.get("\$ref")
            ?.asString()

    @Test
    fun `openapi-codegen criterion 1 - every operation declares its success status and the body it sends`() {
        val spec = spec()
        val operations = operations(spec)
        assertEquals(52, operations.size)
        operations.forEach { (name, op) ->
            val success = op["responses"].properties().filter { it.key.startsWith("2") }
            assertEquals(1, success.size, "$name declares one success status")
            val (status, response) = success.single()
            if (status == "204") {
                assertTrue(!response.has("content"), "$name sends no body")
            } else {
                assertTrue(response["content"]["application/json"].has("schema"), "$name describes its body")
            }
        }
        val paths = spec["paths"]

        fun ok(
            path: String,
            method: String,
        ) = paths[path][method]["responses"]["200"].schemaRef("application/json")
        assertEquals("#/components/schemas/PostResponse", ok("/api/v1/posts/{id}", "get"))
        assertEquals("#/components/schemas/VoteResponse", ok("/api/v1/posts/{id}/vote", "delete"))
        assertTrue(paths["/api/v1/categories"]["post"]["responses"].has("201"))
        assertTrue(paths["/api/v1/posts/{id}"]["delete"]["responses"].has("204"))
    }

    @Test
    fun `openapi-codegen criteria 2 and 6 - every operation has a 2xx and every other response is a ProblemDetail`() {
        val spec = spec()
        val operations = operations(spec)
        assertTrue(operations.isNotEmpty())
        val withoutSuccess = operations.filter { op -> op.node["responses"].propertyNames().none { it.startsWith("2") } }
        assertEquals(emptyList(), withoutSuccess.map { it.name }, "operations without a 2xx")
        val notProblems =
            operations.flatMap { (name, op) ->
                op["responses"]
                    .properties()
                    .filterNot { it.key.startsWith("2") }
                    .filterNot { (_, response) ->
                        response["content"]?.propertyNames()?.toList() == listOf("application/problem+json") &&
                            response.schemaRef("application/problem+json") == "#/components/schemas/ProblemDetail"
                    }.map { "$name ${it.key}" }
            }
        assertEquals(emptyList(), notProblems, "responses outside 2xx that are not a ProblemDetail")
        val unknown = spec["paths"]["/api/v1/posts/{id}"]["get"]["responses"]["404"]
        assertTrue("post_not_found" in unknown["description"].asString())
    }

    @Test
    fun `openapi-codegen criteria 3 and 6 - every property of every schema is typed`() {
        val spec = spec()
        val schemas = spec["components"]["schemas"]
        assertEquals("integer", schemas["ProblemDetail"]["properties"]["status"]["type"].asString())
        val typing = listOf("type", "\$ref", "oneOf", "anyOf", "allOf")

        fun check(
            where: String,
            node: JsonNode,
        ) {
            assertTrue(typing.any { node.has(it) }, "$where has no type")
            node["properties"]?.properties()?.forEach { (name, property) -> check("$where.$name", property) }
            node["items"]?.let { check("$where[]", it) }
            node["additionalProperties"]?.takeIf { it.isObject }?.let { check("$where{}", it) }
            node["oneOf"]?.values()?.forEachIndexed { index, member -> check("$where|$index", member) }
        }
        schemas.properties().forEach { (name, node) -> check(name, node) }
        operations(spec).forEach { (name, op) ->
            op["parameters"]?.values()?.forEach { check("$name ${it["name"].asString()}", it["schema"]) }
            val bodies = listOfNotNull(op["requestBody"]) + op["responses"].values()
            bodies.forEach { body -> body["content"]?.values()?.forEach { check("$name body", it["schema"]) } }
        }
    }

    @Test
    fun `openapi-codegen criteria 4 and 5 - the 403 of the controller is shown and reads under a role declare one`() {
        val paths = spec()["paths"]

        fun forbidden(
            path: String,
            method: String,
        ) = paths[path][method]["responses"]["403"]?.get("description")?.asString()
        val vote = forbidden("/api/v1/posts/{id}/vote", "put").orEmpty()
        assertTrue("user_banned" in vote && "course_not_allowed" in vote, vote)
        assertEquals("Not an admin (`forbidden`) or banned (`user_banned`)", forbidden("/api/v1/courses", "post"))
        paths.properties().forEach { (path, item) ->
            if (path.startsWith("/api/v1/moderation") || path.startsWith("/api/v1/admin")) {
                item.properties().forEach { (method, op) -> assertTrue(op["responses"].has("403"), "$method $path") }
            }
        }
        assertEquals(null, forbidden("/api/v1/posts/{id}", "get"))
        assertEquals(null, forbidden("/api/v1/me/deletion", "post"))
        assertEquals(null, forbidden("/api/v1/me/deletion", "delete"))
    }

    @Test
    fun `openapi-codegen criterion 7 - every operation has its name and tag`() {
        val expected =
            mapOf(
                "post /api/v1/categories/{categoryId}/posts" to ("createPost" to "posts"),
                "get /api/v1/posts" to ("listPosts" to "posts"),
                "get /api/v1/posts/search" to ("searchPosts" to "posts"),
                "get /api/v1/posts/{id}" to ("getPost" to "posts"),
                "patch /api/v1/posts/{id}" to ("updatePost" to "posts"),
                "delete /api/v1/posts/{id}" to ("deletePost" to "posts"),
                "put /api/v1/posts/{id}/vote" to ("votePost" to "posts"),
                "delete /api/v1/posts/{id}/vote" to ("removePostVote" to "posts"),
                "post /api/v1/posts/{id}/reports" to ("reportPost" to "posts"),
                "get /api/v1/posts/{postId}/comments" to ("listComments" to "comments"),
                "post /api/v1/posts/{postId}/comments" to ("createComment" to "comments"),
                "patch /api/v1/comments/{id}" to ("updateComment" to "comments"),
                "delete /api/v1/comments/{id}" to ("deleteComment" to "comments"),
                "put /api/v1/comments/{id}/vote" to ("voteComment" to "comments"),
                "delete /api/v1/comments/{id}/vote" to ("removeCommentVote" to "comments"),
                "post /api/v1/comments/{id}/reports" to ("reportComment" to "comments"),
                "get /api/v1/categories" to ("listCategories" to "categories"),
                "post /api/v1/categories" to ("createCategory" to "categories"),
                "patch /api/v1/categories/{id}" to ("updateCategory" to "categories"),
                "get /api/v1/courses" to ("listCourses" to "courses"),
                "post /api/v1/courses" to ("createCourse" to "courses"),
                "patch /api/v1/courses/{id}" to ("updateCourse" to "courses"),
                "get /api/v1/me" to ("getMe" to "me"),
                "patch /api/v1/me" to ("updateMe" to "me"),
                "get /api/v1/users/{id}" to ("getUser" to "users"),
                "post /api/v1/me/avatar" to ("requestAvatarUpload" to "me"),
                "post /api/v1/me/avatar/confirm" to ("confirmAvatarUpload" to "me"),
                "delete /api/v1/me/avatar" to ("removeAvatar" to "me"),
                "get /api/v1/me/export" to ("exportMyData" to "me"),
                "get /api/v1/me/deletion" to ("getAccountDeletion" to "me"),
                "post /api/v1/me/deletion" to ("requestAccountDeletion" to "me"),
                "delete /api/v1/me/deletion" to ("cancelAccountDeletion" to "me"),
                "put /api/v1/moderation/users/{sub}/ban" to ("banUser" to "moderation"),
                "delete /api/v1/moderation/users/{sub}/ban" to ("unbanUser" to "moderation"),
                "post /api/v1/moderation/posts/{id}/removal" to ("removePost" to "moderation"),
                "post /api/v1/moderation/comments/{id}/removal" to ("removeComment" to "moderation"),
                "get /api/v1/moderation/reports" to ("listReportCases" to "moderation"),
                "post /api/v1/moderation/reports/{id}/resolution" to ("resolveReportCase" to "moderation"),
                "get /api/v1/moderation/posts/{id}/attachments" to ("listPostAttachmentsForModeration" to "moderation"),
                "get /api/v1/notifications" to ("listNotifications" to "notifications"),
                "get /api/v1/notifications/unread-count" to ("getUnreadNotificationCount" to "notifications"),
                "post /api/v1/notifications/{id}/read" to ("markNotificationRead" to "notifications"),
                "post /api/v1/notifications/read-all" to ("markAllNotificationsRead" to "notifications"),
                "get /api/v1/me/email-preferences" to ("getEmailPreferences" to "email-preferences"),
                "put /api/v1/me/email-preferences" to ("updateEmailPreferences" to "email-preferences"),
                "put /api/v1/me/email-preferences/types/{type}" to ("updateEmailTypePreference" to "email-preferences"),
                "post /api/v1/attachments" to ("requestAttachmentUpload" to "attachments"),
                "post /api/v1/attachments/{id}/confirm" to ("confirmAttachmentUpload" to "attachments"),
                "patch /api/v1/attachments/{id}" to ("describeAttachment" to "attachments"),
                "get /api/v1/admin/account-deletions" to ("listPendingIdentityDeletions" to "admin"),
                "post /api/v1/admin/account-deletions/{sub}/confirmation" to ("confirmIdentityDeletion" to "admin"),
                "get /health" to ("getHealth" to "health"),
            )
        val documented =
            operations(spec()).associate { (name, op) ->
                name to (op["operationId"].asString() to op["tags"].joinToString { it.asString() })
            }
        assertEquals(expected, documented)
    }

    @Test
    fun `openapi-codegen criterion 8 - names are unique, without numeric suffix, and tagged once from the list`() {
        val tags =
            setOf(
                "posts",
                "comments",
                "categories",
                "courses",
                "me",
                "users",
                "moderation",
                "notifications",
                "email-preferences",
                "attachments",
                "admin",
                "health",
            )
        val operations = operations(spec())
        val ids = operations.map { it.node["operationId"].asString() }
        assertEquals(ids.size, ids.toSet().size, "operationIds are unique")
        ids.forEach { assertTrue(!Regex(".*_\\d+").matches(it), "$it has a numeric suffix") }
        operations.forEach { (name, op) ->
            val own = op["tags"].values().map { it.asString() }
            assertTrue(own.size == 1 && own.single() in tags, "$name is tagged $own")
        }
    }

    private fun JsonNode.texts(): List<String> = values().map { it.asString() }

    private fun JsonNode.admitsNull(): Boolean {
        val types = this["type"]?.let { if (it.isArray) it.texts() else listOf(it.asString()) }.orEmpty()
        return "null" in types || this["oneOf"]?.values()?.any { it.admitsNull() } == true
    }

    private fun JsonNode.required(): Set<String> = this["required"]?.texts()?.toSet().orEmpty()

    /** The names of the schemas reached from the bodies [bodies] picks of each operation. */
    private fun reached(
        spec: JsonNode,
        bodies: (JsonNode) -> List<JsonNode>,
    ): Set<String> {
        val found = mutableSetOf<String>()

        fun walk(node: JsonNode) {
            val name = node["\$ref"]?.asString()?.substringAfterLast('/')
            if (name == null) {
                node.values().forEach(::walk)
            } else if (name != "ProblemDetail" && found.add(name)) {
                walk(spec["components"]["schemas"][name])
            }
        }
        operations(spec).flatMap { bodies(it.node) }.forEach(::walk)
        return found
    }

    @Test
    fun `openapi-codegen criterion 9 - a required property of a request never admits null`() {
        val spec = spec()
        val schemas = spec["components"]["schemas"]
        val requests = reached(spec) { op -> listOfNotNull(op["requestBody"]) }
        assertTrue("CreatePostRequest" in requests && "VoteRequest" in requests, "$requests")
        requests.forEach { name ->
            schemas[name].required().forEach { assertTrue(!schemas[name]["properties"][it].admitsNull(), "$name.$it") }
        }
        assertEquals("string", schemas["CreatePostRequest"]["properties"]["title"]["type"].asString())
        assertEquals("integer", schemas["VoteRequest"]["properties"]["value"]["type"].asString())
        val parent = schemas["CreateCommentRequest"]
        assertTrue("parentId" !in parent.required() && parent["properties"]["parentId"].admitsNull())
    }

    @Test
    fun `openapi-codegen criterion 10 - a response requires every property it always sends`() {
        val spec = spec()
        val schemas = spec["components"]["schemas"]
        val responses = reached(spec) { op -> op["responses"].values().toList() }
        assertTrue("PostResponse" in responses && "ProfileExportDto" in responses, "$responses")
        val optional =
            responses.flatMap { name ->
                (schemas[name]["properties"].propertyNames() - schemas[name].required()).map { "$name.$it" }
            }
        assertEquals(
            listOf("CommentResponse.replies", "AuthorResponse.avatarUrl", "MeResponse.avatarUrl", "UserProfileResponse.avatarUrl"),
            optional,
        )

        fun nullable(
            schema: String,
            property: String,
        ) = schemas[schema]["properties"][property].admitsNull()
        assertTrue(nullable("PostResponse", "title") && nullable("PostResponse", "author"))
        assertTrue(nullable("CursorPagePostSummary", "nextCursor"))
        assertTrue(!nullable("CommentResponse", "replies"))
        assertTrue(!nullable("PostResponse", "id"))
        val resolution = schemas["ReportCaseResponse"]["properties"]["resolution"]
        assertTrue(resolution["enum"].values().any { it.isNull }, "a nullable enum lists null: $resolution")
    }

    private fun parameter(
        spec: JsonNode,
        path: String,
        name: String,
    ): JsonNode = spec["paths"][path]["get"]["parameters"].values().single { it["name"].asString() == name }

    @Test
    fun `openapi-codegen criterion 11 - closed sets of values are listed`() {
        val spec = spec()
        val value = spec["components"]["schemas"]["VoteRequest"]["properties"]["value"]
        assertEquals(listOf(1, -1), value["enum"].values().map { it.asInt() })
        assertTrue(value["enum"].values().all { it.isNumber })
        val period = parameter(spec, "/api/v1/posts", "period")["schema"]
        assertEquals(listOf("day", "week", "month", "all"), period["enum"].texts())
        assertEquals("week", period["default"].asString())
        val status = parameter(spec, "/api/v1/moderation/reports", "status")["schema"]
        assertEquals(listOf("OPEN", "RESOLVED"), status["enum"].texts())
        assertEquals("OPEN", status["default"].asString())
    }

    @Test
    fun `openapi-codegen criterion 12 - limit and q declare their bounds`() {
        val spec = spec()
        listOf(
            "/api/v1/posts",
            "/api/v1/posts/search",
            "/api/v1/posts/{postId}/comments",
            "/api/v1/notifications",
            "/api/v1/moderation/reports",
        ).forEach { path ->
            val limit = parameter(spec, path, "limit")["schema"]
            assertEquals("integer", limit["type"].asString(), path)
            assertEquals(listOf(1, 50, 20), listOf("minimum", "maximum", "default").map { limit[it].asInt() }, path)
        }
        val q = parameter(spec, "/api/v1/posts/search", "q")
        assertTrue(q["required"].asBoolean())
        assertEquals(listOf(2, 100), listOf("minLength", "maxLength").map { q["schema"][it].asInt() })
    }
}
