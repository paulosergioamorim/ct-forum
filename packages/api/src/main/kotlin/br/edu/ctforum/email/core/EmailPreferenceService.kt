package br.edu.ctforum.email.core

import br.edu.ctforum.email.persistence.EmailPreferenceRepository
import br.edu.ctforum.email.persistence.EmailTypePreferenceRepository
import br.edu.ctforum.shared.error.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class EmailPreferenceService(
    private val preferences: EmailPreferenceRepository,
    private val typePreferences: EmailTypePreferenceRepository,
) {
    /** The global switch and every [EmailType], on where the account stored nothing. */
    @Transactional(readOnly = true)
    fun get(sub: UUID): EmailPreferencesResponse {
        val global = preferences.findById(sub).map { it.enabled }.orElse(true)
        val stored = typePreferences.findBySubOrderByType(sub).associate { it.type to it.enabled }
        return EmailPreferencesResponse(global, EmailType.entries.map { EmailTypeResponse(it, stored[it.name] ?: true) })
    }

    /** Never touches the type switches: they come back as they were when the global one is switched on again. */
    @Transactional
    fun setGlobal(
        sub: UUID,
        enabled: Boolean,
    ): GlobalEmailPreferenceResponse {
        preferences.upsert(sub, enabled)
        return GlobalEmailPreferenceResponse(enabled)
    }

    /** 404 `email_type_not_found` when [typeName] is not an [EmailType]. */
    @Transactional
    fun setType(
        sub: UUID,
        typeName: String,
        enabled: Boolean,
    ): EmailTypeResponse {
        val type =
            EmailType.entries.firstOrNull { it.name == typeName }
                ?: throw ApiException(HttpStatus.NOT_FOUND, "email_type_not_found", "Unknown email type.")
        typePreferences.upsert(sub, type.name, enabled)
        return EmailTypeResponse(type, enabled)
    }
}
