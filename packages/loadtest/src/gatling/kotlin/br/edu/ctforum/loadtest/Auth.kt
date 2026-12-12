package br.edu.ctforum.loadtest

import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.feed
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.listFeeder
import io.gatling.javaapi.core.FeederBuilder
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.util.concurrent.ConcurrentHashMap

private val users = listFeeder(Config.users.map { mapOf<String, Any>("username" to it) }).circular()

private const val EXPIRY_MARGIN_MILLIS = 30_000

private class CachedToken(
    val value: String,
    val expiresAt: Long,
)

/** A token per user, shared by every virtual user of that name until it is about to expire. */
private val tokens = ConcurrentHashMap<String, CachedToken>()

/** Dev users have their own name as password; the token goes to the session as `token`. */
private val requestToken =
    exec(
        http("token")
            .post("${Config.keycloakUrl}/realms/forum/protocol/openid-connect/token")
            .formParam("grant_type", "password")
            .formParam("client_id", "forum-e2e")
            .formParam("username", "#{username}")
            .formParam("password", "#{username}")
            .check(
                status().`is`(200),
                jsonPath("$.access_token").saveAs("token"),
                jsonPath("$.expires_in").ofInt().saveAs("expiresIn"),
            ),
    ).exec { session ->
        val expiresAt = System.currentTimeMillis() + session.getInt("expiresIn") * 1000L - EXPIRY_MARGIN_MILLIS
        tokens[session.getString("username")!!] = CachedToken(session.getString("token")!!, expiresAt)
        session
    }

/** Asks Keycloak only when no valid token of the user is cached. */
private val tokenOfUser =
    exec { session ->
        val cached = tokens[session.getString("username")!!]
        if (cached != null && cached.expiresAt > System.currentTimeMillis()) {
            session.set("token", cached.value)
        } else {
            session.remove("token")
        }
    }.doIf { !it.contains("token") }.then(requestToken)

fun loginFrom(feeder: FeederBuilder<Any>) = feed(feeder).exec(tokenOfUser)

/** The next of `LOADTEST_USERS`, round robin. */
val login = loginFrom(users)

/** Always asks Keycloak, for the test of Keycloak itself. */
val loginWithoutCache = feed(users).exec(requestToken)

fun loginAs(username: String) = exec { it.set("username", username) }.exec(tokenOfUser)
