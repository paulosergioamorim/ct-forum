package br.edu.ctforum.moderation.internal

import br.edu.ctforum.content.ContentModerationService
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class ReportQueueService(
    private val cases: ReportCaseRepository,
    private val content: ContentModerationService,
    private val postService: PostService,
    private val commentService: CommentService,
    private val actions: ModerationActionRepository,
    private val clock: Clock,
) {
    /**
     * One page of cases (criteria 44-47, 56): the page query, one query of reasons per page and one batch of targets
     * per kind, whatever the page size.
     */
    @Transactional(readOnly = true)
    fun list(
        status: CaseStatus,
        cursor: String?,
        limit: Int?,
    ): ReportQueuePage {
        val size = limit ?: DEFAULT_LIMIT
        if (size !in 1..MAX_LIMIT) throw validation("limit must be between 1 and $MAX_LIMIT.")
        return when (status) {
            CaseStatus.OPEN -> pageOfOpen(cursor, size)
            CaseStatus.RESOLVED -> pageOfResolved(cursor, size)
        }
    }

    private fun pageOfOpen(
        cursor: String?,
        size: Int,
    ): ReportQueuePage {
        val (count, id) = cursor?.let(ReportCursor::decodeOpen) ?: ReportCursor.OPEN_START
        val found = cases.pageOpen(count, id, size + 1)
        return pageOf(found, size) { ReportCursor.encodeOpen(it.reportCount, it.id) }
    }

    private fun pageOfResolved(
        cursor: String?,
        size: Int,
    ): ReportQueuePage {
        val (at, id) = cursor?.let(ReportCursor::decodeResolved) ?: ReportCursor.RESOLVED_START
        val found = cases.pageResolved(at, id, size + 1)
        return pageOf(found, size) { ReportCursor.encodeResolved(requireNotNull(it.resolvedAt), it.id) }
    }

    /** The first [size] of [found] (one more was read), and the cursor of the last one when something is left. */
    private fun pageOf(
        found: List<CaseRow>,
        size: Int,
        cursorOf: (CaseRow) -> String,
    ): ReportQueuePage {
        val rows = found.take(size)
        val next = if (found.size > size) cursorOf(rows.last()) else null
        return ReportQueuePage(toResponses(rows), next)
    }

    private fun toResponses(rows: List<CaseRow>): List<ReportCaseResponse> {
        if (rows.isEmpty()) return emptyList()
        val reasons =
            cases
                .reasonCounts(rows.map { it.id })
                .groupBy { it.caseId }
                .mapValues { (_, counts) -> counts.associate { ReportReason.valueOf(it.reason) to it.total.toInt() }.toSortedMap() }
        val posts = postService.targets(rows.filter { it.targetType == TargetType.POST.name }.map { it.targetId })
        val comments = commentService.targets(rows.filter { it.targetType == TargetType.COMMENT.name }.map { it.targetId })
        return rows.map {
            val isPost = it.targetType == TargetType.POST.name
            val target = requireNotNull((if (isPost) posts else comments)[it.targetId]) { "case ${it.id} points at a missing target" }
            ReportCaseResponse(
                id = it.id,
                targetType = TargetType.valueOf(it.targetType),
                targetId = it.targetId,
                postId = target.postId,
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
            actions.save(ModerationAction(actorSub, ActionType.REMOVE_POST, TargetType.POST, case.targetId, removal, clock.instant()))
        } else {
            content.removeComment(case.targetId)
            actions.save(ModerationAction(actorSub, ActionType.REMOVE_COMMENT, TargetType.COMMENT, case.targetId, removal, clock.instant()))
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
    /** The post a reader opens for the case: the target itself for a post, the commented post for a comment. */
    val postId: UUID,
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
