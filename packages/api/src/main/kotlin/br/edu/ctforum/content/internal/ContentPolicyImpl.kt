package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Pure ABAC rules of the content module (AD-003): no I/O. */
@Component
class ContentPolicyImpl(
    private val markdown: MarkdownImpl,
) : ContentPolicy {
    /** Authorship is checked before state (criteria 15, 17 and 30). */
    override fun requireAuthorOfActive(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
    ) {
        if (authorSub != actorSub) throw ApiException(HttpStatus.FORBIDDEN, "not_author", "Only the author can change this content.")
        requireActive(status)
    }

    /** The window does not restart on an earlier edit (criteria 1-3 and 5); deleting is not bound by it. */
    override fun requireEditable(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
        createdAt: Instant,
        now: Instant,
    ) {
        requireAuthorOfActive(authorSub, actorSub, status)
        if (Duration.between(createdAt, now) > EDIT_WINDOW) {
            throw ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "edit_window_closed",
                "Content can only be edited in the first ${EDIT_WINDOW.toMinutes()} minutes.",
            )
        }
    }

    override fun requireCourseAllowed(
        allowedCourseIds: Set<UUID>,
        actorCourseId: UUID?,
        isStaff: Boolean,
    ) {
        if (allowedCourseIds.isEmpty() || isStaff) return
        if (actorCourseId == null || actorCourseId !in allowedCourseIds) {
            throw ApiException(HttpStatus.FORBIDDEN, "course_not_allowed", "This category is open only to some courses.")
        }
    }

    override fun requireActive(status: ContentStatus) {
        if (status != ContentStatus.ACTIVE) {
            throw ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
        }
    }

    override fun childDepth(parentDepth: Int?): Int {
        if (parentDepth == null) return 1
        if (parentDepth >= MAX_DEPTH) {
            throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "max_depth_exceeded", "Replies stop at level $MAX_DEPTH.")
        }
        return parentDepth + 1
    }

    override fun evidenceEndsAt(removedAt: Instant): Instant = removedAt.plus(EVIDENCE_PERIOD)

    override fun evidenceCutoff(now: Instant): Instant = now.minus(EVIDENCE_PERIOD)

    override fun requireCommentBody(body: String) {
        if (body.isEmpty()) throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "The comment is empty.")
    }

    /**
     * The nicknames a body mentions, lowercased, each once, in the order they first appear (criteria 17 and 20): in the
     * text the body displays as Markdown ([MarkdownImpl.mentionableText], so code mentions nobody), an `@` at the start or
     * after a character outside `[A-Za-z0-9_]`, followed by the longest run of those characters.
     */
    fun mentionedNicknames(body: String): List<String> =
        MENTION
            .findAll(markdown.mentionableText(body))
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .toList()

    /**
     * What an edit added (criterion 24): the nicknames of [after] that [before] did not have, in the order of [after].
     * It compares what is written, not who holds it, so a mention that stays is never read again: its nickname may
     * have found an owner, or another one, since (criterion 23).
     */
    fun addedNicknames(
        before: List<String>,
        after: List<String>,
    ): List<String> {
        val kept = before.toSet()
        return after.filterNot { it in kept }
    }

    /**
     * Who a body mentions (criteria 19 and 20): [nicknames] in order of appearance, the ones that belong to nobody and
     * the author left out, then the first [MAX_MENTIONS]. [repliedToSub], whom a comment answers, is told by the reply:
     * when mentioned it stays in the result without taking one of those places.
     */
    fun mentionedUsers(
        nicknames: List<String>,
        ownerOf: Map<String, UUID>,
        authorSub: UUID,
        repliedToSub: UUID?,
    ): Set<UUID> {
        val found = nicknames.mapNotNull { ownerOf[it] }.filter { it != authorSub }.distinct()
        val counted = found.filter { it != repliedToSub }.take(MAX_MENTIONS).toSet()
        return found.filter { it == repliedToSub || it in counted }.toCollection(LinkedHashSet())
    }

    override fun isVisible(status: ContentStatus): Boolean = status == ContentStatus.ACTIVE

    companion object {
        const val MAX_DEPTH = 6

        /** How many people one body can notify (criterion 20). */
        const val MAX_MENTIONS = 10

        /** How long after `createdAt` the author may still edit (criteria 1-3). */
        val EDIT_WINDOW: Duration = Duration.ofMinutes(15)

        /** How long what a moderator removed is kept as evidence. */
        val EVIDENCE_PERIOD: Duration = Duration.ofDays(90)

        private val MENTION = Regex("(?<![A-Za-z0-9_])@([A-Za-z0-9_]+)")
    }
}
