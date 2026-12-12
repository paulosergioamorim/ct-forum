package br.edu.ctforum.loadtest.simulations

import br.edu.ctforum.loadtest.Config
import br.edu.ctforum.loadtest.loginWithoutCache
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import java.time.Duration

/** Only the login: the API is not called. Every virtual user asks Keycloak for a token, no cache. */
class KeycloakSimulation : Simulation() {
    private val logins = scenario("keycloak login").exec(loginWithoutCache)

    init {
        val during = Duration.ofSeconds(Config.durationSeconds)

        setUp(logins.injectOpen(constantUsersPerSec(Config.keycloakLoginsPerSecond).during(during)))
            .assertions(global().failedRequests().percent().lt(1.0))
    }
}
