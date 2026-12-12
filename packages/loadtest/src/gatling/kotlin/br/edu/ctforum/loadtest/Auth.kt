package br.edu.ctforum.loadtest

import io.gatling.javaapi.core.CoreDsl.feed
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.listFeeder
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status

private val users = listFeeder(Config.users.map { mapOf<String, Any>("username" to it) }).circular()

/** Dev users have their own name as password; the token goes to the session as `token`. */
val login =
    feed(users).exec(
        http("token")
            .post("${Config.keycloakUrl}/realms/forum/protocol/openid-connect/token")
            .formParam("grant_type", "password")
            .formParam("client_id", "forum-e2e")
            .formParam("username", "#{username}")
            .formParam("password", "#{username}")
            .check(status().`is`(200), jsonPath("$.access_token").saveAs("token")),
    )
