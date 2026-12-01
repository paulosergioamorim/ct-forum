package br.edu.ctforum.admin

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** Example ADMIN-only route that proves the RBAC chain; removed once Phase 1 has a real admin route. */
@RestController
class AdminController {
    @GetMapping("/api/v1/admin/ping", produces = ["application/json"])
    fun ping(): Map<String, Boolean> = mapOf("pong" to true)
}
