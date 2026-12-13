package br.edu.ctforum.loadtest.scenarios

import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.authorized
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status

private fun get(
    name: String,
    path: String,
) = http(name).get(path).headers(authorized).check(status().`is`(200))

private val feedFirstPage =
    exec(get("feed new", "/api/v1/posts?sort=new").check(jsonPath("$.nextCursor").saveAs("cursor")))
        .exec(get("feed top", "/api/v1/posts?sort=top"))
        .exec(get("feed hot", "/api/v1/posts?sort=hot"))

private val feedNextPage = exec(get("feed next page", "/api/v1/posts?sort=new&cursor=#{cursor}"))

private val onePost =
    exec { it.set("postId", Seed.postIds.random()) }
        .exec(get("post", "/api/v1/posts/#{postId}"))
        .exec(get("comments", "/api/v1/posts/#{postId}/comments"))

private val around =
    exec(get("search", "/api/v1/posts/search?q=loadtest"))
        .exec(get("categories", "/api/v1/categories"))
        .exec(get("unread count", "/api/v1/notifications/unread-count"))

val readFeed = feedFirstPage.exec(feedNextPage).exec(onePost).exec(around)
