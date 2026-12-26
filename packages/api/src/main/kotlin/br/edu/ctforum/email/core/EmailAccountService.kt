package br.edu.ctforum.email.core

import br.edu.ctforum.email.persistence.EmailPreferenceRepository
import br.edu.ctforum.email.persistence.EmailTypePreferenceRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** What `email` holds of one account: what it exports of it and how it erases it. */
@Service
class EmailAccountService(
    private val preferences: EmailPreferenceRepository,
    private val typePreferences: EmailTypePreferenceRepository,
    private val outbox: EmailOutbox,
) {
    /** The switches of [sub]: the global one and each type it stored. A fixed number of statements. */
    @Transactional(readOnly = true)
    fun export(sub: UUID): EmailPreferencesExportDto {
        val global = preferences.findById(sub).map { it.enabled }.orElse(true)
        val types = typePreferences.findBySubOrderByType(sub).map { EmailTypePreferenceExportDto(it.type, it.enabled) }
        return EmailPreferencesExportDto(global, types)
    }

    /**
     * Deletes the global switch and every type switch of [sub], the only thing that deletes the type switches, and the
     * emails waiting for it or because of it. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(sub: UUID) {
        preferences.deleteById(sub)
        typePreferences.deleteOfUser(sub)
        outbox.erase(sub)
    }
}

/** [enabled] is the global switch, `true` when none is stored; [types] holds only the types the account stored. */
data class EmailPreferencesExportDto(
    val enabled: Boolean,
    val types: List<EmailTypePreferenceExportDto>,
)

data class EmailTypePreferenceExportDto(
    val type: String,
    val enabled: Boolean,
)
