package br.edu.ctforum

import br.edu.ctforum.security.JwtValidation
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import java.util.Date

const val TEST_ISSUER = "http://test-issuer/realms/forum"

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
    ): String {
        val claims =
            JWTClaimsSet
                .Builder()
                .subject(sub)
                .issuer(issuer)
                .expirationTime(Date(System.currentTimeMillis() + expiresInSeconds * 1000))
        username?.let { claims.claim("preferred_username", it) }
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
 * production validator (expiry with zero skew, issuer) and checks the signature against the test public key.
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
            it.setJwtValidator(JwtValidation.validator(TEST_ISSUER))
        }
    }
}

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestJwtConfig::class)
class SecurityTest {
    @Autowired
    lateinit var mvc: MockMvc

    private fun ping(token: String? = null) =
        mvc.get("/api/v1/admin/ping") { token?.let { header("Authorization", "Bearer $it") } }

    @Test
    fun `no token returns 401 unauthenticated with Bearer challenge`() {
        ping().andExpect {
            status { isUnauthorized() }
            header { string("WWW-Authenticate", "Bearer") }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }

    @Test
    fun `expired token returns 401`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), expiresInSeconds = -1)).andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("unauthenticated") }
        }
    }

    @Test
    fun `token from another issuer returns 401`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), issuer = "http://other/realms/x")).andExpect {
            status { isUnauthorized() }
        }
    }

    @Test
    fun `token signed with another key returns 401`() {
        ping(TestTokens.token(roles = listOf("ADMIN"), signingKey = TestTokens.foreignKey())).andExpect {
            status { isUnauthorized() }
        }
    }

    @Test
    fun `admin role is granted and ping answers 200`() {
        ping(TestTokens.token(roles = listOf("STUDENT", "ADMIN"))).andExpect {
            status { isOk() }
            jsonPath("$.pong") { value(true) }
        }
    }

    @Test
    fun `student and moderator get 403 forbidden`() {
        for (roles in listOf(listOf("STUDENT"), listOf("STUDENT", "MODERATOR"))) {
            ping(TestTokens.token(roles = roles)).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("forbidden") }
            }
        }
    }

    @Test
    fun `token without realm_access claim gets 403, not 500`() {
        ping(TestTokens.token(roles = null)).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("forbidden") }
        }
    }
}
