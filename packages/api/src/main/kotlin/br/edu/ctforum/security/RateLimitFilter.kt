package br.edu.ctforum.security

import br.edu.ctforum.shared.ProblemWriter
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/**
 * Spends one token per attempt on a counted route (plan phase-3, round 2: a rejected attempt counts too) and answers
 * 429 `rate_limited` with `Retry-After` when the bucket is empty. It runs right after the ban check, so identity
 * errors come first. Not a Spring bean: `SecurityConfig` adds it to the chain.
 */
class RateLimitFilter(
    private val limiter: RateLimiter,
    private val problems: ProblemWriter,
) : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        RateLimitRoutes.actionFor(request.method, request.requestURI) == null

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val jwt = SecurityContextHolder.getContext().authentication?.principal as? Jwt
        val action = RateLimitRoutes.actionFor(request.method, request.requestURI)
        if (jwt != null && action != null) {
            val decision = limiter.tryAcquire(UUID.fromString(requireNotNull(jwt.subject)), action)
            if (decision is RateDecision.Limited) {
                response.setHeader("Retry-After", decision.retryAfterSeconds.toString())
                problems.write(
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    HttpStatus.TOO_MANY_REQUESTS.reasonPhrase,
                    "Too many requests for this action. Try again in ${decision.retryAfterSeconds} seconds.",
                    "rate_limited",
                )
                return
            }
        }
        chain.doFilter(request, response)
    }
}
