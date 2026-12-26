package br.edu.ctforum.security.http

import br.edu.ctforum.security.core.RateLimitRoutes
import br.edu.ctforum.security.core.RateLimiter
import br.edu.ctforum.shared.error.ProblemWriter
import jakarta.servlet.Filter
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler
import org.springframework.security.web.firewall.StrictHttpFirewall

@Configuration
class SecurityConfig(
    private val problemWriter: ProblemWriter,
    private val writeGate: WriteGate,
    private val erasedAccounts: ErasedAccountGate,
    private val rateLimiter: RateLimiter,
    private val rateLimitRoutes: RateLimitRoutes,
    @param:Value($$"${forum.docs.enabled:false}") private val docsEnabled: Boolean,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http {
            csrf { disable() }
            cors { }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                authorize(HttpMethod.POST, "/api/v1/categories", hasRole("ADMIN"))
                authorize(HttpMethod.PATCH, "/api/v1/categories/*", hasRole("ADMIN"))
                authorize(HttpMethod.POST, "/api/v1/courses", hasRole("ADMIN"))
                authorize(HttpMethod.PATCH, "/api/v1/courses/*", hasRole("ADMIN"))
                authorize("/api/v1/moderation/**", hasAnyRole("MODERATOR", "ADMIN"))
                authorize("/api/v1/admin/**", hasRole("ADMIN"))
                authorize("/api/v1/**", authenticated)
                authorize("/health", permitAll)
                // The docs exist only while switched on (AD-066); with them off these routes are not registered at all.
                if (docsEnabled) {
                    authorize("/docs", permitAll)
                    authorize("/docs/**", permitAll)
                    authorize("/v3/api-docs", permitAll)
                    authorize("/v3/api-docs/**", permitAll)
                }
                // Not permitAll and not denyAll: a route nobody mapped is 401 for a stranger and 404 for a signed-in user.
                authorize(anyRequest, authenticated)
            }
            oauth2ResourceServer {
                jwt { jwtAuthenticationConverter = RealmRoleConverter() }
                authenticationEntryPoint = unauthenticated()
                accessDeniedHandler = forbidden()
            }
            exceptionHandling {
                authenticationEntryPoint = unauthenticated()
                accessDeniedHandler = forbidden()
            }
        }
        // First thing after the token is read: a deleted account does nothing, and no profile is created for it.
        http.addFilterAfter(erasedAccounts, BearerTokenAuthenticationFilter::class.java)
        // Before authorization: a banned user is refused ahead of the role check (criterion 43).
        http.addFilterAfter(writeGate, erasedAccounts.javaClass)
        // After the ban check: user_banned wins over rate_limited (plan phase-3 criterion 16).
        http.addFilterAfter(RateLimitFilter(rateLimiter, rateLimitRoutes, problemWriter), writeGate.javaClass)
        return http.build()
    }

    /** Every method Spring reads, `QUERY` included, reaches the routes, so one they do not have answers 405. */
    @Bean
    fun firewall() =
        StrictHttpFirewall().apply {
            setAllowedHttpMethods(listOf("GET", "HEAD", "OPTIONS", "QUERY", "POST", "PUT", "PATCH", "DELETE"))
        }

    /** The gates are beans, and run in the chain above only: not also as filters of the servlet container. */
    @Bean
    fun writeGateOutsideTheContainer() = onlyInTheChain(writeGate)

    @Bean
    fun erasedAccountsOutsideTheContainer() = onlyInTheChain(erasedAccounts)

    private fun onlyInTheChain(filter: Filter) = FilterRegistrationBean(filter).apply { isEnabled = false }

    private fun unauthenticated() =
        AuthenticationEntryPoint { _, response, _ ->
            response.setHeader("WWW-Authenticate", "Bearer")
            val detail = "A valid bearer token is required."
            problemWriter.write(response, HttpStatus.UNAUTHORIZED, detail, title = "Authentication required")
        }

    private fun forbidden() =
        AccessDeniedHandler { _, response, _ ->
            val detail = "You do not have the role required for this route."
            problemWriter.write(response, HttpStatus.FORBIDDEN, detail, title = "Access denied")
        }
}
