package br.edu.ctforum.security.internal

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder
import java.time.Duration

object JwtValidation {
    /** Issuer and expiry only (no `aud` check in phase 0); zero clock skew, so a token expired 1s ago is rejected. */
    fun validator(issuer: String): OAuth2TokenValidator<Jwt> =
        DelegatingOAuth2TokenValidator(JwtTimestampValidator(Duration.ZERO), JwtIssuerValidator(issuer))
}

@Configuration
class JwtDecoderConfig {
    /** Lazy: the Keycloak discovery document is fetched on the first token, so the API boots without Keycloak. */
    @Bean
    fun jwtDecoder(
        @Value($$"${spring.security.oauth2.resourceserver.jwt.issuer-uri}") issuer: String,
    ): JwtDecoder =
        SupplierJwtDecoder {
            NimbusJwtDecoder.withIssuerLocation(issuer).build().also { it.setJwtValidator(JwtValidation.validator(issuer)) }
        }
}
