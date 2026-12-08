package br.edu.ctforum.security.internal

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import java.time.Duration

/**
 * CORS for the SPA served from another origin (AD-075). Bearer tokens only, so no credentials; the methods are the ones
 * the controllers map and the headers the web client sends. Spring Security runs the filter before the token is read,
 * so a preflight needs no token. A browser from an origin not listed gets Spring's own 403 without CORS headers.
 */
@Configuration
class CorsConfig(
    private val properties: CorsProperties,
) {
    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val configuration =
            CorsConfiguration().apply {
                allowedOrigins = properties.allowedOrigins
                allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE")
                allowedHeaders = listOf("Authorization", "Content-Type")
                // A cross-origin page reads no other header; without this it cannot tell how long a 429 asks to wait.
                exposedHeaders = listOf("Retry-After")
                allowCredentials = false
                maxAge = Duration.ofHours(1).seconds
            }
        return UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/**", configuration) }
    }
}
