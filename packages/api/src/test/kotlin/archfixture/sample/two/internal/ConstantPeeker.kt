package archfixture.sample.two.internal

import archfixture.sample.one.internal.ONE_LIMIT

/** Fixture: a constant of a sibling slice, which the compiler inlines. */
class ConstantPeeker {
    val limit = ONE_LIMIT
}
