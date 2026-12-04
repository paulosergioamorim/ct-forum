package br.edu.ctforum.notification

import java.util.UUID

data class Recipient(
    val sub: UUID,
    val type: NotificationType,
)

/** Pure rules of the notification module (AD-014): who is told about a piece of content, and why. No I/O. */
object NotificationPolicy {
    /** A new post tells the people it mentions, never its own author (criteria 17 and 19). */
    fun recipientsOfPost(
        authorSub: UUID,
        mentionedSubs: Set<UUID>,
    ): List<Recipient> = mentions(mentionedSubs, except = setOf(authorSub))

    /**
     * A new comment tells the author of what it answers (criteria 1 and 2) and the people it mentions (criterion 17).
     * Who is answered and mentioned gets the `REPLY` only (criterion 21); nobody is told of their own comment.
     */
    fun recipientsOfComment(
        authorSub: UUID,
        repliedToSub: UUID,
        mentionedSubs: Set<UUID>,
    ): List<Recipient> =
        listOf(Recipient(repliedToSub, NotificationType.REPLY)).filter { it.sub != authorSub } +
            mentions(mentionedSubs, except = setOf(authorSub, repliedToSub))

    /**
     * An edited comment tells whom it now mentions, but never with a `MENTION` the person it answers, who is told by the
     * reply (criterion 26), even if this event is consumed first. Whoever was already told about this comment is left
     * as is by the storage (criteria 24 and 25). An edited post follows [recipientsOfPost].
     */
    fun recipientsOfCommentEdit(
        authorSub: UUID,
        repliedToSub: UUID,
        mentionedSubs: Set<UUID>,
    ): List<Recipient> = mentions(mentionedSubs, except = setOf(authorSub, repliedToSub))

    private fun mentions(
        mentionedSubs: Set<UUID>,
        except: Set<UUID>,
    ): List<Recipient> = (mentionedSubs - except).map { Recipient(it, NotificationType.MENTION) }
}
