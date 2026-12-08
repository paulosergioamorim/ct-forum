package br.edu.ctforum.moderation.internal

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ReportService(
    private val posts: PostService,
    private val comments: CommentService,
    private val cases: ReportCaseRepository,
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
            posts.targets(listOf(postId))[postId] ?: throw ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")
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
                ?: throw ApiException(HttpStatus.NOT_FOUND, "comment_not_found", "Comment not found.")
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
        ReportPolicy.requireReportable(target.authorSub, reporterSub, target.status, policy)
        val caseId = cases.openOrGet(type.name, target.id)
        if (cases.insertReportIfAbsent(caseId, type.name, target.id, reporterSub, reason.name, details) == 0) {
            throw ReportPolicy.alreadyReported()
        }
    }
}
