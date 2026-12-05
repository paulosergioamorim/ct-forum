package archfixture.sample.two.internal

import archfixture.sample.internal.Hidden
import archfixture.sample.one.internal.OneDetail

/** Fixture: a slice reaching into a sibling slice and into its parent. */
class Peeker(
    val sibling: OneDetail,
    val parent: Hidden,
)
