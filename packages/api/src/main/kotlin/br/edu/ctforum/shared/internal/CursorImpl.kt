package br.edu.ctforum.shared.internal

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.Cursor
import br.edu.ctforum.shared.DecodedCursor
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.util.Base64
import java.util.UUID

private const val SEPARATOR = ':'
private val UUID_SHAPE = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

@Component
class CursorImpl : Cursor {
    override fun encode(
        kind: Enum<*>,
        vararg parts: Any,
    ): String {
        val fields = listOf(tag(kind)) + parts.map { it.toString() }
        require(fields.none { SEPARATOR in it }) { "A cursor part holds '$SEPARATOR': $fields" }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(fields.joinToString("$SEPARATOR").toByteArray())
    }

    override fun decode(
        cursor: String,
        kind: Enum<*>,
        values: Int,
    ): DecodedCursor {
        val fields = text(cursor).split(SEPARATOR)
        val id = fields.last()
        if (fields.size != values + 2 || fields.first() != tag(kind) || !UUID_SHAPE.matches(id)) throw invalid()
        return DecodedCursor(fields.subList(1, fields.size - 1), UUID.fromString(id))
    }

    override fun invalid() = ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")

    private fun tag(kind: Enum<*>) = kind.name.lowercase()

    private fun text(cursor: String): String =
        try {
            String(Base64.getUrlDecoder().decode(cursor))
        } catch (_: IllegalArgumentException) {
            throw invalid()
        }
}
