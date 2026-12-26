package br.edu.ctforum.shared.error

import org.apache.catalina.connector.Request
import org.apache.catalina.connector.Response
import org.apache.catalina.valves.ErrorReportValve
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory
import org.springframework.boot.web.server.WebServerFactoryCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus

/**
 * The problem of a request refused before it reaches a controller: by Tomcat, such as a url above 8 KB, or by the
 * firewall of Spring Security.
 */
@Configuration(proxyBeanMethods = false)
class TomcatErrorConfig {
    // After the customizer of Spring Boot, whose own valve would otherwise answer first.
    @Bean
    @Order
    fun problemOfTomcat(problems: ProblemWriter) =
        WebServerFactoryCustomizer<TomcatServletWebServerFactory> { factory ->
            factory.addContextCustomizers({ it.parent.pipeline.addValve(ProblemReportValve(problems)) })
        }
}

/** Writes the error as a problem, the body of every other error of the API. */
private class ProblemReportValve(
    private val problems: ProblemWriter,
) : ErrorReportValve() {
    override fun report(
        request: Request,
        response: Response,
        throwable: Throwable?,
    ) {
        val isUnanswered = response.status >= 400 && response.contentWritten == 0L
        if (!isUnanswered || !response.setErrorReported()) return
        val status = HttpStatus.valueOf(response.status)
        problems.write(response, status, status.reasonPhrase)
    }
}
