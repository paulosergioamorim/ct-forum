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
    private val actions: ModerationActionRepository,
) : ModerationAccountService {
    @Transactional(readOnly = true)
    override fun export(
        sub: UUID,
        postIds: Collection<UUID>,
        commentIds: Collection<UUID>,
    ): ModerationExportDto =
        ModerationExportDto(
            cases.reportsBy(sub).map {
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
        cases.deleteDoubledReports(sub, pseudonym)
        cases.reassignReports(sub, pseudonym)
        cases.reassignResolutions(sub, pseudonym)
        actions.reassignActor(sub, pseudonym)
        actions.reassignTargetUser(sub, pseudonym)
    }
}
