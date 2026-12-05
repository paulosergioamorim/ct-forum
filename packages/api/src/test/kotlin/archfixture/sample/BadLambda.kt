package archfixture.sample

/** Fixture: logic held as a value by a companion. */
data class BadLambda(
    val text: String,
) {
    companion object {
        val cut: (String) -> String = { it.take(1) }
    }
}
