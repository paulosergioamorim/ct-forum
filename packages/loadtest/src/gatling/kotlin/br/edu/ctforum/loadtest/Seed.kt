package br.edu.ctforum.loadtest

import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.repeat
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.util.concurrent.CopyOnWriteArrayList

const val SEEDERS = 10
private const val CATEGORIES = 3
private const val POSTS_PER_SEEDER = 20
private const val COMMENTS_PER_POST = 5

/** Ids created by the seed, read by the scenarios that run after it. */
object Seed {
    val categoryIds = CopyOnWriteArrayList<String>()
    val postIds = CopyOnWriteArrayList<String>()

    val requestNames = listOf("seed category", "seed post", "seed comment")

    // A new run never meets the slugs of an earlier one.
    private val run = System.currentTimeMillis()

    private val createCategory =
        exec(
            http("seed category")
                .post("/api/v1/categories")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"name": "Loadtest #{n} $run", "slug": "loadtest-$run-#{n}"}"""))
                .check(status().`is`(201), jsonPath("$.id").saveAs("categoryId")),
        ).exec { session ->
            categoryIds.add(session.getString("categoryId"))
            session
        }

    private val createPost =
        exec { it.set("categoryId", categoryIds.random()) }
            .exec(
                http("seed post")
                    .post("/api/v1/categories/#{categoryId}/posts")
                    .headers(authorized)
                    .asJson()
                    .body(StringBody("""{"title": "Loadtest post $run", "body": "Texto do **post** de carga"}"""))
                    .check(status().`is`(201), jsonPath("$.id").saveAs("postId")),
            ).exec { session ->
                postIds.add(session.getString("postId"))
                session
            }

    private val createComment =
        exec(
            http("seed comment")
                .post("/api/v1/posts/#{postId}/comments")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"body": "Comentário de carga"}"""))
                .check(status().`is`(201)),
        )

    val categories =
        scenario("seed categories")
            .exec(loginAs("admin"))
            .exec(repeat(CATEGORIES, "n").on(createCategory))

    val content =
        scenario("seed content")
            .exec(loginAs("admin"))
            .exec(repeat(POSTS_PER_SEEDER).on(createPost.exec(repeat(COMMENTS_PER_POST).on(createComment))))
}
