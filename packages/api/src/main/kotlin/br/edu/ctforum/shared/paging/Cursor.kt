package br.edu.ctforum.shared.paging

import br.edu.ctforum.shared.error.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.util.Base64
import java.util.UUID

private const val SEPARATOR = ':'
private val UUID_SHAPE = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/**
 * The opaque cursor of every paged list: base64url without padding of `kind:value:...:id`, the id last. The kind says
 * which list the cursor belongs to, so a list refuses the cursor of another one.
 */
@Component
class Cursor {
    /** The cursor that resumes after the row with [parts] (the keyset values, then its id). [kind] is written as its lower case name. */
    fun encode(
        kind: Enum<*>,
        vararg parts: Any,
    ): String {
        val fields = listOf(tag(kind)) + parts.map { it.toString() }
        require(fields.none { SEPARATOR in it }) { "A cursor part holds '$SEPARATOR': $fields" }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(fields.joinToString("$SEPARATOR").toByteArray())
    }

    /**
     * What [encode] put in [cursor]: 400 `invalid_cursor` for anything that is not base64url, is of another [kind], does
     * not hold [values] keyset values before the id, or does not end in a canonical UUID.
     */
    fun decode(
        cursor: String,
        kind: Enum<*>,
        values: Int,
    ): DecodedCursor {
        val fields = text(cursor).split(SEPARATOR)
        val id = fields.last()
        if (fields.size != values + 2 || fields.first() != tag(kind) || !UUID_SHAPE.matches(id)) throw invalid()
        return DecodedCursor(fields.subList(1, fields.size - 1), UUID.fromString(id))
    }

    /** The 400 `invalid_cursor` to throw when a keyset value of a decoded cursor is not a valid number. */
    fun invalid() = ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")

    private fun tag(kind: Enum<*>) = kind.name.lowercase()

    private fun text(cursor: String): String =
        try {
            String(Base64.getUrlDecoder().decode(cursor))
        } catch (_: IllegalArgumentException) {
            throw invalid()
        }
}

/** [values] are the keyset values as written, in order; [id] is the id of the last row sent. */
data class DecodedCursor(
    val values: List<String>,
    val id: UUID,
)
