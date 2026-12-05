package archfixture.sample

import archfixture.sample.internal.Hidden

/** Fixture: a contract that shows an implementation. */
interface LeakingContract {
    fun get(): Hidden
}
