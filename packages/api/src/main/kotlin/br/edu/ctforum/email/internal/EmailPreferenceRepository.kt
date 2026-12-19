package br.edu.ctforum.email.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface EmailPreferenceRepository : JpaRepository<EmailPreference, UUID> {
    fun existsBySubAndEnabledFalse(sub: UUID): Boolean
}

interface EmailTypePreferenceRepository : JpaRepository<EmailTypePreference, EmailTypePreferenceId> {
    fun existsBySubAndTypeAndEnabledFalse(
        sub: UUID,
        type: String,
    ): Boolean
}
