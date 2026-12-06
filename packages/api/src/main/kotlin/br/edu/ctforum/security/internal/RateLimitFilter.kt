package br.edu.ctforum.security.internal

import br.edu.ctforum.shared.ProblemWriter
import br.edu.ctforum.shared.RequestPaths
import br.edu.ctforum.shared.isStaff
import br.edu.ctforum.shared.subjectId
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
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
    private val routes: RateLimitRoutesImpl,
    private val problems: ProblemWriter,
    private val paths: RequestPaths,
) : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest): Boolean = routes.actionFor(request.method, paths.routed(request)) == null

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val authentication = SecurityContextHolder.getContext().authentication
        val jwt = authentication?.principal as? Jwt
        val action = routes.actionFor(request.method, paths.routed(request))
        // Moderators and admins are not limited and never get a bucket (plan phase-3 criterion 14).
        if (jwt != null && action != null && !authentication.isStaff()) {
            val decision = limiter.tryAcquire(jwt.subjectId, action)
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
