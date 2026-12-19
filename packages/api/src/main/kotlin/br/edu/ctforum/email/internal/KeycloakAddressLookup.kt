package br.edu.ctforum.email.internal

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import tools.jackson.databind.JsonNode
import java.util.UUID

/**
 * Reads the address of an account in Keycloak with the client `forum-api-mailer`, which may only view users (AD-107).
 * The address is returned to the caller and neither stored nor logged.
 */
@Component
class KeycloakAddressLookup(
    @param:Value($$"${forum.email.keycloak.realm-uri}") private val realmUri: String,
    @param:Value($$"${forum.email.keycloak.client-id}") private val clientId: String,
    @param:Value($$"${forum.email.keycloak.client-secret}") private val clientSecret: String,
) {
    private val http = RestClient.create()

    /** Null when Keycloak has no such user or the user has no address; other failures throw. */
    fun addressOf(sub: UUID): String? {
        val user = findUser(sub, accessToken()) ?: return null
        return user["email"]?.asString()?.takeIf { it.isNotBlank() }
    }

    private fun accessToken(): String {
        val form =
            LinkedMultiValueMap<String, String>().apply {
                add("grant_type", "client_credentials")
                add("client_id", clientId)
                add("client_secret", clientSecret)
            }
        val response =
            http
                .post()
                .uri("$realmUri/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body<JsonNode>()
        return requireNotNull(response?.get("access_token")?.asString()) { "Keycloak answered the token request without a token." }
    }

    private fun findUser(
        sub: UUID,
        token: String,
    ): JsonNode? {
        val base = realmUri.substringBefore("/realms/")
        val realm = realmUri.substringAfterLast("/realms/")
        try {
            return http
                .get()
                .uri("$base/admin/realms/$realm/users/$sub")
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .body<JsonNode>()
        } catch (_: HttpClientErrorException.NotFound) {
            return null
        }
    }
}
