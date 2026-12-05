package br.edu.ctforum.account.internal

import br.edu.ctforum.content.AttachmentExportDto
import br.edu.ctforum.content.CommentExportDto
import br.edu.ctforum.content.PostExportDto
import br.edu.ctforum.content.VoteExportDto
import br.edu.ctforum.moderation.ModerationActionExportDto
import br.edu.ctforum.moderation.ReportExportDto
import br.edu.ctforum.notification.NotificationExportDto
import br.edu.ctforum.profile.ProfileExportDto
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Who the token says the caller is; a claim the token does not carry is `null`. The forum stores none of it (AD-006). */
data class IdentityResponse(
    val name: String?,
    val email: String?,
    val username: String?,
)

/** [section] is the name of a field of the export. */
data class ExportSectionResponse(
    val section: String,
    val source: String,
    val purpose: String,
)

/** Everything the forum holds about one user. [profile] is `null` for a caller who never had one. */
data class AccountExportResponse(
    val generatedAt: Instant,
    val identity: IdentityResponse,
    val profile: ProfileExportDto?,
    val posts: List<PostExportDto>,
    val comments: List<CommentExportDto>,
    val votes: List<VoteExportDto>,
    val attachments: List<AttachmentExportDto>,
    val reports: List<ReportExportDto>,
    val notifications: List<NotificationExportDto>,
    val moderationActions: List<ModerationActionExportDto>,
    val sections: List<ExportSectionResponse>,
)

@Service
class ExportService(
    private val data: AccountData,
    private val clock: Clock,
) {
    /** The export of [sub], with [identity] as its token tells it. It reads only (plan lgpd criteria 1-5). */
    fun export(
        sub: UUID,
        identity: IdentityResponse,
    ): AccountExportResponse {
        val held = data.of(sub)
        return AccountExportResponse(
            generatedAt = clock.instant().truncatedTo(ChronoUnit.MICROS),
            identity = identity,
            profile = held.profile,
            posts = held.content.posts,
            comments = held.content.comments,
            votes = held.content.votes,
            attachments = held.content.attachments,
            reports = held.moderation.reports,
            notifications = held.notifications,
            moderationActions = held.moderation.actions,
            sections = ExportSection.entries.map { ExportSectionResponse(it.field, it.source, it.purpose) },
        )
    }
}
