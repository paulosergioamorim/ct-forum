package br.edu.ctforum.account.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * The request to delete one account (plan lgpd door 2), keyed by its `sub`. Read only: rows are written by the
 * conditional statements of [AccountDeletionRepository].
 */
@Entity
@Table(name = "account_deletion")
class AccountDeletion(
    @Id
    @Column(name = "sub")
    var sub: UUID,
    /** What replaces the `sub` in every other table when the account is erased (door 3). */
    @Column(name = "pseudonym", nullable = false)
    var pseudonym: UUID,
    @Column(name = "requested_at", nullable = false)
    var requestedAt: Instant,
    @Column(name = "effective_at", nullable = false)
    var effectiveAt: Instant,
    @Column(name = "erased_at")
    var erasedAt: Instant?,
    @Column(name = "identity_deleted_at")
    var identityDeletedAt: Instant?,
    @Column(name = "erase_content", nullable = false)
    var eraseContent: Boolean,
)
