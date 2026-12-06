package br.edu.ctforum.health.internal

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
class HealthController {
    @GetMapping("/health", produces = ["application/json"])
    @ResponseStatus(HttpStatus.OK)
    fun health(): Map<String, String> = mapOf("status" to "UP")
}
