package br.edu.ctforum.support

import br.edu.ctforum.security.internal.JwtValidation
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Date

const val TEST_ISSUER = "http://test-issuer/realms/forum"
const val TEST_AUDIENCE = "forum-api"

/** Signs tokens with the test key pair; the app validates them with the real decoder (public key + issuer). */
object TestTokens {
    private val key: RSAPrivateKey by lazy {
        val pem =
            TestTokens::class.java
                .getResource("/test-private.pem")!!
                .readText()
                .replace(Regex("-----[A-Z ]+-----|\\s"), "")
        KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem))) as RSAPrivateKey
    }

    fun token(
        sub: String = "11111111-1111-1111-1111-111111111111",
        username: String? = "student",
        roles: List<String>? = listOf("STUDENT"),
        issuer: String = TEST_ISSUER,
        expiresInSeconds: Long = 300,
        signingKey: RSAPrivateKey = key,
        name: String? = null,
        email: String? = null,
        audience: List<String>? = listOf(TEST_AUDIENCE),
    ): String {
        val claims =
            JWTClaimsSet
                .Builder()
                .subject(sub)
                .issuer(issuer)
                .expirationTime(Date(System.currentTimeMillis() + expiresInSeconds * 1000))
        audience?.let { claims.audience(it) }
        username?.let { claims.claim("preferred_username", it) }
        name?.let { claims.claim("name", it) }
        email?.let { claims.claim("email", it) }
        roles?.let { claims.claim("realm_access", mapOf("roles" to it)) }
        val jwt = SignedJWT(JWSHeader(JWSAlgorithm.RS256), claims.build())
        jwt.sign(RSASSASigner(signingKey))
        return jwt.serialize()
    }

    fun foreignKey(): RSAPrivateKey {
        val gen = java.security.KeyPairGenerator.getInstance("RSA")
        gen.initialize(2048)
        return gen.generateKeyPair().private as RSAPrivateKey
    }
}

/**
 * Replaces the discovery-based decoder (needs a live Keycloak) with one that applies the same default
 * production validator (expiry with zero skew, issuer, audience) and checks the signature against the test public key.
 */
@TestConfiguration
class TestJwtConfig {
    @Bean
    @org.springframework.context.annotation.Primary
    fun testJwtDecoder(): JwtDecoder {
        val pem =
            TestJwtConfig::class.java
                .getResource("/test-public.pem")!!
                .readText()
                .replace(Regex("-----[A-Z ]+-----|\\s"), "")
        val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(pem))) as RSAPublicKey
        return NimbusJwtDecoder.withPublicKey(key).build().also {
            it.setJwtValidator(JwtValidation.validator(TEST_ISSUER, TEST_AUDIENCE))
        }
    }
}
