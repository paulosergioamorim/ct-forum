package br.edu.ctforum.account.core

import br.edu.ctforum.attachment.core.AttachmentExportDto
import br.edu.ctforum.content.core.CommentExportDto
import br.edu.ctforum.content.core.ContentAccountService
import br.edu.ctforum.content.core.ContentStatus
import br.edu.ctforum.content.core.PostExportDto
import br.edu.ctforum.content.core.VoteExportDto
import br.edu.ctforum.email.core.EmailAccountService
import br.edu.ctforum.email.core.EmailPreferencesExportDto
import br.edu.ctforum.moderation.core.ModerationAccountService
import br.edu.ctforum.moderation.core.ModerationActionExportDto
import br.edu.ctforum.moderation.core.ReportExportDto
import br.edu.ctforum.notification.core.NotificationAccountService
import br.edu.ctforum.notification.core.NotificationExportDto
import br.edu.ctforum.profile.core.ProfileAccountService
import br.edu.ctforum.profile.core.ProfileExportDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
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
    val emailPreferences: EmailPreferencesExportDto,
    val moderationActions: List<ModerationActionExportDto>,
    val sections: List<ExportSectionResponse>,
)

@Service
class ExportService(
    private val profiles: ProfileAccountService,
    private val content: ContentAccountService,
    private val moderation: ModerationAccountService,
    private val notifications: NotificationAccountService,
    private val emailPreferences: EmailAccountService,
    private val clock: Clock,
) {
    /** The export of [sub], with [identity] as its token tells it. It reads only (plan lgpd criteria 1-5). */
    @Transactional(readOnly = true)
    fun export(
        sub: UUID,
        identity: IdentityResponse,
    ): AccountExportResponse {
        val written = content.export(sub)
        // Only removed content has a removal to export (the state is final), which keeps the id lists short.
        val removedPosts = written.posts.filter { it.status == ContentStatus.REMOVED_BY_MODERATOR }.map { it.id }
        val removedComments = written.comments.filter { it.status == ContentStatus.REMOVED_BY_MODERATOR }.map { it.id }
        val moderated = moderation.export(sub, removedPosts, removedComments)
        return AccountExportResponse(
            generatedAt = clock.instant().truncatedTo(ChronoUnit.MICROS),
            identity = identity,
            profile = profiles.export(sub),
            posts = written.posts,
            comments = written.comments,
            votes = written.votes,
            attachments = written.attachments,
            reports = moderated.reports,
            notifications = notifications.export(sub),
            emailPreferences = emailPreferences.export(sub),
            moderationActions = moderated.actions,
            sections = ExportSection.entries.map { ExportSectionResponse(it.field, it.source, it.purpose) },
        )
    }
}
