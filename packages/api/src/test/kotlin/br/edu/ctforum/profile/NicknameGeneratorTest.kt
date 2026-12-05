package br.edu.ctforum.profile

import br.edu.ctforum.profile.internal.NicknameGenerator
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.test.assertEquals

class NicknameGeneratorTest {
    private val sub = UUID.fromString("3f9a1b2c-0000-4000-8000-000000000000")

    @Test
    fun `lowercases and replaces characters outside a-z 0-9 underscore`() {
        assertEquals("maria_silva", NicknameGenerator.base("Maria.Silva", sub))
        assertEquals("jo_o", NicknameGenerator.base("joão", sub))
    }

    @Test
    fun `cuts to 30 characters`() {
        assertEquals("a".repeat(30), NicknameGenerator.base("a".repeat(40), sub))
    }

    @Test
    fun `missing or blank claim falls back to user_ plus 8 chars of the sub`() {
        assertEquals("user_3f9a1b2c", NicknameGenerator.base(null, sub))
        assertEquals("user_3f9a1b2c", NicknameGenerator.base("  ", sub))
    }

    @Test
    fun `suffix is underscore plus 4 chars of the sub and stays within 30`() {
        assertEquals("maria_silva_3f9a", NicknameGenerator.withSuffix("maria_silva", sub))
        val long = NicknameGenerator.withSuffix("a".repeat(30), sub)
        assertEquals(30, long.length)
        assertEquals("a".repeat(25) + "_3f9a", long)
    }
}
