package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus

/** Pure ABAC rule of the profile module (AD-003): a banned user does not write. No I/O, so a unit test reaches it. */
object ProfilePolicy {
    fun requireCanWrite(profile: UserProfileDto) {
        if (profile.banned) throw ApiException(HttpStatus.FORBIDDEN, "user_banned", "Your account is banned and cannot write.")
    }
}
