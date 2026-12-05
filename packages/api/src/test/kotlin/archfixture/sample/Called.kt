package archfixture.sample

/** Fixture: a contract with one function another unit calls and one it does not. */
interface Called {
    fun used()

    fun unused()
}
