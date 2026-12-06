package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus

/** Pure ABAC rule of the profile module (AD-003): a banned user does not write. No I/O, so a unit test reaches it. */
object ProfilePolicy {
    /** Leaving the forum is a right a ban does not take away (plan lgpd criterion 11): matched exactly, as routed. */
    private val OPEN_TO_BANNED = setOf("POST /api/v1/me/deletion", "DELETE /api/v1/me/deletion")

    fun isOpenToBanned(
        method: String,
        path: String,
    ): Boolean = "$method $path" in OPEN_TO_BANNED

    fun requireCanWrite(profile: UserProfileDto) {
        if (profile.banned) throw ApiException(HttpStatus.FORBIDDEN, "user_banned", "Your account is banned and cannot write.")
    }
}
