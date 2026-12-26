package br.edu.ctforum.profile

import br.edu.ctforum.profile.core.ProfilePolicy
import br.edu.ctforum.profile.core.UserProfileDto
import br.edu.ctforum.shared.error.ApiException
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    @Test
    fun `lgpd criterion 11 - a banned user may ask for and cancel the deletion of the account`() {
        assertTrue(ProfilePolicy.isOpenToBanned("POST", "/api/v1/me/deletion"))
        assertTrue(ProfilePolicy.isOpenToBanned("DELETE", "/api/v1/me/deletion"))
    }

    @Test
    fun `lgpd criterion 11 - no other method or path is open to a banned user`() {
        assertFalse(ProfilePolicy.isOpenToBanned("PUT", "/api/v1/me/deletion"))
        assertFalse(ProfilePolicy.isOpenToBanned("PATCH", "/api/v1/me"))
        assertFalse(ProfilePolicy.isOpenToBanned("POST", "/api/v1/me/deletion/now"))
        assertFalse(ProfilePolicy.isOpenToBanned("DELETE", "/api/v1/moderation/users/me/deletion"))
    }
}
