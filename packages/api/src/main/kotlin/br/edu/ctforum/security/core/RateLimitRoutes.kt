package br.edu.ctforum.security.core

import org.springframework.stereotype.Component

/** Which request counts as which action. The one list of counted routes (plan phase-3 criterion 13). */
@Component
class RateLimitRoutes {
    private val counted: List<Triple<String, Regex, RateLimitAction>> =
        listOf(
            Triple("POST", Regex("^/api/v1/categories/[^/]+/posts$"), RateLimitAction.POST),
            Triple("POST", Regex("^/api/v1/posts/[^/]+/comments$"), RateLimitAction.COMMENT),
            Triple("PUT", Regex("^/api/v1/posts/[^/]+/vote$"), RateLimitAction.VOTE),
            Triple("PUT", Regex("^/api/v1/comments/[^/]+/vote$"), RateLimitAction.VOTE),
            Triple("POST", Regex("^/api/v1/posts/[^/]+/reports$"), RateLimitAction.REPORT),
            Triple("POST", Regex("^/api/v1/comments/[^/]+/reports$"), RateLimitAction.REPORT),
            Triple("POST", Regex("^/api/v1/attachments$"), RateLimitAction.UPLOAD),
            Triple("POST", Regex("^/api/v1/me/avatar$"), RateLimitAction.UPLOAD),
            Triple("GET", Regex("^/api/v1/me/export$"), RateLimitAction.EXPORT),
            // Spring answers HEAD with the GET handler, which would read the whole export without spending a token.
            Triple("HEAD", Regex("^/api/v1/me/export$"), RateLimitAction.EXPORT),
        )

    private val search = Regex("^/api/v1/posts/search$")

    /**
     * The action a request spends a token of, or `null` when the route is not counted. [method] is the HTTP method in
     * upper case and [path] the request path with its path variables filled in; any non-empty segment matches one.
     */
    fun actionFor(
        method: String,
        path: String,
    ): RateLimitAction? {
        counted.firstOrNull { (m, pattern, _) -> m == method && pattern.matches(path) }?.let { return it.third }
        // A new read route is counted without being listed (AD-066); HEAD runs the GET handler, so it counts too (AD-058).
        if (method != "GET" && method != "HEAD") return null
        return when {
            search.matches(path) -> RateLimitAction.SEARCH
            path.startsWith("/api/v1/") -> RateLimitAction.READ
            else -> null
        }
    }
}
