package br.edu.ctforum.shared.markdown

/** A body as a request sends it. */
data class MarkdownSource(
    val raw: String,
) {
    /**
     * [raw] without the blank lines at the start and the space at the end: the indentation of the first line stays,
     * because it means code (AD-042).
     */
    val trimmed: String
        get() {
            val end = raw.trimEnd()
            val first = end.indexOfFirst { !it.isWhitespace() }
            if (first < 0) return ""
            return end.substring(end.lastIndexOfAny(charArrayOf('\n', '\r'), first) + 1)
        }
}
