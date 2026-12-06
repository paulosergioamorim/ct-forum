package br.edu.ctforum.moderation

import java.time.Instant
import java.util.UUID

/** What `moderation` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
interface ModerationAccountService {
    /**
     * The reports [sub] made, and the bans and unbans of [sub] and the removals of the posts [postIds] and comments
     * [commentIds], which are its own. Never who moderated or who reported. A fixed number of statements.
     */
    fun export(
        sub: UUID,
        postIds: Collection<UUID>,
        commentIds: Collection<UUID>,
    ): ModerationExportDto

    /**
     * Gives every report, case and action that names [sub] to [pseudonym], and erases the details of its reports and the
     * reasons of its bans and unbans. The removed content of [pseudonym] whose evidence period is over loses its text and
     * the reason of its removal, so call it after `ContentAccountService.erase`. Safe to run again with the same pair. It
     * joins the caller's transaction.
     */
    fun erase(
        sub: UUID,
        pseudonym: UUID,
    )
}

data class ModerationExportDto(
    val reports: List<ReportExportDto>,
    val actions: List<ModerationActionExportDto>,
)

/** [targetType] is `POST` or `COMMENT`. */
data class ReportExportDto(
    val targetType: String,
    val targetId: UUID,
    val reason: String,
    val details: String?,
    val createdAt: Instant,
)

/** [action] is `BAN`, `UNBAN`, `REMOVE_POST` or `REMOVE_COMMENT`; [targetId] is the content removed, `null` for a ban or unban. */
data class ModerationActionExportDto(
    val action: String,
    val targetId: UUID?,
    val createdAt: Instant,
    val reason: String?,
)
