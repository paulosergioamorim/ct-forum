package br.edu.ctforum.loadtest.simulations

import br.edu.ctforum.loadtest.api
import br.edu.ctforum.loadtest.authorized
import br.edu.ctforum.loadtest.login
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status

class SmokeSimulation : Simulation() {
    private val me = http("me").get("/api/v1/me").headers(authorized).check(status().`is`(200))

    private val smoke = scenario("smoke").exitBlockOnFail().on(login.exec(me))

    init {
        setUp(smoke.injectOpen(atOnceUsers(1)))
            .protocols(api)
            .assertions(global().failedRequests().count().`is`(0L))
    }
}
