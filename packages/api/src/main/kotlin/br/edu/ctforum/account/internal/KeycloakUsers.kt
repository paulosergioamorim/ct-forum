package br.edu.ctforum.account.internal

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.core.ParameterizedTypeReference
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration
import java.util.UUID

/**
 * The client the API deletes identities with (plan lgpd door 5): confidential, no login flow, a service account holding
 * only `realm-management/manage-users`, and the client scope `kc-admin-api`, without which Keycloak 26.8 refuses its
 * token in the admin API. [issuerUri] is the realm, as `<keycloak>/realms/<realm>`.
 */
@ConfigurationProperties("forum.identity")
data class IdentityProperties(
    val issuerUri: String,
    val clientId: String,
    val clientSecret: String,
) {
    /** Kept out of any log that prints the configuration. */
    override fun toString() = "IdentityProperties(issuerUri=$issuerUri, clientId=$clientId)"
}

/** The one place that calls Keycloak to change a user, with plain HTTP. */
@Component
class KeycloakUsers(
    private val properties: IdentityProperties,
) {
    // Redirects are not followed, and the calls are bounded: the job shares its thread with the other scheduled ones.
    private val http =
        RestClient
            .builder()
            .requestFactory(
                JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build())
                    .also { it.setReadTimeout(READ_TIMEOUT) },
            ).build()

    /**
     * Deletes the user [sub]; one that is already absent counts as deleted. It throws when Keycloak cannot be reached
     * or answers anything else, so only Keycloak saying so counts: not a redirect, nor the 404 of a proxy.
     */
    fun delete(sub: UUID) {
        val token = serviceToken()
        try {
            val status =
                http
                    .delete()
                    .uri("${adminUri()}/users/{sub}", sub)
                    .headers { it.setBearerAuth(token) }
                    .retrieve()
                    .toBodilessEntity()
                    .statusCode
            check(status == HttpStatus.NO_CONTENT) { "Keycloak answered $status to the deletion of a user" }
        } catch (e: HttpClientErrorException.NotFound) {
            if (USER_NOT_FOUND !in e.responseBodyAsString) throw e
        }
    }

    private fun serviceToken(): String {
        val form = LinkedMultiValueMap<String, String>()
        form.add("grant_type", "client_credentials")
        form.add("client_id", properties.clientId)
        form.add("client_secret", properties.clientSecret)
        val answer =
            http
                .post()
                .uri("${properties.issuerUri}/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(object : ParameterizedTypeReference<Map<String, Any>>() {})
        return checkNotNull(answer?.get("access_token") as? String) { "Keycloak gave no access token" }
    }

    /** `<keycloak>/realms/<realm>` is administered at `<keycloak>/admin/realms/<realm>`. */
    private fun adminUri(): String {
        val realm = properties.issuerUri.lastIndexOf(REALMS)
        check(realm >= 0) { "The issuer ${properties.issuerUri} is not a Keycloak realm" }
        return properties.issuerUri.substring(0, realm) + "/admin" + properties.issuerUri.substring(realm)
    }

    private companion object {
        const val REALMS = "/realms/"
        const val USER_NOT_FOUND = "User not found"
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        val READ_TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}
