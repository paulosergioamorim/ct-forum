package br.edu.ctforum.shared.internal

import br.edu.ctforum.shared.RequestPaths
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.server.PathContainer
import org.springframework.http.server.RequestPath
import org.springframework.stereotype.Component

@Component
class RequestPathsImpl : RequestPaths {
    override fun routed(request: HttpServletRequest): String =
        RequestPath
            .parse(request.requestURI, request.contextPath)
            .pathWithinApplication()
            .elements()
            .joinToString("") { if (it is PathContainer.PathSegment) it.valueToMatch() else it.value() }
}
