package br.edu.ctforum.content.comment.internal

import br.edu.ctforum.content.AuthorResponse
import br.edu.ctforum.content.BODY_FORMAT
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.MarkdownSource
import br.edu.ctforum.shared.isStaff
import br.edu.ctforum.shared.subjectId
import com.fasterxml.jackson.annotation.JsonInclude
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

/**
 * A comment; `body` and `author` are null unless `status` is `ACTIVE`. `replies` (the whole subtree, oldest first)
 * is present only in the listing.
 */
data class CommentResponse(
    val id: UUID,
    val postId: UUID,
    val parentId: UUID?,
    val depth: Int,
    val body: String?,
    val author: AuthorResponse?,
    val score: Int,
    val myVote: Int,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    val replies: List<CommentResponse>?,
)

/** A page of root comments; `nextCursor` is null on the last page. */
data class CommentPageResponse(
    val items: List<CommentResponse>,
    val nextCursor: String?,
)

/** The body is trimmed before the length rule applies (AD-013), keeping the indentation of its first line. */
class CreateCommentRequest(
    body: String?,
    val parentId: UUID?,
) {
    @field:NotNull
    @field:Schema(description = BODY_FORMAT)
    @field:Size(min = 1, max = 5000)
    val body: String? = body?.let { MarkdownSource(it).trimmed }
}

class UpdateCommentRequest(
    body: String?,
) {
    @field:NotNull
    @field:Schema(description = BODY_FORMAT)
    @field:Size(min = 1, max = 5000)
    val body: String? = body?.let { MarkdownSource(it).trimmed }
}

@RestController
@RequestMapping("/api/v1")
class CommentController(
    private val comments: CommentServiceImpl,
) {
    @PostMapping("/posts/{postId}/comments", produces = ["application/json"])
    @Operation(operationId = "createComment", tags = ["comments"])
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
    @ApiResponse(responseCode = "404", description = "Unknown post (`post_not_found`) or parent (`comment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Post or parent deleted or removed (code `content_removed`)")
    @ApiResponse(responseCode = "422", description = "The parent is at level 6 (code `max_depth_exceeded`)")
    fun create(
        @PathVariable postId: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        authentication: Authentication,
        @Valid @RequestBody request: CreateCommentRequest,
    ): CommentResponse = comments.create(postId, jwt.subjectId, requireNotNull(request.body), request.parentId, authentication.isStaff())

    @GetMapping("/posts/{postId}/comments", produces = ["application/json"])
    @Operation(operationId = "listComments", tags = ["comments"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "`limit` outside 1-50 (`validation_failed`) or a bad `cursor` (`invalid_cursor`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    fun list(
        @PathVariable postId: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
    ): CommentPageResponse = comments.list(postId, jwt.subjectId, cursor, limit)

    @PatchMapping("/comments/{id}", produces = ["application/json"])
    @Operation(operationId = "updateComment", tags = ["comments"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid body (`validation_failed`) or HTML or an image outside code (`html_not_allowed`, `image_not_allowed`), " +
                "or a bare address of another scheme (`link_not_allowed`)",
    )
    @ApiResponse(responseCode = "403", description = "Not the author (`not_author`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown comment (code `comment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Comment deleted or removed (code `content_removed`)")
    @ApiResponse(responseCode = "422", description = "More than 15 minutes after creation (code `edit_window_closed`)")
    fun edit(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: UpdateCommentRequest,
    ): CommentResponse = comments.edit(id, jwt.subjectId, requireNotNull(request.body))

    @DeleteMapping("/comments/{id}")
    @Operation(operationId = "deleteComment", tags = ["comments"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "403", description = "Not the author (`not_author`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown comment (code `comment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Comment deleted or removed (code `content_removed`)")
    fun delete(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
    ) = comments.delete(id, jwt.subjectId)
}
