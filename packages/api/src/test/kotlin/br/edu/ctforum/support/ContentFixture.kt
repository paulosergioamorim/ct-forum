package br.edu.ctforum.support

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.ApiException
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Data for the service tests, made through the public services. Not a bean: each suite builds it from its own. */
class ContentFixture(
    private val categories: CategoryServiceImpl,
    private val posts: PostServiceImpl,
    private val profiles: ProfileServiceImpl,
) {
    fun category(): UUID {
        val id = UUID.randomUUID().toString().replace("-", "")
        return categories.create("cat$id", "cat${id.take(20)}", "", null).id
    }

    /** A user with a profile, as `WriteGateFilter` leaves every writer. */
    fun user(username: String? = null): UUID {
        val sub = UUID.randomUUID()
        profiles.ensureProfile(sub, username ?: "u_${sub.toString().take(8)}")
        return sub
    }

    fun publish(
        category: UUID,
        title: String = "Um título",
        body: String = "corpo",
        author: UUID = user(),
    ): UUID = posts.create(category, author, title, body, isStaff = false).id
}

/** A domain rule refused the call with this HTTP [status] and stable [code]. */
fun assertRefused(
    status: Int,
    code: String,
    call: () -> Unit,
) {
    val refused = assertFailsWith<ApiException> { call() }
    assertEquals(status, refused.status.value())
    assertEquals(code, refused.code)
}
