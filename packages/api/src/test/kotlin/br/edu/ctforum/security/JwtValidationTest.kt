package br.edu.ctforum.security

import br.edu.ctforum.security.internal.JwtValidation
import org.springframework.security.oauth2.jwt.Jwt
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Audience of the token (security-hardening criteria 1-3). The expiry and the issuer are asserted by `SecurityTest`. */
class JwtValidationTest {
    private val issuer = "http://issuer/realms/forum"

    private fun jwt(audience: Any?): Jwt =
        Jwt
            .withTokenValue("t")
            .header("alg", "none")
            .issuer(issuer)
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(60))
            .apply { if (audience != null) claim("aud", audience) }
            .build()

    private fun accepts(
        audience: Any?,
        expected: String = "forum-api",
    ) = !JwtValidation.validator(issuer, expected).validate(jwt(audience)).hasErrors()

    @Test
    fun `criterion 1 - a token whose audience includes the api is accepted, as a list or a plain string`() {
        assertTrue(accepts(listOf("forum-api")))
        assertTrue(accepts(listOf("forum-api", "account")))
        assertTrue(accepts("forum-api"))
    }

    @Test
    fun `criterion 2 - a token with no audience, an empty one or only others is refused`() {
        assertFalse(accepts(null))
        assertFalse(accepts(listOf("account")))
        assertFalse(accepts(emptyList<String>()))
        assertFalse(accepts("account"))
    }

    @Test
    fun `criterion 3 - the audience is the one given, not a fixed name`() {
        assertTrue(accepts(listOf("other-api"), expected = "other-api"))
        assertFalse(accepts(listOf("forum-api"), expected = "other-api"))
    }

    @Test
    fun `the refusal says why and is an invalid_token error`() {
        val result = JwtValidation.validator(issuer, "forum-api").validate(jwt(listOf("account")))
        assertEquals("invalid_token", result.errors.single().errorCode)
    }
}
