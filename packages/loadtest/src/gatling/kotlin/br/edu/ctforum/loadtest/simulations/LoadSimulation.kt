package br.edu.ctforum.loadtest.simulations

import br.edu.ctforum.loadtest.Config
import br.edu.ctforum.loadtest.SEEDERS
import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.api
import br.edu.ctforum.loadtest.login
import br.edu.ctforum.loadtest.loginAs
import br.edu.ctforum.loadtest.loginFrom
import br.edu.ctforum.loadtest.scenarios.readFeed
import br.edu.ctforum.loadtest.scenarios.voteOnTheSamePost
import br.edu.ctforum.loadtest.scenarios.writePostAndComment
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.details
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.listFeeder
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import java.time.Duration

class LoadSimulation : Simulation() {
    private val reading = scenario("read").exitBlockOnFail().on(login.exec(readFeed))

    private val writing = scenario("write").exitBlockOnFail().on(loginAs("student").exec(writePostAndComment))
    private val voterNames = listFeeder(Config.voterNames.map { mapOf<String, Any>("username" to it) }).queue()
    private val voting = scenario("vote").exitBlockOnFail().on(loginFrom(voterNames).exec(voteOnTheSamePost))

    // A failed seed would be diluted in the global percentage, and what it does not create breaks what reads it.
    private val seedFailsNothing =
        Seed.requestNames.map { details(it).failedRequests().count().`is`(0L) }.toTypedArray()

    init {
        val seeded =
            Seed.voters
                .injectOpen(atOnceUsers(1))
                .andThen(Seed.categories.injectOpen(atOnceUsers(1)))
                .andThen(Seed.content.injectOpen(atOnceUsers(SEEDERS)))
        val during = Duration.ofSeconds(Config.durationSeconds)
        val reads = reading.injectOpen(constantUsersPerSec(Config.usersPerSecond).during(during))
        val writes = writing.injectOpen(constantUsersPerSec(Config.writesPerSecond).during(during))
        val votes = voting.injectOpen(atOnceUsers(Config.voters))

        setUp(seeded.andThen(reads, writes, votes))
            .protocols(api)
            .assertions(global().failedRequests().percent().lt(1.0), *seedFailsNothing)
    }
}
