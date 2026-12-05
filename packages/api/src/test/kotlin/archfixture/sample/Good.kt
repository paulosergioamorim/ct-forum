package archfixture.sample

const val GOOD_LIMIT = 1

/** Fixtures that pass. */
interface GoodContract {
    fun get(): GoodData
}

data class GoodData(
    val state: GoodState,
) {
    companion object {
        const val MAX = 1
    }
}

enum class GoodState { ON }

annotation class GoodMark

sealed interface GoodDecision {
    data object Yes : GoodDecision
}
