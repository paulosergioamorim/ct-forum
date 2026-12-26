package br.edu.ctforum.moderation.core

import br.edu.ctforum.moderation.persistence.ModerationActionRepository
import br.edu.ctforum.moderation.persistence.ReportCaseRepository
import br.edu.ctforum.moderation.persistence.ReportRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** What `moderation` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
@Service
class ModerationAccountService(
    private val cases: ReportCaseRepository,
    private val reports: ReportRepository,
    private val actions: ModerationActionRepository,
    private val evidence: RemovalEvidenceExpiry,
) {
    /**
     * The reports [sub] made, and the bans and unbans of [sub] and the removals of the posts [postIds] and comments
     * [commentIds], which are its own. Never who moderated or who reported. A fixed number of statements.
     */
    @Transactional(readOnly = true)
    fun export(
        sub: UUID,
        postIds: Collection<UUID>,
        commentIds: Collection<UUID>,
    ): ModerationExportDto =
        ModerationExportDto(
            reports.reportsBy(sub).map {
                ReportExportDto(it.targetType, it.targetId, it.reason, it.details, it.createdAt)
            },
            actions.findSuffered(sub, postIds, commentIds).map {
                val removed = if (it.targetType == TargetType.USER) null else it.targetId
                ModerationActionExportDto(it.action.name, removed, it.createdAt, it.reason)
            },
        )

    /**
     * Gives every report, case and action that names [sub] to [pseudonym], and erases the details of its reports and the
     * reasons of its bans and unbans. The removed content of [pseudonym] whose evidence period is over loses its text and
     * the reason of its removal, so call it after `ContentAccountService.erase`. Safe to run again with the same pair. It
     * joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(
        sub: UUID,
        pseudonym: UUID,
    ) {
        reports.deleteDoubledReports(sub, pseudonym)
        reports.reassignReports(sub, pseudonym)
        cases.reassignResolutions(sub, pseudonym)
        actions.reassignActor(sub, pseudonym)
        actions.reassignTargetUser(sub, pseudonym)
        // What was removed long enough ago goes now, not at the next hourly run. `content` was erased before this, so
        // the removed content is already the pseudonym's.
        evidence.expire(pseudonym)
    }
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
