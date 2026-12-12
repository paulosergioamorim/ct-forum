package br.edu.ctforum.loadtest

private fun env(
    name: String,
    default: String,
) = System.getenv(name) ?: default

object Config {
    val baseUrl = env("LOADTEST_BASE_URL", "http://localhost:8080")
    val keycloakUrl = env("LOADTEST_KEYCLOAK_URL", "http://localhost:8180")
    val users = env("LOADTEST_USERS", "student,moderator,admin").split(",")
    val usersPerSecond = env("LOADTEST_USERS_PER_SECOND", "20").toDouble()
    val writesPerSecond = env("LOADTEST_WRITES_PER_SECOND", "5").toDouble()
    val voters = env("LOADTEST_VOTERS", "50").toInt()
    val voterNames = (1..voters).map { "voter-$it" }
    val keycloakAdmin = env("LOADTEST_KEYCLOAK_ADMIN", "admin")
    val uploadsPerSecond = env("LOADTEST_UPLOADS_PER_SECOND", "2").toDouble()
    val reporters = env("LOADTEST_REPORTERS", "10").toInt()
    val stressSteps = env("LOADTEST_STRESS_STEPS", "5").toInt()
    val stressStepSeconds = env("LOADTEST_STRESS_STEP_SECONDS", "60").toLong()
    val stressUsersPerSecond = env("LOADTEST_STRESS_USERS_PER_SECOND", "10").toDouble()
    val keycloakLoginsPerSecond = env("LOADTEST_KEYCLOAK_LOGINS_PER_SECOND", "20").toDouble()
    val durationSeconds = env("LOADTEST_DURATION_SECONDS", "60").toLong()
}
