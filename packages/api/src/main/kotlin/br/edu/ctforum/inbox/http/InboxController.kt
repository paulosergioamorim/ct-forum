package br.edu.ctforum.inbox.http

import br.edu.ctforum.inbox.core.InboxService
import br.edu.ctforum.inbox.core.NotificationResponse
import br.edu.ctforum.notification.core.NotificationService
import br.edu.ctforum.notification.core.UnreadCountResponse
import br.edu.ctforum.shared.error.ApiException
import br.edu.ctforum.shared.paging.CursorPage
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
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
@Tag(name = "notifications")
@RequestMapping("/api/v1")
class InboxController(
    private val inbox: InboxService,
    private val notifications: NotificationService,
) {
    @GetMapping("/notifications", produces = ["application/json"])
    @Operation(operationId = "listNotifications")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Bad `limit` or `unread` (`validation_failed`) or a bad cursor (`invalid_cursor`)")
    fun list(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
        @Parameter(schema = Schema(type = "boolean", defaultValue = "false"), description = "Only the notifications not read yet")
        @RequestParam(required = false) unread: String?,
    ): CursorPage<NotificationResponse> = inbox.list(jwt.subjectId, cursor, limit, onlyUnread(unread))

    @GetMapping("/notifications/unread-count", produces = ["application/json"])
    @Operation(operationId = "getUnreadNotificationCount")
    @ResponseStatus(HttpStatus.OK)
    fun unreadCount(
        @AuthenticationPrincipal jwt: Jwt,
    ): UnreadCountResponse = notifications.unreadCount(jwt.subjectId)

    @PostMapping("/notifications/{id}/read")
    @Operation(operationId = "markNotificationRead")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown or another user's notification (code `notification_not_found`)")
    fun markRead(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
    ) = notifications.markRead(jwt.subjectId, id)

    @PostMapping("/notifications/read-all")
    @Operation(operationId = "markAllNotificationsRead")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "403", description = "Banned (code `user_banned`)")
    fun markAllRead(
        @AuthenticationPrincipal jwt: Jwt,
    ) = notifications.markAllRead(jwt.subjectId)
}

/** Spring reads an empty `unread=` as missing, so the text is checked here to keep it a 400. */
private fun onlyUnread(text: String?): Boolean =
    when (text?.lowercase()) {
        null, "false" -> false
        "true" -> true
        else -> throw ApiException.validation("unread must be true or false.")
    }
