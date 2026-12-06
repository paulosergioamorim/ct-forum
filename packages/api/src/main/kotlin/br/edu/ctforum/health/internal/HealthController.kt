package br.edu.ctforum.health.internal

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "health")
class HealthController {
    @GetMapping("/health", produces = ["application/json"])
    @Operation(operationId = "getHealth")
    @ResponseStatus(HttpStatus.OK)
    fun health(): Map<String, String> = mapOf("status" to "UP")
}
