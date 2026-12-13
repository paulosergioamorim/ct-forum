package br.edu.ctforum.loadtest.simulations

import br.edu.ctforum.loadtest.Config
import br.edu.ctforum.loadtest.SEEDERS
import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.api
import br.edu.ctforum.loadtest.login
import br.edu.ctforum.loadtest.loginAs
import br.edu.ctforum.loadtest.scenarios.readFeed
import br.edu.ctforum.loadtest.scenarios.writePostAndComment
import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.details
import io.gatling.javaapi.core.CoreDsl.group
import io.gatling.javaapi.core.CoreDsl.nothingFor
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.PopulationBuilder
import io.gatling.javaapi.core.Simulation
import java.time.Duration

/**
 * Doubles the arrival rate at every step, to find where the API degrades. It ends with code 0 whatever the errors
 * (only a failed seed fails it): the errors of each step are in the report, under the group `step n`.
 */
class StressSimulation : Simulation() {
    private val stepLength = Duration.ofSeconds(Config.stressStepSeconds)

    private fun step(n: Int): List<PopulationBuilder> {
        val reads = Config.stressUsersPerSecond * (1 shl (n - 1))
        val delay = nothingFor(stepLength.multipliedBy(n - 1L))
        val during = constantUsersPerSec(reads).during(stepLength)
        val writes = constantUsersPerSec(reads / WRITES_PER_READ).during(stepLength)
        val reading = scenario("read step $n").exitBlockOnFail().on(login.exec(group("step $n").on(readFeed)))
        val writing =
            scenario("write step $n").exitBlockOnFail().on(loginAs("student").exec(group("step $n").on(writePostAndComment)))
        return listOf(reading.injectOpen(delay, during), writing.injectOpen(delay, writes))
    }

    private val seedFailsNothing =
        listOf("seed category", "seed post", "seed comment").map { details(it).failedRequests().count().`is`(0L) }

    init {
        val seeded =
            Seed.categories
                .injectOpen(atOnceUsers(1))
                .andThen(Seed.content.injectOpen(atOnceUsers(SEEDERS)))
        val steps = (1..Config.stressSteps).flatMap { step(it) }

        setUp(seeded.andThen(*steps.toTypedArray()))
            .protocols(api)
            .assertions(seedFailsNothing)
    }
}

private const val WRITES_PER_READ = 4
