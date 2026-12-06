package br.edu.ctforum.shared

import jakarta.servlet.http.HttpServletRequest

/** The path of a request, for a filter that decides by it (AD-056). */
interface RequestPaths {
    /**
     * The path as the routes are matched: without the context path, each segment decoded and without its `;`
     * parameters. `request.requestURI` is the path as sent, where `%65` and `e` differ.
     */
    fun routed(request: HttpServletRequest): String
}
