package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.UserProfileDto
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
)

fun UserProfile.toDto() = UserProfileDto(sub = sub, nickname = nickname, banned = bannedAt != null, courseId = courseId)
