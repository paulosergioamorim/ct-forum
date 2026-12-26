package br.edu.ctforum.account.persistence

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

    fun existsBySubAndErasedAtIsNotNull(sub: UUID): Boolean

    /** The accounts whose request is due at [now] and not yet erased, the longest due first. */
    @Query("SELECT d.sub FROM AccountDeletion d WHERE d.erasedAt IS NULL AND d.effectiveAt <= :now ORDER BY d.effectiveAt, d.sub")
    fun findDue(
        @Param("now") now: Instant,
    ): List<UUID>

    /**
     * Marks a due request as erased, in one statement that holds the row until the transaction ends: 1 when it is still
     * there and due, 0 when it was cancelled or another run took it.
     */
    @Modifying(clearAutomatically = true)
    @Query(
        value = """
            UPDATE account_deletion SET erased_at = :now
            WHERE sub = :sub AND erased_at IS NULL AND effective_at <= :now
        """,
        nativeQuery = true,
    )
    fun claim(
        @Param("sub") sub: UUID,
        @Param("now") now: Instant,
    ): Int

    /** The requests erased here whose Keycloak user is not confirmed as deleted, the longest waiting first. */
    @Query(
        """
        SELECT d FROM AccountDeletion d
        WHERE d.erasedAt IS NOT NULL AND d.identityDeletedAt IS NULL
        ORDER BY d.erasedAt, d.sub
        """,
    )
    fun findAwaitingIdentityDeletion(): List<AccountDeletion>

    /**
     * Records that the Keycloak user of an erased account is gone, in one statement (AD-012): 1 the first time, 0 when
     * it was already recorded, the account is not erased or there is no request.
     */
    @Modifying
    @Query(
        value = """
            UPDATE account_deletion SET identity_deleted_at = :now
            WHERE sub = :sub AND erased_at IS NOT NULL AND identity_deleted_at IS NULL
        """,
        nativeQuery = true,
    )
    fun markIdentityDeleted(
        @Param("sub") sub: UUID,
        @Param("now") now: Instant,
    ): Int

    /** The accounts whose Keycloak user was deleted at [before] or earlier. */
    @Query("SELECT d.sub FROM AccountDeletion d WHERE d.identityDeletedAt <= :before ORDER BY d.identityDeletedAt, d.sub")
    fun findSettled(
        @Param("before") before: Instant,
    ): List<UUID>

    /**
     * Removes a settled request, in one statement that holds the row until the transaction ends: 1 when it was still
     * there, 0 when another run took it.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM account_deletion WHERE sub = :sub AND identity_deleted_at <= :before", nativeQuery = true)
    fun deleteSettled(
        @Param("sub") sub: UUID,
        @Param("before") before: Instant,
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
