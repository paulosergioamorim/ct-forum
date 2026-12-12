package br.edu.ctforum.loadtest.simulations

import br.edu.ctforum.loadtest.Config
import br.edu.ctforum.loadtest.SEEDERS
import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.api
import br.edu.ctforum.loadtest.login
import br.edu.ctforum.loadtest.scenarios.readFeed
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.details
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import java.time.Duration

class LoadSimulation : Simulation() {
    private val reading = scenario("read").exitBlockOnFail().on(login.exec(readFeed))

    // A failed seed would be diluted in the global percentage, and what it does not create breaks what reads it.
    private val seedFailsNothing =
        Seed.requestNames.map { details(it).failedRequests().count().`is`(0L) }.toTypedArray()

    init {
        val seeded =
            Seed.categories
                .injectOpen(atOnceUsers(1))
                .andThen(Seed.content.injectOpen(atOnceUsers(SEEDERS)))
        val load =
            reading.injectOpen(
                constantUsersPerSec(Config.usersPerSecond).during(Duration.ofSeconds(Config.durationSeconds)),
            )

        setUp(seeded.andThen(load))
            .protocols(api)
            .assertions(global().failedRequests().percent().lt(1.0), *seedFailsNothing)
    }
}
