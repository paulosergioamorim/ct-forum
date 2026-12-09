package br.edu.ctforum.shared

import java.util.UUID

/**
 * The opaque cursor of every paged list: base64url without padding of `kind:value:...:id`, the id last. The kind says
 * which list the cursor belongs to, so a list refuses the cursor of another one.
 */
interface Cursor {
    /** The cursor that resumes after the row with [parts] (the keyset values, then its id). [kind] is written as its lower case name. */
    fun encode(
        kind: Enum<*>,
        vararg parts: Any,
    ): String

    /**
     * What [encode] put in [cursor]: 400 `invalid_cursor` for anything that is not base64url, is of another [kind], does
     * not hold [values] keyset values before the id, or does not end in a canonical UUID.
     */
    fun decode(
        cursor: String,
        kind: Enum<*>,
        values: Int,
    ): DecodedCursor

    /** The 400 `invalid_cursor` to throw when a keyset value of a decoded cursor is not a valid number. */
    fun invalid(): ApiException
}

/** [values] are the keyset values as written, in order; [id] is the id of the last row sent. */
data class DecodedCursor(
    val values: List<String>,
    val id: UUID,
)
