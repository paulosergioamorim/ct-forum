package br.edu.ctforum.content.post.internal

import br.edu.ctforum.content.AuthorResponse
import br.edu.ctforum.content.BODY_FORMAT
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.MarkdownSource
import br.edu.ctforum.shared.isStaff
import br.edu.ctforum.shared.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/** A file of a post: [url] downloads it from the object storage until [urlExpiresAt]. */
data class PostAttachmentResponse(
    val id: UUID,
    val fileName: String,
    val contentType: String,
    val size: Long,
    val url: String,
    val urlExpiresAt: Instant,
)

/**
 * A post; `title`, `body` and `author` are null and `attachments` is empty unless `status` is `ACTIVE`. [commentCount]
 * is its comments in any state, the ones its tree shows.
 */
data class PostResponse(
    val id: UUID,
    val categoryId: UUID,
    val title: String?,
    val body: String?,
    val author: AuthorResponse?,
    val score: Int,
    val myVote: Int,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
    val attachments: List<PostAttachmentResponse>,
    val commentCount: Int,
)

/**
 * A post in a list: the `Post` without `body` and `attachments`, with how many comments (in any state) and files it
 * has and [preview], the first 200 characters of the body as plain text (empty when it has no body).
 */
data class PostSummary(
    val id: UUID,
    val categoryId: UUID,
    val title: String?,
    val author: AuthorResponse?,
    val score: Int,
    val myVote: Int,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
    val commentCount: Int,
    val attachmentCount: Int,
    val preview: String,
)

/** [nextCursor] is null on the last page. */
data class FeedPage(
    val items: List<PostSummary>,
    val nextCursor: String?,
)

/** A search hit; only `ACTIVE` posts are searched, so `author` is always present. */
data class SearchResult(
    val id: UUID,
    val title: String,
    val categoryId: UUID,
    val author: AuthorResponse?,
    val score: Int,
    val createdAt: Instant,
)

/** [nextCursor] is null on the last page. */
data class SearchPage(
    val items: List<SearchResult>,
    val nextCursor: String?,
)

/** Text is trimmed before the length rules apply; the body keeps the indentation of its first line ([MarkdownSource]). */
class CreatePostRequest(
    title: String?,
    body: String?,
    attachmentIds: List<UUID>?,
) {
    @field:NotNull
    @field:Size(min = 3, max = 150)
    val title: String? = title?.trim()

    @field:Schema(description = BODY_FORMAT)
    @field:Size(max = 10000)
    val body: String? = body?.let { MarkdownSource(it).trimmed }

    @field:Schema(description = "Confirmed attachments of the author, in the order they are shown")
    val attachmentIds: List<UUID>? = attachmentIds
}

class UpdatePostRequest(
    title: String?,
    body: String?,
    attachmentIds: List<UUID>?,
) {
    @field:Size(min = 3, max = 150)
    val title: String? = title?.trim()

    @field:Schema(description = BODY_FORMAT)
    @field:Size(max = 10000)
    val body: String? = body?.let { MarkdownSource(it).trimmed }

    @field:Schema(description = "The whole new list of attachments, in the order shown; `[]` removes all, left out keeps them")
    val attachmentIds: List<UUID>? = attachmentIds
}

@RestController
@RequestMapping("/api/v1")
class PostController(
    private val posts: PostServiceImpl,
) {
    @PostMapping("/categories/{categoryId}/posts", produces = ["application/json"])
    @Operation(operationId = "createPost", tags = ["posts"])
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid body (`validation_failed`) or HTML or an image outside code (`html_not_allowed`, `image_not_allowed`), " +
                "or a bare address of another scheme (`link_not_allowed`)",
    )
    @ApiResponse(
        responseCode = "403",
        description = "Banned (`user_banned`) or the category is closed to the user's course (`course_not_allowed`)",
    )
    @ApiResponse(responseCode = "404", description = "Unknown category (code `category_not_found`)")
    @ApiResponse(
        responseCode = "422",
        description =
            "An attachment cannot be used (`attachment_not_usable`), or more than 5 attachments or 1 video " +
                "(`attachment_limit_exceeded`)",
    )
    fun create(
        @PathVariable categoryId: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        authentication: Authentication,
        @Valid @RequestBody request: CreatePostRequest,
    ): PostResponse =
        posts.create(
            categoryId,
            jwt.subjectId,
            requireNotNull(request.title),
            request.body.orEmpty(),
            authentication.isStaff(),
            request.attachmentIds.orEmpty(),
        )

    @GetMapping("/categories/{categoryId}/posts", produces = ["application/json"])
    @Operation(operationId = "listCategoryPosts", tags = ["posts"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(
        responseCode = "400",
        description = "Bad `limit`, `sort` or `period` (`validation_failed`) or a bad cursor (`invalid_cursor`)",
    )
    @ApiResponse(responseCode = "404", description = "Unknown category (code `category_not_found`)")
    fun feed(
        @PathVariable categoryId: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Parameter(schema = Schema(allowableValues = ["new", "top", "hot"], defaultValue = "new"))
        @RequestParam(required = false)
        sort: String?,
        @Parameter(schema = Schema(allowableValues = ["day", "week", "month", "all"], defaultValue = "week"))
        @RequestParam(required = false) period: String?,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
    ): FeedPage = posts.feed(categoryId, jwt.subjectId, FeedSort.parse(sort), period ?: "week", cursor, limit ?: 20)

    @GetMapping("/posts", produces = ["application/json"])
    @Operation(operationId = "listPosts", tags = ["posts"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(
        responseCode = "400",
        description = "Bad `limit`, `sort` or `period` (`validation_failed`) or a bad cursor (`invalid_cursor`)",
    )
    @ApiResponse(responseCode = "404", description = "`categoryId` names no category (code `category_not_found`)")
    fun list(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) categoryId: UUID?,
        @Parameter(schema = Schema(allowableValues = ["new", "top", "hot"], defaultValue = "new"))
        @RequestParam(required = false)
        sort: String?,
        @Parameter(schema = Schema(allowableValues = ["day", "week", "month", "all"], defaultValue = "week"))
        @RequestParam(required = false) period: String?,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
    ): FeedPage = posts.feed(categoryId, jwt.subjectId, FeedSort.parse(sort), period ?: "week", cursor, limit ?: 20)

    @GetMapping("/posts/search", produces = ["application/json"])
    @Operation(operationId = "searchPosts", tags = ["posts"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Bad `q` or `limit` (`validation_failed`) or a bad cursor (`invalid_cursor`)")
    @ApiResponse(responseCode = "404", description = "Unknown `categoryId` (code `category_not_found`)")
    fun search(
        @Parameter(required = true, schema = Schema(type = "string", minLength = 2, maxLength = 100))
        @RequestParam(required = false) q: String?,
        @RequestParam(required = false) categoryId: UUID?,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
    ): SearchPage = posts.search(q, categoryId, cursor, limit)

    @GetMapping("/posts/{id}", produces = ["application/json"])
    @Operation(operationId = "getPost", tags = ["posts"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    fun get(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
    ): PostResponse = posts.get(id, jwt.subjectId)

    @PatchMapping("/posts/{id}", produces = ["application/json"])
    @Operation(operationId = "updatePost", tags = ["posts"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid body or none of title, body and attachmentIds sent (`validation_failed`), " +
                "or HTML or an image outside code (`html_not_allowed`, `image_not_allowed`), " +
                "or a bare address of another scheme (`link_not_allowed`)",
    )
    @ApiResponse(responseCode = "403", description = "Not the author (`not_author`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    @ApiResponse(responseCode = "409", description = "Post deleted or removed (code `content_removed`)")
    @ApiResponse(
        responseCode = "422",
        description =
            "More than 15 minutes after creation (`edit_window_closed`), an attachment cannot be used (`attachment_not_usable`) " +
                "or more than 5 attachments or 1 video (`attachment_limit_exceeded`)",
    )
    fun edit(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: UpdatePostRequest,
    ): PostResponse = posts.edit(id, jwt.subjectId, request.title, request.body, request.attachmentIds)

    /** Under `/moderation`, so only MODERATOR and ADMIN reach it. */
    @GetMapping("/moderation/posts/{id}/attachments", produces = ["application/json"])
    @Operation(operationId = "listPostAttachmentsForModeration", tags = ["moderation"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "403", description = "Not a moderator or admin")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    fun attachmentsForModeration(
        @PathVariable id: UUID,
    ): List<PostAttachmentResponse> = posts.attachmentsForModeration(id)

    @DeleteMapping("/posts/{id}")
    @Operation(operationId = "deletePost", tags = ["posts"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "403", description = "Not the author (`not_author`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    @ApiResponse(responseCode = "409", description = "Post deleted or removed (code `content_removed`)")
    fun delete(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
    ) = posts.delete(id, jwt.subjectId)
}
