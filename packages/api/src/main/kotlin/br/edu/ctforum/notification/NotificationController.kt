package br.edu.ctforum.notification

import br.edu.ctforum.shared.subjectId
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** Every route acts on the caller's own notifications; there is no way to name another user. */
@RestController
@RequestMapping("/api/v1")
class NotificationController(
    private val notifications: NotificationService,
) {
    @GetMapping("/notifications", produces = ["application/json"])
    @ApiResponse(responseCode = "400", description = "Bad `limit` (`validation_failed`) or a bad cursor (`invalid_cursor`)")
    fun list(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(required = false) limit: Int?,
    ): NotificationPage = notifications.list(jwt.subjectId, cursor, limit)
}
