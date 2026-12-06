package br.edu.ctforum.profile.internal

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.ProblemWriter
import br.edu.ctforum.shared.RequestPaths
import br.edu.ctforum.shared.subjectId
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/**
 * The one synchronous check that a banned user cannot write (AD-008 section 5, AD-010, plan phase-1 criterion 43).
 * It is a security filter placed right after the bearer token is read and before authorization, so a banned caller
 * gets `user_banned` ahead of the role check and of any validation, and a new write route is covered without anyone
 * remembering to call it; the routes open to a banned user are listed in [ProfilePolicy]. It also makes sure the
 * caller has a profile. Not a Spring bean: `SecurityConfig` gets it from [br.edu.ctforum.profile.WriteGate] and adds
 * it to the chain, so the servlet container does not register it a second time.
 */
class WriteGateFilter(
    private val profiles: ProfileServiceImpl,
    private val problems: ProblemWriter,
    private val paths: RequestPaths,
) : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.method in SAFE_METHODS || !paths.routed(request).startsWith("/api/v1/")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt
        if (jwt != null) {
            val profile = profiles.ensureProfile(jwt.subjectId, jwt.getClaimAsString("preferred_username"))
            try {
                if (!ProfilePolicy.isOpenToBanned(request.method, paths.routed(request))) ProfilePolicy.requireCanWrite(profile)
            } catch (e: ApiException) {
                problems.write(response, e.status, e.status.reasonPhrase, e.detail, e.code)
                return
            }
        }
        chain.doFilter(request, response)
    }

    private companion object {
        val SAFE_METHODS = setOf("GET", "HEAD", "OPTIONS")
    }
}
