package br.edu.ctforum.shared.web

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.server.PathContainer
import org.springframework.http.server.RequestPath

/**
 * The path as the routes are matched, for a filter that decides by it (AD-056): without the context path, each segment
 * decoded and without its `;` parameters. `requestURI` is the path as sent, where `%65` and `e` differ.
 */
fun HttpServletRequest.routedPath(): String {
    val elements = RequestPath.parse(requestURI, contextPath).pathWithinApplication().elements()
    return buildString {
        for (element in elements) {
            append(if (element is PathContainer.PathSegment) element.valueToMatch() else element.value())
        }
    }
}
