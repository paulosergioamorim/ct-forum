package br.edu.ctforum.profile

import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.profile.internal.ProfilePolicy
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Criterion 43, the rule itself: a banned profile does not write, any other does. */
class ProfilePolicyTest {
    private fun profile(banned: Boolean) = UserProfileDto(UUID.randomUUID(), "ana_lima", banned, null)

    @Test
    fun `criterion 43 - a profile that is not banned may write`() {
        ProfilePolicy.requireCanWrite(profile(banned = false))
    }

    @Test
    fun `criterion 43 - a banned profile is refused with 403 user_banned`() {
        val error = assertFailsWith<ApiException> { ProfilePolicy.requireCanWrite(profile(banned = true)) }
        assertEquals(403, error.status.value())
        assertEquals("user_banned", error.code)
    }
}
