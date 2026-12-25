package br.edu.ctforum.profile.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "user_profile")
class UserProfile(
    @Id
    @Column(name = "sub")
    var sub: UUID,
    @Column(name = "nickname", nullable = false, length = 30)
    var nickname: String,
    @Column(name = "created_at", nullable = false)
    var createdAt: Instant,
    @Column(name = "banned_at")
    var bannedAt: Instant? = null,
    @Column(name = "course_id")
    var courseId: UUID? = null,
    @Column(name = "about", length = 160)
    var about: String? = null,
    @Column(name = "bio")
    var bio: String? = null,
    /** A pseudonym: the author of what a deleted account left, owned by no account (plan lgpd door 3). */
    @Column(name = "deleted", nullable = false, updatable = false)
    val deleted: Boolean = false,
)
