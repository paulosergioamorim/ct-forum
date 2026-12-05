package br.edu.ctforum.content.category

import java.util.UUID

/** What the other slices may ask about categories. */
interface CategoryService {
    /** 404 `category_not_found` when there is no category with this [id]. */
    fun requireExists(id: UUID)

    /**
     * Guard of every write that contributes to [categoryId] (post, comment, vote): 403 `course_not_allowed` when the
     * category is open only to some courses, the actor has none of them and is not staff. It does not check that the
     * category exists (the caller does).
     */
    fun requireCanContribute(
        categoryId: UUID,
        actorSub: UUID,
        isStaff: Boolean,
    )
}
