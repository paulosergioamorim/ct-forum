package archfixture.sample

/** Fixture: a top-level function in a root. */
fun badFunction() = 1

/** Fixture: a second one, so that allowing the first by name does not allow the file. */
fun otherBadFunction() = 2
