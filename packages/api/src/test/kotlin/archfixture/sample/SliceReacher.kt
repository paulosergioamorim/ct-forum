package archfixture.sample

import archfixture.sample.one.internal.OneDetail

/** Fixture: a parent root that depends on the `internal` of a slice. */
interface SliceReacher {
    fun get(): OneDetail
}
