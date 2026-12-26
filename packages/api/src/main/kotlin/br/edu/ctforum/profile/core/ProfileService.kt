package br.edu.ctforum.profile.core

import br.edu.ctforum.course.core.CourseService
import br.edu.ctforum.profile.persistence.UserProfile
import br.edu.ctforum.profile.persistence.UserProfileRepository
import br.edu.ctforum.shared.error.ApiException
import br.edu.ctforum.shared.markdown.Markdown
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ProfileService(
    private val repository: UserProfileRepository,
    private val courses: CourseService,
    private val markdown: Markdown,
) {
    /** The profiles of many users, with one query. Subs without a profile are absent from the map. */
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
            // Checked after the insert, which waits for an erasure still giving the nickname up (plan lgpd criterion 20).
            if (repository.insertIfAbsent(sub, nickname) == 1 && repository.isRetired(nickname)) {
                repository.deleteBySub(sub)
                continue
            }
            // Either we inserted, or a concurrent request for the same sub did; otherwise the nickname was taken.
            repository.findById(sub).orElse(null)?.let { return it.toDto() }
        }
        error("Could not allocate a nickname for $sub")
    }

    /**
     * `null` leaves a field as it is (AD-013); the caller guarantees one of them is set. An empty [about] or [bio]
     * clears it; a [bio] is accepted as Markdown (HTML, images and other addresses are refused, plan profile
     * criterion 4). An unknown [courseId] is 404 `course_not_found` and changes nothing. The unique index on `lower(nickname)` decides a nickname clash; the
     * user's own row never conflicts with itself.
     */
    @Transactional
    fun updateMe(
        sub: UUID,
        nickname: String?,
        courseId: UUID?,
        about: String? = null,
        bio: String? = null,
    ): UserProfileDto {
        if (nickname == null && courseId == null && about == null && bio == null) {
            throw ApiException.validation("Send a nickname, a courseId, an about or a bio.")
        }
        val profile = repository.findById(sub).orElseThrow { userNotFound() }
        if (about != null) profile.about = about.ifEmpty { null }
        if (bio != null) profile.bio = bio.ifEmpty { null }?.let(markdown::accept)
        if (courseId != null) {
            courses.requireAllExist(listOf(courseId))
            profile.courseId = courseId
        }
        if (nickname != null) profile.nickname = nickname
        try {
            repository.saveAndFlush(profile)
        } catch (_: DataIntegrityViolationException) {
            throw nicknameTaken()
        }
        // Read after the write, which waits for an erasure still giving the nickname up. The refusal undoes the change.
        if (nickname != null && repository.isRetired(nickname)) throw nicknameTaken()
        return profile.toDto()
    }

    /** Bans a user and returns whether the state changed. 404 `user_not_found` when the user has no profile. */
    @Transactional
    fun ban(sub: UUID): Boolean = repository.ban(sub) == 1 || stateUnchanged(sub)

    /** Lifts a ban and returns whether the state changed. 404 `user_not_found` when the user has no profile. */
    @Transactional
    fun unban(sub: UUID): Boolean = repository.unban(sub) == 1 || stateUnchanged(sub)

    /** The conditional update touched no row: the user is already in the wanted state, or does not exist. */
    private fun stateUnchanged(sub: UUID): Boolean {
        if (!repository.existsBySubAndDeletedFalse(sub)) throw userNotFound()
        return false
    }

    /** A profile that exists and is not the pseudonym of a deleted account; 404 `user_not_found` otherwise. */
    @Transactional(readOnly = true)
    fun requireVisible(sub: UUID): VisibleProfileDto {
        val profile = repository.findById(sub).orElse(null)?.takeIf { !it.deleted } ?: throw userNotFound()
        return VisibleProfileDto(profile.sub, profile.nickname, profile.courseId, profile.about, profile.bio, profile.createdAt)
    }

    private fun nicknameTaken() = ApiException(HttpStatus.CONFLICT, "nickname_taken", "That nickname is already in use.")

    private fun userNotFound() = ApiException(HttpStatus.NOT_FOUND, "user_not_found", "No such user.")

    private fun UserProfile.toDto() =
        UserProfileDto(
            sub = sub,
            nickname = nickname,
            banned = bannedAt != null,
            courseId = courseId,
            about = about,
            bio = bio,
            deleted = deleted,
        )
}
