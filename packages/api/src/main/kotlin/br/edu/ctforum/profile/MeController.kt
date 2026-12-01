package br.edu.ctforum.profile

import org.springframework.security.core.Authentication
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class MeResponse(
    val id: UUID,
    val nickname: String,
    val roles: List<String>,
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
        val roles =
            authentication.authorities
                .mapNotNull { it.authority }
                .filter { it.startsWith("ROLE_") } // Spring Security 7 also adds FACTOR_* authorities
                .map { it.removePrefix("ROLE_") }
                .sorted()
        return MeResponse(profile.sub, profile.nickname, roles)
    }
}
