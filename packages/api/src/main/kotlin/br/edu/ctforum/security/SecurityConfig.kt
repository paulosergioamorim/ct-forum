package br.edu.ctforum.security

import br.edu.ctforum.shared.ProblemWriter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.access.AccessDeniedHandler

@Configuration
class SecurityConfig(
    private val problemWriter: ProblemWriter,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http {
            csrf { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                authorize("/api/v1/admin/**", hasRole("ADMIN"))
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
        return http.build()
    }

    private fun unauthenticated() =
        AuthenticationEntryPoint { _, response, _ ->
            response.setHeader("WWW-Authenticate", "Bearer")
            problemWriter.write(response, HttpStatus.UNAUTHORIZED, "unauthenticated", "Authentication required")
        }

    private fun forbidden() =
        AccessDeniedHandler { _, response, _ ->
            problemWriter.write(response, HttpStatus.FORBIDDEN, "forbidden", "Access denied")
        }
}
