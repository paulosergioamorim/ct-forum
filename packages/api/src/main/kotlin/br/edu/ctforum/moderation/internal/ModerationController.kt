package br.edu.ctforum.moderation.internal

import br.edu.ctforum.shared.subjectId
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.Operation
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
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
@RequestMapping("/api/v1")
class ModerationController(
    private val moderation: ModerationService,
) {
    @PutMapping("/moderation/users/{sub}/ban", consumes = ["application/json"])
    @Operation(operationId = "banUser", tags = ["moderation"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun ban(
        authentication: Authentication,
        @PathVariable sub: UUID,
        @Valid @RequestBody request: ReasonRequest,
    ) = moderation.ban(actor(authentication), sub, requireNotNull(request.reason))

    @DeleteMapping("/moderation/users/{sub}/ban")
    @Operation(operationId = "unbanUser", tags = ["moderation"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unban(
        authentication: Authentication,
        @PathVariable sub: UUID,
    ) = moderation.unban(actor(authentication), sub)

    @PostMapping("/moderation/posts/{id}/removal", consumes = ["application/json"])
    @Operation(operationId = "removePost", tags = ["moderation"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removePost(
        authentication: Authentication,
        @PathVariable id: UUID,
        @Valid @RequestBody request: ReasonRequest,
    ) = moderation.removePost(actor(authentication), id, requireNotNull(request.reason))

    @PostMapping("/moderation/comments/{id}/removal", consumes = ["application/json"])
    @Operation(operationId = "removeComment", tags = ["moderation"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeComment(
        authentication: Authentication,
        @PathVariable id: UUID,
        @Valid @RequestBody request: ReasonRequest,
    ) = moderation.removeComment(actor(authentication), id, requireNotNull(request.reason))

    private fun actor(authentication: Authentication) = (authentication.principal as Jwt).subjectId
}
