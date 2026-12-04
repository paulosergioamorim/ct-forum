package br.edu.ctforum.notification

import java.util.UUID

data class Recipient(
    val sub: UUID,
    val type: NotificationType,
)

/** Pure rules of the notification module (AD-014): who is told about a piece of content, and why. No I/O. */
object NotificationPolicy {
    /** A new comment tells the author of what it answers, and nobody else; never the one who wrote it (criteria 1-3). */
    fun recipientsOfComment(
        authorSub: UUID,
        repliedToSub: UUID,
    ): List<Recipient> = listOf(Recipient(repliedToSub, NotificationType.REPLY)).filter { it.sub != authorSub }
}
