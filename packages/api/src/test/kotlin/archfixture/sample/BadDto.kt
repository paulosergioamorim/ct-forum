package archfixture.sample

/** Fixture: data that carries logic in its companion. */
data class BadDto(
    val text: String,
) {
    companion object {
        fun cut(text: String) = text.take(1)
    }
}
