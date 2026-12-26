package br.edu.ctforum.account.core

import br.edu.ctforum.email.core.EmailMessage
import org.springframework.web.util.HtmlUtils

/** Pure rules of what the administrators are told when an account is erased (AD-014). It names nobody. No I/O. */
object DeletionEmailPolicy {
    private const val SUBJECT = "Uma conta aguarda exclusão no Keycloak"
    private const val WHAT_HAPPENED = "Uma conta foi apagada no fórum, mas o usuário dela ainda existe no Keycloak."
    private const val WHAT_TO_DO = "Exclua o usuário no console do Keycloak e confirme a exclusão na tela Exclusões:"

    fun message(webUrl: String): EmailMessage {
        val link = "${webUrl.trimEnd('/')}/admin/exclusion"
        val linkHtml = HtmlUtils.htmlEscape(link, "UTF-8")
        return EmailMessage(
            subject = SUBJECT,
            text = "$WHAT_HAPPENED\n\n$WHAT_TO_DO\n\n$link",
            html = "<p>$WHAT_HAPPENED</p><p>$WHAT_TO_DO</p><p><a href=\"$linkHtml\">$linkHtml</a></p>",
        )
    }
}
