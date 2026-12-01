package br.edu.ctforum.content

import io.swagger.v3.oas.annotations.responses.ApiResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** The target's `score` after the change and the caller's own vote (0 when none). */
data class VoteResponse(
    val score: Int,
    val myVote: Int,
)

/** `value` must be 1 or -1; the service rejects anything else with `validation_failed`. */
class VoteRequest(
    @field:NotNull val value: Int?,
)

@RestController
@RequestMapping("/api/v1")
class PostVoteController(
    private val votes: PostVoteService,
) {
    @PutMapping("/posts/{id}/vote", produces = ["application/json"])
    @ApiResponse(responseCode = "400", description = "`value` is not 1 or -1 (code `validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    @ApiResponse(responseCode = "409", description = "Post deleted or removed (code `content_removed`)")
    fun vote(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: VoteRequest,
    ): VoteResponse = votes.vote(id, UUID.fromString(requireNotNull(jwt.subject)), requireNotNull(request.value))

    @DeleteMapping("/posts/{id}/vote", produces = ["application/json"])
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    @ApiResponse(responseCode = "409", description = "Post deleted or removed (code `content_removed`)")
    fun unvote(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
    ): VoteResponse = votes.unvote(id, UUID.fromString(requireNotNull(jwt.subject)))
}
