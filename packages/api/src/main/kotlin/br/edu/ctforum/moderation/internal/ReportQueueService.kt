package br.edu.ctforum.moderation.internal

import br.edu.ctforum.content.ContentModerationService
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.shared.Cursor
import br.edu.ctforum.shared.CursorPage
import br.edu.ctforum.shared.limitOf
import br.edu.ctforum.shared.nextCursor
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class ReportQueueService(
    private val cases: ReportCaseRepository,
    private val content: ContentModerationService,
    private val postService: PostService,
    private val commentService: CommentService,
    private val actions: ModerationActionRepository,
    private val clock: Clock,
    private val cursors: Cursor,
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
    ): CursorPage<ReportCaseResponse> {
        val size = limitOf(limit)
        return when (status) {
            CaseStatus.OPEN -> pageOfOpen(cursor, size)
            CaseStatus.RESOLVED -> pageOfResolved(cursor, size)
        }
    }

    private fun pageOfOpen(
        cursor: String?,
        size: Int,
    ): CursorPage<ReportCaseResponse> {
        val (count, id) = cursor?.let(::decodeOpen) ?: OPEN_START
        val found = cases.pageOpen(count, id, PageRequest.ofSize(size))
        val next = found.nextCursor { cursors.encode(CaseStatus.OPEN, it.reportCount, it.id) }
        return CursorPage(toResponses(found.content), next)
    }

    private fun pageOfResolved(
        cursor: String?,
        size: Int,
    ): CursorPage<ReportCaseResponse> {
        val (at, id) = cursor?.let(::decodeResolved) ?: RESOLVED_START
        val found = cases.pageResolved(at, id, PageRequest.ofSize(size))
        val next = found.nextCursor { cursors.encode(CaseStatus.RESOLVED, microsOf(requireNotNull(it.resolvedAt)), it.id) }
        return CursorPage(toResponses(found.content), next)
    }

    private fun decodeOpen(cursor: String): Pair<Long, UUID> {
        val (values, id) = cursors.decode(cursor, CaseStatus.OPEN, values = 1)
        return nonNegative(values.single()) to id
    }

    private fun decodeResolved(cursor: String): Pair<Instant, UUID> {
        val (values, id) = cursors.decode(cursor, CaseStatus.RESOLVED, values = 1)
        return Instant.EPOCH.plus(nonNegative(values.single()), ChronoUnit.MICROS) to id
    }

    private fun nonNegative(text: String): Long = text.toLongOrNull()?.takeIf { it >= 0 } ?: throw cursors.invalid()

    private fun microsOf(instant: Instant): Long = ChronoUnit.MICROS.between(Instant.EPOCH, instant)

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

    private companion object {
        /** Before the first page: larger than any count and any id, so the keyset admits every row. */
        val OPEN_START: Pair<Long, UUID> = Long.MAX_VALUE to UUID(-1L, -1L)
        val RESOLVED_START: Pair<Instant, UUID> = Instant.parse("9999-12-31T00:00:00Z") to UUID(-1L, -1L)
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
