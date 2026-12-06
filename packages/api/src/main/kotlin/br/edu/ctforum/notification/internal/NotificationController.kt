package br.edu.ctforum.notification.internal

import br.edu.ctforum.shared.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** Every route acts on the caller's own notifications; there is no way to name another user. */
@RestController
@RequestMapping("/api/v1")
class NotificationController(
    private val notifications: NotificationService,
) {
    @GetMapping("/notifications", produces = ["application/json"])
    @Operation(operationId = "listNotifications", tags = ["notifications"])
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Bad `limit` (`validation_failed`) or a bad cursor (`invalid_cursor`)")
    fun list(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
    ): NotificationPage = notifications.list(jwt.subjectId, cursor, limit)

    @GetMapping("/notifications/unread-count", produces = ["application/json"])
    @Operation(operationId = "getUnreadNotificationCount", tags = ["notifications"])
    @ResponseStatus(HttpStatus.OK)
    fun unreadCount(
        @AuthenticationPrincipal jwt: Jwt,
    ): UnreadCountResponse = notifications.unreadCount(jwt.subjectId)

    @PostMapping("/notifications/{id}/read")
    @Operation(operationId = "markNotificationRead", tags = ["notifications"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown or another user's notification (code `notification_not_found`)")
    fun markRead(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
    ) = notifications.markRead(jwt.subjectId, id)

    @PostMapping("/notifications/read-all")
    @Operation(operationId = "markAllNotificationsRead", tags = ["notifications"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    fun markAllRead(
        @AuthenticationPrincipal jwt: Jwt,
    ) = notifications.markAllRead(jwt.subjectId)
}
