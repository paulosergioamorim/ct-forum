package br.edu.ctforum.moderation

import br.edu.ctforum.content.ContentModerationService
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.moderation.internal.ActionType
import br.edu.ctforum.moderation.internal.CaseRow
import br.edu.ctforum.moderation.internal.CaseStatus
import br.edu.ctforum.moderation.internal.ModerationAction
import br.edu.ctforum.moderation.internal.ModerationActionRepository
import br.edu.ctforum.moderation.internal.ReportCaseRepository
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportPolicy
import br.edu.ctforum.moderation.internal.TargetType
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class ReportQueueService(
    private val cases: ReportCaseRepository,
    private val content: ContentModerationService,
    private val actions: ModerationActionRepository,
) {
    /**
     * One page of cases (criteria 44-47, 56): the page query, one query of reasons per page and one batch of targets
     * per kind, whatever the page size.
     */
    @Transactional(readOnly = true)
    fun list(
        status: String?,
        cursor: String?,
        limit: Int?,
    ): ReportQueuePage {
        val size = limit ?: DEFAULT_LIMIT
        if (size !in 1..MAX_LIMIT) throw validation("limit must be between 1 and $MAX_LIMIT.")
        val open =
            when (status ?: "OPEN") {
                "OPEN" -> true
                "RESOLVED" -> false
                else -> throw validation("status must be OPEN or RESOLVED.")
            }
        val found =
            if (open) {
                val (count, id) = cursor?.let(ReportCursor::decodeOpen) ?: ReportCursor.OPEN_START
                cases.pageOpen(count, id, size + 1)
            } else {
                val (at, id) = cursor?.let(ReportCursor::decodeResolved) ?: ReportCursor.RESOLVED_START
                cases.pageResolved(at, id, size + 1)
            }
        val rows = found.take(size)
        val next =
            rows.lastOrNull()?.takeIf { found.size > size }?.let {
                if (open) {
                    ReportCursor.encodeOpen(
                        it.reportCount,
                        it.id,
                    )
                } else {
                    ReportCursor.encodeResolved(requireNotNull(it.resolvedAt), it.id)
                }
            }
        return ReportQueuePage(toResponses(rows), next)
    }

    private fun toResponses(rows: List<CaseRow>): List<ReportCaseResponse> {
        if (rows.isEmpty()) return emptyList()
        val reasons =
            cases
                .reasonCounts(rows.map { it.id })
                .groupBy { it.caseId }
                .mapValues { (_, counts) -> counts.associate { ReportReason.valueOf(it.reason) to it.total.toInt() }.toSortedMap() }
        val posts = content.postTargets(rows.filter { it.targetType == TargetType.POST.name }.map { it.targetId })
        val comments = content.commentTargets(rows.filter { it.targetType == TargetType.COMMENT.name }.map { it.targetId })
        return rows.map {
            val isPost = it.targetType == TargetType.POST.name
            val target = requireNotNull((if (isPost) posts else comments)[it.targetId]) { "case ${it.id} points at a missing target" }
            ReportCaseResponse(
                id = it.id,
                targetType = TargetType.valueOf(it.targetType),
                targetId = it.targetId,
                targetStatus = target.status,
                preview = target.preview,
                reportCount = it.reportCount.toInt(),
                reasons = reasons[it.id].orEmpty(),
                firstReportedAt = it.firstReportedAt,
                lastReportedAt = it.lastReportedAt,
                status = CaseStatus.valueOf(it.status),
                resolution = it.resolution?.let(ReportOutcome::valueOf),
                resolvedAt = it.resolvedAt,
            )
        }
    }

    /**
     * Closes the case once (AD-012): the conditional UPDATE comes first and takes the row lock, so of two simultaneous
     * resolutions one gets 1 row and the other 0 and answers 409. `ACTIONED` then removes the target in the same
     * transaction; when that fails (409 `content_removed`) the transaction rolls back and the case stays `OPEN`
     * (criterion 53).
     */
    @Transactional
    fun resolve(
        actorSub: UUID,
        caseId: UUID,
        outcome: ReportOutcome,
        reason: String?,
    ) {
        ReportPolicy.requireValidResolution(outcome, reason)
        val case = cases.findById(caseId).orElseThrow { ReportPolicy.notFound() }
        ReportPolicy.requireOpen(case.status)
        if (cases.resolve(caseId, outcome.name, actorSub) == 0) throw ReportPolicy.alreadyResolved()
        if (outcome == ReportOutcome.DISMISSED) return
        val removal = requireNotNull(reason)
        if (case.targetType == TargetType.POST) {
            content.removePost(case.targetId)
            actions.save(ModerationAction(actorSub, ActionType.REMOVE_POST, TargetType.POST, case.targetId, removal))
        } else {
            content.removeComment(case.targetId)
            actions.save(ModerationAction(actorSub, ActionType.REMOVE_COMMENT, TargetType.COMMENT, case.targetId, removal))
        }
    }

    private fun validation(detail: String) = ApiException(HttpStatus.BAD_REQUEST, "validation_failed", detail)

    private companion object {
        const val DEFAULT_LIMIT = 20
        const val MAX_LIMIT = 50
    }
}

/** A case of the queue. `preview` is null once the target is not `ACTIVE`; neither the author nor the reporters appear. */
data class ReportCaseResponse(
    val id: UUID,
    val targetType: TargetType,
    val targetId: UUID,
    val targetStatus: ContentStatus,
    val preview: String?,
    val reportCount: Int,
    val reasons: Map<ReportReason, Int>,
    val firstReportedAt: Instant,
    val lastReportedAt: Instant,
    val status: CaseStatus,
    val resolution: ReportOutcome?,
    val resolvedAt: Instant?,
)

/** [nextCursor] is null on the last page. */
data class ReportQueuePage(
    val items: List<ReportCaseResponse>,
    val nextCursor: String?,
)
