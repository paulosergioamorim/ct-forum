package br.edu.ctforum.loadtest.simulations

import br.edu.ctforum.loadtest.Config
import br.edu.ctforum.loadtest.loginWithoutCache
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.time.Duration

/**
 * Only Keycloak, the API is not called: every virtual user asks for a token, no cache, and then reads what the API
 * reads to validate one (the issuer's configuration and its signing keys).
 */
class KeycloakSimulation : Simulation() {
    private fun realmGet(
        name: String,
        path: String,
    ) = http(name).get("${Config.keycloakUrl}/realms/forum/$path").check(status().`is`(200))

    private val logins =
        scenario("keycloak login")
            .exitBlockOnFail()
            .on(
                loginWithoutCache
                    .exec(realmGet("openid configuration", ".well-known/openid-configuration"))
                    .exec(realmGet("signing keys", "protocol/openid-connect/certs")),
            )

    init {
        val during = Duration.ofSeconds(Config.durationSeconds)

        setUp(logins.injectOpen(constantUsersPerSec(Config.keycloakLoginsPerSecond).during(during)))
            .assertions(global().failedRequests().percent().lt(1.0))
    }
}
