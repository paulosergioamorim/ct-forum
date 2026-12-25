package br.edu.ctforum.moderation.http

import br.edu.ctforum.moderation.core.ModerationService
import br.edu.ctforum.shared.web.subjectId
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** `reason` of a ban or a removal: 3-300 characters after `trim`; the trimmed value is what gets validated and stored. */
class ReasonRequest(
    @JsonProperty("reason") reason: String?,
) {
    @field:NotNull
    @field:Size(min = 3, max = 300)
    val reason: String? = reason?.trim()
}

@RestController
@Tag(name = "moderation")
@RequestMapping("/api/v1")
class ModerationController(
    private val moderation: ModerationService,
) {
    @PutMapping("/moderation/users/{sub}/ban", consumes = ["application/json"])
    @Operation(operationId = "banUser")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(responseCode = "404", description = "Unknown user (`user_not_found`)")
    @ApiResponse(responseCode = "422", description = "The caller (`cannot_ban_self`)")
    fun ban(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable sub: UUID,
        @Valid @RequestBody request: ReasonRequest,
    ) = moderation.ban(jwt.subjectId, sub, requireNotNull(request.reason))

    @DeleteMapping("/moderation/users/{sub}/ban")
    @Operation(operationId = "unbanUser")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "404", description = "Unknown user (`user_not_found`)")
    fun unban(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable sub: UUID,
    ) = moderation.unban(jwt.subjectId, sub)

    @PostMapping("/moderation/posts/{id}/removal", consumes = ["application/json"])
    @Operation(operationId = "removePost")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (`post_not_found`)")
    @ApiResponse(responseCode = "409", description = "Post already deleted or removed (`content_removed`)")
    fun removePost(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
        @Valid @RequestBody request: ReasonRequest,
    ) = moderation.removePost(jwt.subjectId, id, requireNotNull(request.reason))

    @PostMapping("/moderation/comments/{id}/removal", consumes = ["application/json"])
    @Operation(operationId = "removeComment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(responseCode = "404", description = "Unknown comment (`comment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Comment already deleted or removed (`content_removed`)")
    fun removeComment(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
        @Valid @RequestBody request: ReasonRequest,
    ) = moderation.removeComment(jwt.subjectId, id, requireNotNull(request.reason))
}
