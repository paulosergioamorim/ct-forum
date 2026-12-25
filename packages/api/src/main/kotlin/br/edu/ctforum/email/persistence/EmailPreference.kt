package br.edu.ctforum.email.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Table
import java.io.Serializable
import java.util.UUID

/** The global switch of an account: no row means on. Switching it never touches [EmailTypePreference]. */
@Entity
@Table(name = "email_preference")
class EmailPreference(
    @Id
    @Column(name = "sub")
    var sub: UUID,
    @Column(name = "enabled", nullable = false)
    var enabled: Boolean,
)

data class EmailTypePreferenceId(
    val sub: UUID = UUID(0, 0),
    val type: String = "",
) : Serializable

/** The switch of one type for one account: no row means on. [type] is the name of an `EmailType`. */
@Entity
@Table(name = "email_type_preference")
@IdClass(EmailTypePreferenceId::class)
class EmailTypePreference(
    @Id
    @Column(name = "sub", nullable = false, updatable = false)
    val sub: UUID,
    @Id
    @Column(name = "type", nullable = false, updatable = false)
    val type: String,
    @Column(name = "enabled", nullable = false)
    var enabled: Boolean,
)
