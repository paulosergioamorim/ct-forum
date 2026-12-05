package br.edu.ctforum.health.internal

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
class HealthController {
    @GetMapping("/health", produces = ["application/json"])
    fun health(): Map<String, String> = mapOf("status" to "UP")
}
