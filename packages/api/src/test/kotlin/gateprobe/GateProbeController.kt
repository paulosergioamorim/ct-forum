package gateprobe

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** Outside `br.edu.ctforum` on purpose, so component scanning never registers it; tests opt in with `@Import`. */
@RestController
@RequestMapping("/api/v1/_gate")
class GateProbeController {
    @GetMapping("/read")
    fun read() = mapOf("ok" to true)

    @PostMapping("/write")
    fun write() = mapOf("ok" to true)
}
