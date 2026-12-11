package archfixture.sample

/** Fixture: a contract with a function another unit calls, one it calls leaving an argument out, and one it does not. */
interface Called {
    fun used()

    fun usedWithDefault(times: Int = 1)

    fun unused()
}
