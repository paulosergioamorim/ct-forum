package br.edu.ctforum.shared.config

import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling

/** Turns on `@Scheduled` for every job of the application. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig
