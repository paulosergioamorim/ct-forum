package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Pattern
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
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
)

/** At least one field must be sent; an omitted or `null` field is left as it is (AD-013). */
data class UpdateMeRequest(
    @field:Pattern(regexp = "^[A-Za-z0-9_]{3,30}$")
    val nickname: String?,
    val courseId: UUID?,
)

@RestController
@Tag(name = "me")
@RequestMapping("/api/v1")
class MeController(
    private val profiles: ProfileServiceImpl,
) {
    @GetMapping("/me", produces = ["application/json"])
    @Operation(operationId = "getMe")
    @ResponseStatus(HttpStatus.OK)
    fun me(authentication: Authentication): MeResponse {
        val jwt = authentication.principal as Jwt
        val profile = profiles.ensureProfile(jwt.subjectId, jwt.getClaimAsString("preferred_username"))
        return response(profile, authentication)
    }

    @PatchMapping("/me", consumes = ["application/json"], produces = ["application/json"])
    @Operation(operationId = "updateMe")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Invalid body, or neither `nickname` nor `courseId` sent (code `validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown course (code `course_not_found`)")
    @ApiResponse(responseCode = "409", description = "Nickname in use (code `nickname_taken`)")
    fun update(
        authentication: Authentication,
        @Valid @RequestBody request: UpdateMeRequest,
    ): MeResponse {
        if (request.nickname == null && request.courseId == null) {
            throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "Send a nickname, a courseId, or both.")
        }
        val jwt = authentication.principal as Jwt
        val profile = profiles.updateMe(jwt.subjectId, request.nickname, request.courseId)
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
        return MeResponse(profile.sub, profile.nickname, roles, profile.banned, profile.courseId)
    }
}
