package br.edu.ctforum.notification.internal

import org.springframework.boot.context.properties.ConfigurationProperties

/** Where the web app is served (plan email-notifications door 4). */
@ConfigurationProperties("forum.web")
data class WebProperties(
    val url: String,
)
