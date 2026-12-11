package archfixture.other.internal

import archfixture.sample.Called

/** Fixture: the other unit that calls. */
class Caller(
    private val called: Called,
) {
    fun call() {
        called.used()
        called.usedWithDefault()
    }
}
