package br.edu.ctforum.integration.profile

import br.edu.ctforum.profile.ProfileService
import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@IntegrationTest
class ProfileLookupTest {
    @Autowired
    lateinit var profiles: ProfileService

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Test
    fun `findDtos returns the known subs, skips the unknown and reports the ban state`() {
        val ana = UUID.randomUUID()
        val bob = UUID.randomUUID()
        profiles.ensureProfile(ana, "lookup_ana")
        profiles.ensureProfile(bob, "lookup_bob")
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", bob)

        val found = profiles.findDtos(setOf(ana, bob, UUID.randomUUID()))

        assertEquals(setOf(ana, bob), found.keys)
        assertEquals("lookup_ana", found.getValue(ana).nickname)
        assertFalse(found.getValue(ana).banned)
        assertTrue(found.getValue(bob).banned)
    }

    @Test
    fun `findDtos of an empty set is empty`() {
        assertEquals(emptyMap(), profiles.findDtos(emptySet()))
    }
}
