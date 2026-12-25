package br.edu.ctforum.shared.paging

import org.springframework.data.domain.Slice

/** A page of any list paged by cursor; [nextCursor] is null on the last page. */
data class CursorPage<T>(
    val items: List<T>,
    val nextCursor: String?,
)

/** The cursor that resumes after the last row kept, or null when nothing is left. */
fun <R : Any> Slice<R>.nextCursor(cursorOf: (R) -> String): String? = if (hasNext()) cursorOf(content.last()) else null
