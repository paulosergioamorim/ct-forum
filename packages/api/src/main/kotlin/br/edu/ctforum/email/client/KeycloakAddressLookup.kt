package br.edu.ctforum.email.client

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.body
import tools.jackson.databind.JsonNode
import java.time.Duration
import java.util.UUID

/**
 * Reads the address of an account, or of the administrators, in Keycloak with the client `forum-api-mailer`, which may
 * only view users (AD-107). An address is returned to the caller and neither stored nor logged.
 */
@Component
class KeycloakAddressLookup(
    @param:Value($$"${forum.email.keycloak.realm-uri}") private val realmUri: String,
    @param:Value($$"${forum.email.keycloak.client-id}") private val clientId: String,
    @param:Value($$"${forum.email.keycloak.client-secret}") private val clientSecret: String,
) {
    private val http = RestClient.builder().requestFactory(requestsWithTimeout()).build()

    /** Null when Keycloak has no such user or the user has no address; other failures throw. */
    fun addressOf(sub: UUID): String? {
        val user = find("/users/$sub", accessToken()) ?: return null
        return addressIn(user)
    }

    /**
     * The addresses of the enabled members of the group [ADMINS_GROUP] (AD-110); empty when none has one or the group does
     * not exist. Keycloak lists the direct members only, not those of a subgroup.
     */
    fun addressesOfAdmins(): List<String> {
        val token = accessToken()
        val group = find("/group-by-path/$ADMINS_GROUP", token) ?: return emptyList()
        // Without `max` Keycloak answers the first 100 only.
        val members = find("/groups/${group["id"].asString()}/members?max=-1", token) ?: return emptyList()
        return members.filter { it["enabled"].asBoolean() }.mapNotNull(::addressIn)
    }

    /** A Keycloak that does not answer fails the send instead of holding it for ever. The time to connect counts too. */
    private fun requestsWithTimeout() = JdkClientHttpRequestFactory().apply { setReadTimeout(TIMEOUT) }

    private fun addressIn(user: JsonNode): String? = user["email"]?.asString()?.takeIf { it.isNotBlank() }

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

    /** What the admin API of the realm answers at [path]; null on a 404. */
    private fun find(
        path: String,
        token: String,
    ): JsonNode? {
        val base = realmUri.substringBefore("/realms/")
        val realm = realmUri.substringAfterLast("/realms/")
        try {
            return http
                .get()
                .uri("$base/admin/realms/$realm$path")
                .headers { it.setBearerAuth(token) }
                .retrieve()
                .body<JsonNode>()
        } catch (_: HttpClientErrorException.NotFound) {
            return null
        }
    }

    companion object {
        const val ADMINS_GROUP = "admins"
        private val TIMEOUT = Duration.ofSeconds(10)
    }
}
