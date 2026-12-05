package br.edu.ctforum.security

/** Which request counts as which action. The one list of counted routes (plan phase-3 criterion 13). */
interface RateLimitRoutes {
    /**
     * The action a request spends a token of, or `null` when the route is not counted. [method] is the HTTP method in
     * upper case and [path] the request path with its path variables filled in; any non-empty segment matches one.
     */
    fun actionFor(
        method: String,
        path: String,
    ): RateLimitAction?
}
