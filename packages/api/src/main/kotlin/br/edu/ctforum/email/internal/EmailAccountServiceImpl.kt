package br.edu.ctforum.email.internal

import br.edu.ctforum.email.EmailAccountService
import br.edu.ctforum.email.EmailPreferencesExportDto
import br.edu.ctforum.email.EmailTypePreferenceExportDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class EmailAccountServiceImpl(
    private val preferences: EmailPreferenceRepository,
    private val typePreferences: EmailTypePreferenceRepository,
) : EmailAccountService {
    @Transactional(readOnly = true)
    override fun export(sub: UUID): EmailPreferencesExportDto {
        val global = preferences.findById(sub).map { it.enabled }.orElse(true)
        val types = typePreferences.findBySubOrderByType(sub).map { EmailTypePreferenceExportDto(it.type, it.enabled) }
        return EmailPreferencesExportDto(global, types)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(sub: UUID) {
        preferences.deleteById(sub)
        typePreferences.deleteOfUser(sub)
    }
}
