package br.edu.ctforum.loadtest

import io.gatling.javaapi.http.HttpDsl.http

val api =
    http
        .baseUrl(Config.baseUrl)
        .acceptHeader("application/json")

/** Not on the protocol: the login request has no token yet. */
val authorized = mapOf("Authorization" to "Bearer #{token}")
