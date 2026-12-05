package br.edu.ctforum.shared.internal

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

/** One injectable clock so time rules (the edit window) can be tested with a fixed instant (plan phase-2 criterion 6). */
@Configuration(proxyBeanMethods = false)
class ClockConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}
