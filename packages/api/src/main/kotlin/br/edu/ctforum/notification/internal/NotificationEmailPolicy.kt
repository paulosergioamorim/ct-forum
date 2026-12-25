package br.edu.ctforum.notification.internal

import br.edu.ctforum.email.core.EmailMessage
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
        )}</strong></p><p>${HtmlUtils.htmlEscape(excerpt, "UTF-8")}</p><p><a href=\"${escape(link)}\">${escape(link)}</a></p>"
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

    /**
     * What the moderation decided, told to the one it is about. It names the post's [title] and links to it when there is a
     * [link]; it never names the moderator, the reason or the removed text, which this function does not even receive.
     */
    fun moderationMessage(
        kind: ModerationKind,
        title: String?,
        link: String?,
    ): EmailMessage {
        val subject = moderationSubject(kind)
        val about = moderationSentence(kind, title)
        val text = listOfNotNull(subject, about, link).joinToString("\n\n")
        val linkHtml = link?.let { "<p><a href=\"${escape(it)}\">${escape(it)}</a></p>" }.orEmpty()
        val html = "<p><strong>${escape(subject)}</strong></p><p>${escape(about)}</p>$linkHtml"
        return EmailMessage(subject, text, html)
    }

    private fun escape(text: String) = HtmlUtils.htmlEscape(text, "UTF-8")

    private fun moderationSubject(kind: ModerationKind): String =
        when (kind) {
            ModerationKind.REMOVE_POST -> "Seu post foi removido pela moderação"
            ModerationKind.REMOVE_COMMENT -> "Seu comentário foi removido pela moderação"
            ModerationKind.BAN -> "Sua conta foi suspensa"
            ModerationKind.UNBAN -> "Sua suspensão foi retirada"
        }

    private fun moderationSentence(
        kind: ModerationKind,
        title: String?,
    ): String {
        val post = title?.let { "“$it”" } ?: "um post"
        return when (kind) {
            ModerationKind.REMOVE_POST -> "A moderação removeu seu post $post."
            ModerationKind.REMOVE_COMMENT -> "A moderação removeu seu comentário em $post."
            ModerationKind.BAN -> "Sua conta foi suspensa pela moderação."
            ModerationKind.UNBAN -> "A moderação retirou a suspensão da sua conta."
        }
    }
}
