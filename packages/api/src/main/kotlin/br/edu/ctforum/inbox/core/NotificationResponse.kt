package br.edu.ctforum.inbox.core

import br.edu.ctforum.content.core.AuthorResponse
import br.edu.ctforum.content.core.ContentStatus
import br.edu.ctforum.notification.core.ModerationKind
import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.ReplyTarget
import br.edu.ctforum.notification.core.SourceType
import java.time.Instant
import java.util.UUID

/**
 * `actor` and `preview` are null once the source is not `ACTIVE` (criterion 7). A `MODERATION` item has no actor, no
 * preview, no status and no reply target; `moderationAction` says what was decided and `contentTitle` is the title of the
 * post it is about, null for a ban and an unban.
 */
data class NotificationResponse(
    val id: UUID,
    val type: NotificationType,
    val sourceType: SourceType,
    val sourceId: UUID,
    val postId: UUID?,
    val actor: AuthorResponse?,
    val preview: String?,
    val replyTo: ReplyTarget?,
    val status: ContentStatus?,
    val createdAt: Instant,
    val read: Boolean,
    val moderationAction: ModerationKind? = null,
    val contentTitle: String? = null,
)
