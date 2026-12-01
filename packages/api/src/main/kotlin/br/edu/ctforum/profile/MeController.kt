package br.edu.ctforum.profile

import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class MeResponse(
    val id: UUID,
    val nickname: String,
    val roles: List<String>,
    val banned: Boolean,
)

data class ChangeNicknameRequest(
    @field:NotNull
    @field:Pattern(regexp = "^[A-Za-z0-9_]{3,30}$")
    val nickname: String?,
)

@RestController
@RequestMapping("/api/v1")
class MeController(
    private val profiles: ProfileService,
) {
    @GetMapping("/me", produces = ["application/json"])
    fun me(authentication: Authentication): MeResponse {
        val jwt = authentication.principal as Jwt
        val profile = profiles.ensureProfile(UUID.fromString(requireNotNull(jwt.subject)), jwt.getClaimAsString("preferred_username"))
        return response(profile, authentication)
    }

    @PatchMapping("/me", consumes = ["application/json"], produces = ["application/json"])
    fun changeNickname(
        authentication: Authentication,
        @Valid @RequestBody request: ChangeNicknameRequest,
    ): MeResponse {
        val jwt = authentication.principal as Jwt
        val profile = profiles.changeNickname(UUID.fromString(requireNotNull(jwt.subject)), requireNotNull(request.nickname))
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
        return MeResponse(profile.sub, profile.nickname, roles, profile.banned)
    }
}
