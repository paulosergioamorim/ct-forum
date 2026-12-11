package br.edu.ctforum.shared.internal

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling

/** Turns on `@Scheduled` for every job of the application; the staleness monitor of Spring Modulith needs it too. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig
