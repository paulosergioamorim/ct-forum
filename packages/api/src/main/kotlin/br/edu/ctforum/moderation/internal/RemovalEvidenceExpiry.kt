package br.edu.ctforum.moderation.internal

import br.edu.ctforum.content.ContentAccountService
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Turns on `@Scheduled` for [RemovalEvidenceExpiry]. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class ModerationSchedulingConfig

/**
 * Ends the evidence period of what moderators removed from deleted accounts (plan lgpd criteria 25-27, AD-054 and
 * AD-055): 90 days after the removal the text of the content and the reason of the removal are erased, together.
 */
@Component
class RemovalEvidenceExpiry(
    private val content: ContentAccountService,
    private val actions: ModerationActionRepository,
) {
    /** Every deleted account, every hour. */
    @Scheduled(fixedDelayString = "PT1H")
    @Transactional
    fun run() = expire(null)

    /** The same for the pseudonym [authorSub] alone, or for all with `null`. It joins the caller's transaction. */
    @Transactional
    fun expire(authorSub: UUID?) {
        val erased = content.eraseExpiredRemovals(authorSub)
        if (erased.postIds.isNotEmpty()) actions.eraseReasons(TargetType.POST.name, erased.postIds)
        if (erased.commentIds.isNotEmpty()) actions.eraseReasons(TargetType.COMMENT.name, erased.commentIds)
    }
}
