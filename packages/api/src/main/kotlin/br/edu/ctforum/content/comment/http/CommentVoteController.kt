package br.edu.ctforum.content.comment.http

import br.edu.ctforum.content.comment.core.CommentVoteService
import br.edu.ctforum.content.core.VoteRequest
import br.edu.ctforum.content.core.VoteResponse
import br.edu.ctforum.shared.web.isStaff
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@Tag(name = "comments")
@RequestMapping("/api/v1")
class CommentVoteController(
    private val votes: CommentVoteService,
) {
    @PutMapping("/comments/{id}/vote", produces = ["application/json"])
    @Operation(operationId = "voteComment")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "`value` is not 1 or -1 (code `validation_failed`)")
    @ApiResponse(
        responseCode = "403",
        description = "Banned (`user_banned`) or the category is closed to the user's course (`course_not_allowed`)",
    )
    @ApiResponse(responseCode = "404", description = "Unknown comment (code `comment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Comment deleted or removed (code `content_removed`)")
    fun vote(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        authentication: Authentication,
        @Valid @RequestBody request: VoteRequest,
    ): VoteResponse = votes.vote(id, jwt.subjectId, requireNotNull(request.value), authentication.isStaff())

    @DeleteMapping("/comments/{id}/vote", produces = ["application/json"])
    @Operation(operationId = "removeCommentVote")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown comment (code `comment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Comment deleted or removed (code `content_removed`)")
    fun unvote(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
    ): VoteResponse = votes.unvote(id, jwt.subjectId)
}
