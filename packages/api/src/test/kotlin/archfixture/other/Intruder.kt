package archfixture.other

import archfixture.sample.internal.Hidden

/** Fixture: another unit reaching into `internal`. */
class Intruder(
    val hidden: Hidden,
)
