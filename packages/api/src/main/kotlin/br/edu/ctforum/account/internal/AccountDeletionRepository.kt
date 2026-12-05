package br.edu.ctforum.account.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface AccountDeletionRepository : JpaRepository<AccountDeletion, UUID> {
    /** Returns 0 when the sub already has a request, also one a concurrent transaction has just written. */
    @Modifying
    @Query(
        value = """
            INSERT INTO account_deletion (sub, pseudonym, requested_at, effective_at, erase_content)
            VALUES (:sub, :pseudonym, :requestedAt, :effectiveAt, :eraseContent)
            ON CONFLICT (sub) DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
        @Param("requestedAt") requestedAt: Instant,
        @Param("effectiveAt") effectiveAt: Instant,
        @Param("eraseContent") eraseContent: Boolean,
    ): Int

    /**
     * Removes the request only while the account is not erased, in one statement: it waits for a transaction that is
     * erasing the row and then leaves it. Returns the rows removed (0 or 1).
     */
    @Modifying
    @Query(value = "DELETE FROM account_deletion WHERE sub = :sub AND erased_at IS NULL", nativeQuery = true)
    fun deleteUnlessErased(
        @Param("sub") sub: UUID,
    ): Int
}
