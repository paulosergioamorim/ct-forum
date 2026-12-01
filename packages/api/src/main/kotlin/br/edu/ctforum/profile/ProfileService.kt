package br.edu.ctforum.profile

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ProfileService(
    private val repository: UserProfileRepository,
) {
    /** Idempotent and safe under concurrency: the PK on `sub` and `ON CONFLICT DO NOTHING` leave exactly one row. */
    @Transactional
    fun ensureProfile(
        sub: UUID,
        preferredUsername: String?,
    ): UserProfile {
        repository.findById(sub).orElse(null)?.let { return it }
        val base = NicknameGenerator.base(preferredUsername, sub)
        val candidates = listOf(base, NicknameGenerator.withSuffix(base, sub), "user_${sub.toString().replace("-", "").take(24)}")
        for (nickname in candidates) {
            repository.insertIfAbsent(sub, nickname)
            // Either we inserted, or a concurrent request for the same sub did; otherwise the nickname was taken.
            repository.findById(sub).orElse(null)?.let { return it }
        }
        error("Could not allocate a nickname for $sub")
    }
}
