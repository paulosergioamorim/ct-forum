package br.edu.ctforum.moderation

import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** `reason` is 3-300 characters after `trim`; the trimmed value is what gets validated and stored. */
class BanRequest(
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
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun ban(
        authentication: Authentication,
        @PathVariable sub: UUID,
        @Valid @RequestBody request: BanRequest,
    ) = moderation.ban(actor(authentication), sub, requireNotNull(request.reason))

    @DeleteMapping("/moderation/users/{sub}/ban")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unban(
        authentication: Authentication,
        @PathVariable sub: UUID,
    ) = moderation.unban(actor(authentication), sub)

    private fun actor(authentication: Authentication) = UUID.fromString(requireNotNull((authentication.principal as Jwt).subject))
}
