package br.edu.ctforum.profile

import br.edu.ctforum.profile.internal.CourseRepository
import br.edu.ctforum.profile.internal.UserProfile
import br.edu.ctforum.profile.internal.UserProfileRepository
import br.edu.ctforum.shared.ApiException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ProfileService(
    private val repository: UserProfileRepository,
    private val courses: CourseRepository,
) {
    /** One query for many subs (AD-008 §3). Subs without a profile are absent from the map. */
    @Transactional(readOnly = true)
    fun findDtos(subs: Set<UUID>): Map<UUID, UserProfileDto> =
        if (subs.isEmpty()) emptyMap() else repository.findAllById(subs).map { it.toDto() }.associateBy { it.sub }

    /**
     * Who holds each of these lowercase nicknames, compared without case, with one query. Nicknames nobody holds are
     * absent from the map.
     */
    @Transactional(readOnly = true)
    fun findSubsByNickname(nicknames: Set<String>): Map<String, UUID> =
        if (nicknames.isEmpty()) {
            emptyMap()
        } else {
            repository.findByLowerNickname(nicknames).associate { it.nickname.lowercase() to it.sub }
        }

    /** Idempotent and safe under concurrency: the PK on `sub` and `ON CONFLICT DO NOTHING` leave exactly one row. */
    @Transactional
    fun ensureProfile(
        sub: UUID,
        preferredUsername: String?,
    ): UserProfileDto {
        repository.findById(sub).orElse(null)?.let { return it.toDto() }
        val base = NicknameGenerator.base(preferredUsername, sub)
        val candidates = listOf(base, NicknameGenerator.withSuffix(base, sub), "user_${sub.toString().replace("-", "").take(24)}")
        for (nickname in candidates) {
            repository.insertIfAbsent(sub, nickname)
            // Either we inserted, or a concurrent request for the same sub did; otherwise the nickname was taken.
            repository.findById(sub).orElse(null)?.let { return it.toDto() }
        }
        error("Could not allocate a nickname for $sub")
    }

    /**
     * `null` leaves a field as it is (AD-013); the caller guarantees one of them is set. An unknown [courseId] is 404
     * `course_not_found` and changes nothing. The unique index on `lower(nickname)` decides a nickname clash; the
     * user's own row never conflicts with itself.
     */
    @Transactional
    fun updateMe(
        sub: UUID,
        nickname: String?,
        courseId: UUID?,
    ): UserProfileDto {
        val profile = repository.findById(sub).orElseThrow { userNotFound() }
        if (courseId != null) {
            if (!courses.existsById(courseId)) throw courseNotFound()
            profile.courseId = courseId
        }
        if (nickname != null) profile.nickname = nickname
        try {
            repository.saveAndFlush(profile)
        } catch (_: DataIntegrityViolationException) {
            throw ApiException(HttpStatus.CONFLICT, "nickname_taken", "That nickname is already in use.")
        }
        return profile.toDto()
    }

    /** Returns whether the state changed. No profile row means 404 `user_not_found`. */
    @Transactional
    fun ban(sub: UUID): Boolean = repository.ban(sub) == 1 || stateUnchanged(sub)

    /** Returns whether the state changed. No profile row means 404 `user_not_found`. */
    @Transactional
    fun unban(sub: UUID): Boolean = repository.unban(sub) == 1 || stateUnchanged(sub)

    /** The conditional update touched no row: the user is already in the wanted state, or does not exist. */
    private fun stateUnchanged(sub: UUID): Boolean {
        if (!repository.existsById(sub)) throw userNotFound()
        return false
    }

    private fun userNotFound() = ApiException(HttpStatus.NOT_FOUND, "user_not_found", "No such user.")

    private fun UserProfile.toDto() = UserProfileDto(sub = sub, nickname = nickname, banned = bannedAt != null, courseId = courseId)
}
