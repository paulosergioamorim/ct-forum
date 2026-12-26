package br.edu.ctforum.moderation.core

import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.core.ContentPolicy
import br.edu.ctforum.content.core.ContentTargetDto
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.moderation.persistence.ReportCaseRepository
import br.edu.ctforum.moderation.persistence.ReportRepository
import br.edu.ctforum.shared.error.ApiException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ReportService(
    private val posts: PostService,
    private val comments: CommentService,
    private val cases: ReportCaseRepository,
    private val reports: ReportRepository,
    private val policy: ContentPolicy,
) {
    @Transactional
    fun reportPost(
        reporterSub: UUID,
        postId: UUID,
        reason: ReportReason,
        details: String?,
    ) {
        val target =
            posts.targets(listOf(postId))[postId] ?: throw ApiException.postNotFound()
        report(reporterSub, TargetType.POST, target, reason, details)
    }

    @Transactional
    fun reportComment(
        reporterSub: UUID,
        commentId: UUID,
        reason: ReportReason,
        details: String?,
    ) {
        val target =
            comments.targets(listOf(commentId))[commentId]
                ?: throw ApiException.commentNotFound()
        report(reporterSub, TargetType.COMMENT, target, reason, details)
    }

    /**
     * Joins the target's OPEN case, opening it when missing. A repeated report rolls the transaction back, so a case
     * opened only for it disappears again (criterion 37).
     */
    private fun report(
        reporterSub: UUID,
        type: TargetType,
        target: ContentTargetDto,
        reason: ReportReason,
        details: String?,
    ) {
        ReportPolicy.requireNotOwn(target.authorSub, reporterSub)
        // The content must still be `ACTIVE` (criterion 39).
        policy.requireActive(target.status)
        val caseId = cases.openOrGet(type.name, target.id)
        if (reports.insertReportIfAbsent(caseId, type.name, target.id, reporterSub, reason.name, details) == 0) {
            throw ReportPolicy.alreadyReported()
        }
    }
}
