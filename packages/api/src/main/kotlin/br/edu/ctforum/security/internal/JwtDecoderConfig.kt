package br.edu.ctforum.security.internal

import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder
import java.time.Duration

object JwtValidation {
    /**
     * Expiry, issuer and audience (AD-065): a token is for this API only when its `aud` names [audience], so a token the
     * realm signed for another client is refused. Zero clock skew, so a token expired 1s ago is rejected.
     */
    fun validator(
        issuer: String,
        audience: String,
    ): OAuth2TokenValidator<Jwt> =
        DelegatingOAuth2TokenValidator(
            JwtTimestampValidator(Duration.ZERO),
            JwtIssuerValidator(issuer),
            OAuth2TokenValidator { jwt ->
                if (audience in jwt.audience.orEmpty()) {
                    OAuth2TokenValidatorResult.success()
                } else {
                    OAuth2TokenValidatorResult.failure(OAuth2Error("invalid_token", "The token is not for this API.", null))
                }
            },
        )
}

@Configuration
class JwtDecoderConfig {
    /**
     * Lazy: the Keycloak discovery document is fetched on the first token, so the API boots without Keycloak.
     * [jwkSetUri] is for an API that reaches Keycloak by another address than the issuer's, as in the compose stack.
     */
    @Bean
    fun jwtDecoder(
        @Value($$"${spring.security.oauth2.resourceserver.jwt.issuer-uri}") issuer: String,
        @Value($$"${forum.security.audience:forum-api}") audience: String,
        @Value($$"${spring.security.oauth2.resourceserver.jwt.jwk-set-uri:}") jwkSetUri: String,
    ): JwtDecoder =
        SupplierJwtDecoder {
            val builder =
                if (jwkSetUri.isEmpty()) {
                    NimbusJwtDecoder.withIssuerLocation(issuer)
                } else {
                    NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
                }
            builder.build().also { it.setJwtValidator(JwtValidation.validator(issuer, audience)) }
        }
}
