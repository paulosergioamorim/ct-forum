package br.edu.ctforum.loadtest

private fun env(
    name: String,
    default: String,
) = System.getenv(name) ?: default

object Config {
    val baseUrl = env("LOADTEST_BASE_URL", "http://localhost:5173")
    val keycloakUrl = env("LOADTEST_KEYCLOAK_URL", "http://localhost:8180")
    val users = env("LOADTEST_USERS", "student,moderator,admin").split(",")
    val usersPerSecond = env("LOADTEST_USERS_PER_SECOND", "20").toDouble()
    val durationSeconds = env("LOADTEST_DURATION_SECONDS", "60").toLong()
}
