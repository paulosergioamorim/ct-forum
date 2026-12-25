package br.edu.ctforum.account.core

import br.edu.ctforum.account.AccountErased
import br.edu.ctforum.email.core.EmailSender
import org.springframework.beans.factory.annotation.Value
import org.springframework.modulith.events.ApplicationModuleListener
import org.springframework.stereotype.Component

/**
 * Tells the administrators that an identity awaits its deletion, once per erased account. A send that throws leaves the
 * publication in the registry, which sends it again. The registry stores the method by its class and signature: renaming
 * or moving it strands its pending publications.
 */
@Component
class AccountErasedListener(
    private val emails: EmailSender,
    @param:Value($$"${forum.web.url}") private val webUrl: String,
) {
    @ApplicationModuleListener
    fun on(
        @Suppress("UNUSED_PARAMETER") event: AccountErased,
    ) = emails.sendToAdmins(DeletionEmailPolicy.message(webUrl))
}
