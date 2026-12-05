package br.edu.ctforum.security.internal

import br.edu.ctforum.profile.WriteGate
import br.edu.ctforum.shared.ProblemWriter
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

@Configuration
class SecurityConfig(
    private val problemWriter: ProblemWriter,
    private val writeGate: WriteGate,
    private val rateLimiter: RateLimiter,
    private val rateLimitRoutes: RateLimitRoutesImpl,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http {
            csrf { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                authorize(HttpMethod.POST, "/api/v1/categories", hasRole("ADMIN"))
                authorize(HttpMethod.PATCH, "/api/v1/categories/*", hasRole("ADMIN"))
                authorize(HttpMethod.POST, "/api/v1/courses", hasRole("ADMIN"))
                authorize(HttpMethod.PATCH, "/api/v1/courses/*", hasRole("ADMIN"))
                authorize("/api/v1/moderation/**", hasAnyRole("MODERATOR", "ADMIN"))
                authorize("/api/v1/**", authenticated)
                authorize(anyRequest, permitAll)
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
        val gate = writeGate.filter()
        // After the token is read, before authorization: a banned user is refused ahead of the role check (criterion 43).
        http.addFilterAfter(gate, BearerTokenAuthenticationFilter::class.java)
        // After the ban check: user_banned wins over rate_limited (plan phase-3 criterion 16).
        http.addFilterAfter(RateLimitFilter(rateLimiter, rateLimitRoutes, problemWriter), gate.javaClass)
        return http.build()
    }

    private fun unauthenticated() =
        AuthenticationEntryPoint { _, response, _ ->
            response.setHeader("WWW-Authenticate", "Bearer")
            problemWriter.write(response, HttpStatus.UNAUTHORIZED, "Authentication required", "A valid bearer token is required.")
        }

    private fun forbidden() =
        AccessDeniedHandler { _, response, _ ->
            problemWriter.write(response, HttpStatus.FORBIDDEN, "Access denied", "You do not have the role required for this route.")
        }
}
