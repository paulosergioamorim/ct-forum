package br.edu.ctforum.shared.paging

import br.edu.ctforum.shared.error.ApiException
import org.junit.jupiter.api.Test
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private enum class Kind { TOP, HOT }

/** The one codec of every cursor (plan api-unified-cursor, criteria 2, 3, 5, 6), no Spring. */
class CursorTest {
    private val cursor = Cursor()
    private val id = UUID.fromString("0192a3b4-c5d6-7e8f-9a0b-1c2d3e4f5a6b")

    private fun url(text: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())

    private fun assertInvalid(text: String) {
        val refused = assertFailsWith<ApiException>(text) { cursor.decode(url(text), Kind.TOP, 1) }
        assertEquals("invalid_cursor", refused.code, text)
    }

    @Test
    fun `criterion 3 - what is encoded is decoded with the same values and id`() {
        val decoded = cursor.decode(cursor.encode(Kind.TOP, -3, id), Kind.TOP, 1)
        assertEquals(listOf("-3"), decoded.values)
        assertEquals(id, decoded.id)
    }

    @Test
    fun `criterion 3 - the kind is its name in lower case, in base64url without padding`() {
        val text = String(Base64.getUrlDecoder().decode(cursor.encode(Kind.HOT, 1.5E-7, id)))
        assertEquals("hot:1.5E-7:$id", text)
        assertEquals(false, cursor.encode(Kind.TOP, id).contains("="))
    }

    @Test
    fun `criterion 3 - a part that holds the separator is refused on encode`() {
        assertFailsWith<IllegalArgumentException> { cursor.encode(Kind.TOP, "a:b", id) }
    }

    @Test
    fun `criterion 2 - a cursor of another kind, another arity, a bad id or no base64url is invalid_cursor`() {
        assertInvalid("hot:3:$id")
        assertInvalid("top:$id")
        assertInvalid("top:1:2:$id")
        assertInvalid("top:3:1-1-1-1-1")
        assertInvalid("top:3:${id.toString().uppercase()}")
        assertInvalid("$id")
        assertInvalid("")
        assertEquals("invalid_cursor", assertFailsWith<ApiException> { cursor.decode("%%%", Kind.TOP, 1) }.code)
    }
}
