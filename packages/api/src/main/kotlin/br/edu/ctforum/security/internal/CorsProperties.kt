package br.edu.ctforum.security.internal

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Origins whose browsers may call the API (`FORUM_CORS_ALLOWED_ORIGINS`, comma-separated, exact match including scheme
 * and port). Empty by default: with nothing configured no origin is allowed (AD-075).
 */
@ConfigurationProperties("forum.cors")
data class CorsProperties(
    val allowedOrigins: List<String> = emptyList(),
)
