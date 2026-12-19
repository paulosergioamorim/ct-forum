package br.edu.ctforum.notification.internal

import br.edu.ctforum.email.EmailMessage
import org.springframework.web.util.HtmlUtils
import java.util.UUID

/** Pure rules of what a notification email says (AD-014): subject, plain text and HTML, in Portuguese. No I/O. */
object NotificationEmailPolicy {
    fun linkToPost(
        webUrl: String,
        postId: UUID,
    ): String = "${webUrl.trimEnd('/')}/posts/$postId"

    /** [excerpt] is plain text; the HTML part escapes it, so nothing of the comment reaches it as markup. */
    fun message(
        type: NotificationType,
        replyTo: ReplyTarget?,
        actorNickname: String,
        excerpt: String,
        link: String,
    ): EmailMessage {
        val subject = subject(type, replyTo, actorNickname)
        val text = "$subject\n\n$excerpt\n\n$link"
        val html = "<p><strong>${HtmlUtils.htmlEscape(
            subject,
        )}</strong></p><p>${HtmlUtils.htmlEscape(excerpt, "UTF-8")}</p><p><a href=\"$link\">$link</a></p>"
        return EmailMessage(subject, text, html)
    }

    private fun subject(
        type: NotificationType,
        replyTo: ReplyTarget?,
        actorNickname: String,
    ): String =
        when {
            type == NotificationType.MENTION -> "@$actorNickname mencionou você"
            replyTo == ReplyTarget.COMMENT -> "@$actorNickname respondeu ao seu comentário"
            else -> "@$actorNickname respondeu ao seu post"
        }
}
