package br.edu.ctforum.loadtest.scenarios

import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.authorized
import br.edu.ctforum.loadtest.loginAs
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status

/** The reporter `voter-k` reports the k-th seeded post, so no two reporters share a case or report twice. */
private val report =
    exec { it.set("postId", Seed.postIds[it.getInt("index") - 1]) }
        .exec(
            http("report")
                .post("/api/v1/posts/#{postId}/reports")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"reason": "SPAM"}"""))
                .check(status().`is`(204)),
        )

private val findCase =
    exec(
        http("report queue")
            .get("/api/v1/moderation/reports?status=OPEN&limit=50")
            .headers(authorized)
            .check(status().`is`(200), jsonPath("$.items[?(@.targetId=='#{postId}')].id").saveAs("caseId")),
    )

private val resolve =
    exec(
        http("report resolution")
            .post("/api/v1/moderation/reports/#{caseId}/resolution")
            .headers(authorized)
            .asJson()
            .body(StringBody("""{"outcome": "DISMISSED"}"""))
            .check(status().`is`(204)),
    )

/** The session holds `index`, the number of the reporter. */
val reportAndResolve = report.exec(loginAs("moderator")).exec(findCase).exec(resolve)
