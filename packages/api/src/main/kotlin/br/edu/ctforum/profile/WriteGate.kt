package br.edu.ctforum.profile

import br.edu.ctforum.shared.ApiException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.util.UUID

/**
 * The one synchronous check that a banned user cannot write (AD-008 §5, plan phase-1 criterion 43).
 * It runs before argument binding, so a banned caller gets `user_banned` ahead of any validation, and a new
 * write route is covered without anyone remembering to call it. It also makes sure the caller has a profile.
 */
@Component
class WriteGate(
    private val profiles: ProfileService,
) : HandlerInterceptor {
    override fun preHandle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
    ): Boolean {
        if (request.method in SAFE_METHODS) return true
        val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt ?: return true
        val profile = profiles.ensureProfile(UUID.fromString(requireNotNull(jwt.subject)), jwt.getClaimAsString("preferred_username"))
        if (profile.banned) throw ApiException(HttpStatus.FORBIDDEN, "user_banned", "Your account is banned and cannot write.")
        return true
    }

    private companion object {
        val SAFE_METHODS = setOf("GET", "HEAD", "OPTIONS")
    }
}

@Configuration
class WriteGateConfig(
    private val gate: WriteGate,
) : WebMvcConfigurer {
    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(gate).addPathPatterns("/api/v1/**")
    }
}
