package layoutfixture.shared.error

import layoutfixture.shared.paging.Page

/** Breaks the rule of the partitions, together with [Page]. */
class Problem(
    val page: Page?,
)
