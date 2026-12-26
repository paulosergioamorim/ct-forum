package br.edu.ctforum.profile.http

import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.profile.core.UserProfileDto
import br.edu.ctforum.shared.markdown.MarkdownSource
import br.edu.ctforum.shared.web.subjectId
import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class MeResponse(
    val id: UUID,
    val nickname: String,
    val roles: List<String>,
    val banned: Boolean,
    val courseId: UUID?,
    val about: String?,
    val bio: String?,
    /** A url valid for 5 minutes; absent when the user has no photo. */
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    val avatarUrl: String? = null,
)

/**
 * At least one field must be sent; an omitted or `null` field is left as it is (AD-013). `about` and `bio` are trimmed
 * before their bounds apply, and an empty one clears the field; `about` is a single line, `bio` is Markdown.
 */
class UpdateMeRequest(
    @field:Pattern(regexp = "^[A-Za-z0-9_]{3,30}$")
    val nickname: String?,
    val courseId: UUID?,
    @JsonProperty("about") about: String?,
    @JsonProperty("bio") bio: String?,
) {
    @field:Size(max = 160)
    @field:Pattern(regexp = "[^\\r\\n]*")
    val about: String? = about?.trim()

    @field:Size(max = 5000)
    val bio: String? = bio?.let { MarkdownSource(it).trimmed }
}

@RestController
@Tag(name = "me")
@RequestMapping("/api/v1")
class MeController(
    private val profiles: ProfileService,
    private val attachments: AttachmentService,
) {
    @GetMapping("/me", produces = ["application/json"])
    @Operation(operationId = "getMe")
    @ResponseStatus(HttpStatus.OK)
    fun me(
        @AuthenticationPrincipal jwt: Jwt,
        authentication: Authentication,
    ): MeResponse {
        val profile = profiles.ensureProfile(jwt.subjectId, jwt.getClaimAsString("preferred_username"))
        return response(profile, authentication)
    }

    @PatchMapping("/me", consumes = ["application/json"], produces = ["application/json"])
    @Operation(operationId = "updateMe")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(
        responseCode = "400",
        description =
            "Invalid body, or none of `nickname`, `courseId`, `about` and `bio` sent (`validation_failed`); a `bio` with " +
                "HTML (`html_not_allowed`), an image (`image_not_allowed`) or a bare address of another scheme (`link_not_allowed`)",
    )
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown course (code `course_not_found`)")
    @ApiResponse(responseCode = "409", description = "Nickname in use (code `nickname_taken`)")
    fun update(
        @AuthenticationPrincipal jwt: Jwt,
        authentication: Authentication,
        @Valid @RequestBody request: UpdateMeRequest,
    ): MeResponse {
        val profile = profiles.updateMe(jwt.subjectId, request.nickname, request.courseId, request.about, request.bio)
        return response(profile, authentication)
    }

    private fun response(
        profile: UserProfileDto,
        authentication: Authentication,
    ): MeResponse {
        val roles =
            authentication.authorities
                .mapNotNull { it.authority }
                .filter { it.startsWith("ROLE_") } // Spring Security 7 also adds FACTOR_* authorities
                .map { it.removePrefix("ROLE_") }
                .sorted()
        return MeResponse(
            profile.sub,
            profile.nickname,
            roles,
            profile.banned,
            profile.courseId,
            profile.about,
            profile.bio,
            attachments.avatarUrls(setOf(profile.sub))[profile.sub],
        )
    }
}
