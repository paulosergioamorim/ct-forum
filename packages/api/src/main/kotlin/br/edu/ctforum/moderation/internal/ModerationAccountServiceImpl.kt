package br.edu.ctforum.moderation.internal

import br.edu.ctforum.moderation.ModerationAccountService
import br.edu.ctforum.moderation.ModerationActionExportDto
import br.edu.ctforum.moderation.ModerationExportDto
import br.edu.ctforum.moderation.ReportExportDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ModerationAccountServiceImpl(
    private val cases: ReportCaseRepository,
    private val reports: ReportRepository,
    private val actions: ModerationActionRepository,
    private val evidence: RemovalEvidenceExpiry,
) : ModerationAccountService {
    @Transactional(readOnly = true)
    override fun export(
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

    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(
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
