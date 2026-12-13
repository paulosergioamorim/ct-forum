package br.edu.ctforum.loadtest.scenarios

import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.authorized
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status

private val createPost =
    exec { it.set("categoryId", Seed.categoryIds.random()) }
        .exec(
            http("write post")
                .post("/api/v1/categories/#{categoryId}/posts")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"title": "Loadtest write", "body": "Post escrito pela carga"}"""))
                .check(status().`is`(201)),
        )

private val createComment =
    exec { it.set("postId", Seed.postIds.random()) }
        .exec(
            http("write comment")
                .post("/api/v1/posts/#{postId}/comments")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"body": "Comentário escrito pela carga"}"""))
                .check(status().`is`(201)),
        )

val writePostAndComment = createPost.exec(createComment)

/** Everyone votes on the same post: the same row is written by many requests at once. */
val voteOnTheSamePost =
    exec { it.set("postId", Seed.postIds.first()) }
        .exec(
            http("vote")
                .put("/api/v1/posts/#{postId}/vote")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"value": 1}"""))
                .check(status().`is`(200)),
        ).exec(
            http("remove vote")
                .delete("/api/v1/posts/#{postId}/vote")
                .headers(authorized)
                .check(status().`is`(200)),
        )
