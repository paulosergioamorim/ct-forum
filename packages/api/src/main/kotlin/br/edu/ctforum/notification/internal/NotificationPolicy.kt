package br.edu.ctforum.notification.internal

import java.util.UUID

data class Recipient(
    val sub: UUID,
    val type: NotificationType,
)

/** Pure rules of the notification module (AD-014): who is told about a piece of content, and why. No I/O. */
object NotificationPolicy {
    /** How many `MENTION` notifications one post or comment can ever create, its edits included. */
    const val MAX_MENTIONS_PER_SOURCE = 10

    /**
     * What of [recipients] is still to be created, given who was [alreadyTold] about the same content: nobody twice,
     * and mentions only while there are places left of [MAX_MENTIONS_PER_SOURCE], in the order given. A `REPLY` takes
     * no place, and neither does someone already told. A mention removed from the body keeps its place taken, because
     * the notification stays.
     */
    fun admitForContent(
        recipients: List<Recipient>,
        alreadyTold: Map<UUID, NotificationType>,
    ): List<Recipient> {
        val notYetTold = recipients.filter { it.sub !in alreadyTold }
        val (mentions, others) = notYetTold.partition { it.type == NotificationType.MENTION }
        return others + mentions.take(mentionPlacesLeft(alreadyTold))
    }

    private fun mentionPlacesLeft(alreadyTold: Map<UUID, NotificationType>): Int {
        val taken = alreadyTold.values.count { it == NotificationType.MENTION }
        return (MAX_MENTIONS_PER_SOURCE - taken).coerceAtLeast(0)
    }

    /**
     * Whom of [recipients] can be told by [actorSub], given the pseudonyms of [deleted] accounts: nobody by one of
     * them, and none of them (plan lgpd criterion 22).
     */
    fun reachable(
        recipients: List<Recipient>,
        actorSub: UUID,
        deleted: Set<UUID>,
    ): List<Recipient> = if (actorSub in deleted) emptyList() else recipients.filter { it.sub !in deleted }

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
     * An edited comment tells whom the edit added, but never with a `MENTION` the person it answers, who is told by the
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
