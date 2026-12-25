package br.edu.ctforum.email.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface EmailPreferenceRepository : JpaRepository<EmailPreference, UUID> {
    fun existsBySubAndEnabledFalse(sub: UUID): Boolean

    @Modifying
    @Query(
        value = """
            INSERT INTO email_preference (sub, enabled) VALUES (:sub, :enabled)
            ON CONFLICT (sub) DO UPDATE SET enabled = :enabled
        """,
        nativeQuery = true,
    )
    fun upsert(
        @Param("sub") sub: UUID,
        @Param("enabled") enabled: Boolean,
    )
}

interface EmailTypePreferenceRepository : JpaRepository<EmailTypePreference, EmailTypePreferenceId> {
    fun existsBySubAndTypeAndEnabledFalse(
        sub: UUID,
        type: String,
    ): Boolean

    fun findBySubOrderByType(sub: UUID): List<EmailTypePreference>

    @Modifying
    @Query(
        value = """
            INSERT INTO email_type_preference (sub, type, enabled) VALUES (:sub, :type, :enabled)
            ON CONFLICT (sub, type) DO UPDATE SET enabled = :enabled
        """,
        nativeQuery = true,
    )
    fun upsert(
        @Param("sub") sub: UUID,
        @Param("type") type: String,
        @Param("enabled") enabled: Boolean,
    )

    @Modifying
    @Query("DELETE FROM EmailTypePreference p WHERE p.sub = :sub")
    fun deleteOfUser(
        @Param("sub") sub: UUID,
    )
}
