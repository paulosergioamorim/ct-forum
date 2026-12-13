package br.edu.ctforum.loadtest.scenarios

import br.edu.ctforum.loadtest.Seed
import br.edu.ctforum.loadtest.authorized
import io.gatling.javaapi.core.CoreDsl.RawFileBody
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status

/** `bodies/pixel.png` is a valid 69 bytes PNG: the API checks the signature of what it finds in the storage. */
private const val PIXEL_SIZE = 69

private val requestUpload =
    exec(
        http("attachment request")
            .post("/api/v1/attachments")
            .headers(authorized)
            .asJson()
            .body(StringBody("""{"fileName": "pixel.png", "contentType": "image/png", "size": $PIXEL_SIZE}"""))
            .check(
                status().`is`(201),
                jsonPath("$.id").saveAs("attachmentId"),
                jsonPath("$.uploadUrl").saveAs("uploadUrl"),
                jsonPath("$.uploadHeaders['If-None-Match']").saveAs("ifNoneMatch"),
            ),
    )

private val sendToStorage =
    exec(
        http("attachment upload")
            .put("#{uploadUrl}")
            .header("Content-Type", "image/png")
            .header("If-None-Match", "#{ifNoneMatch}")
            .body(RawFileBody("bodies/pixel.png"))
            .check(status().`is`(200)),
    )

private val confirmUpload =
    exec(
        http("attachment confirm")
            .post("/api/v1/attachments/#{attachmentId}/confirm")
            .headers(authorized)
            .check(status().`is`(200)),
    )

private val postWithAttachment =
    exec { it.set("categoryId", Seed.categoryIds.random()) }
        .exec(
            http("post with attachment")
                .post("/api/v1/categories/#{categoryId}/posts")
                .headers(authorized)
                .asJson()
                .body(StringBody("""{"title": "Loadtest file", "attachmentIds": ["#{attachmentId}"]}"""))
                .check(status().`is`(201)),
        )

val attachAFile = requestUpload.exec(sendToStorage).exec(confirmUpload).exec(postWithAttachment)
