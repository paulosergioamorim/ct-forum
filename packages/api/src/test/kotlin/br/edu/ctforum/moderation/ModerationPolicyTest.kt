package br.edu.ctforum.moderation

import br.edu.ctforum.moderation.internal.ModerationPolicy
import br.edu.ctforum.shared.error.ApiException
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Plan phase-1 criterion 40: a moderator cannot ban themselves. Pure, no Spring and no Docker. */
class ModerationPolicyTest {
    @Test
    fun `criterion 40 - banning yourself is cannot_ban_self with 422`() {
        val me = UUID.randomUUID()
        val failure = assertFailsWith<ApiException> { ModerationPolicy.checkCanBan(me, me) }
        assertEquals("cannot_ban_self", failure.code)
        assertEquals(422, failure.status.value())
    }

    @Test
    fun `criterion 40 - banning someone else is allowed`() {
        ModerationPolicy.checkCanBan(UUID.randomUUID(), UUID.randomUUID())
    }
}
