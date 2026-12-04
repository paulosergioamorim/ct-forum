package br.edu.ctforum.shared

import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/**
 * Single place that builds the RFC 9457 error body with the stable `code` (plan door 3).
 * `type` is omitted: RFC 9457 defines an absent `type` as `about:blank`.
 */
@Component
class ProblemWriter(
    private val mapper: JsonMapper,
) {
    fun problem(
        status: HttpStatus,
        title: String,
        detail: String,
        code: String = codeFor(status.value()),
    ): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).also {
            it.title = title
            it.setProperty("code", code)
        }

    /** Completes a body Spring built for a framework exception (405, 406, 415, 400...) with `title`, `detail` and `code`. */
    fun enrich(
        body: ProblemDetail,
        status: HttpStatus,
    ): ProblemDetail {
        if (body.title == null) body.title = status.reasonPhrase
        if (body.detail == null) body.detail = status.reasonPhrase
        body.setProperty("code", codeFor(status.value()))
        return body
    }

    /** For code that runs outside MVC (security filters), where @RestControllerAdvice does not apply. */
    fun write(
        response: HttpServletResponse,
        status: HttpStatus,
        title: String,
        detail: String,
        code: String = codeFor(status.value()),
    ) {
        response.status = status.value()
        response.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
        response.characterEncoding = "UTF-8"
        response.writer.write(mapper.writeValueAsString(problem(status, title, detail, code)))
    }

    companion object {
        val CODES =
            listOf(
                "validation_failed",
                "html_not_allowed",
                "image_not_allowed",
                "link_not_allowed",
                "unauthenticated",
                "forbidden",
                "not_found",
                "nickname_taken",
                "category_not_found",
                "category_name_taken",
                "category_slug_taken",
                "post_not_found",
                "comment_not_found",
                "user_not_found",
                "not_author",
                "user_banned",
                "content_removed",
                "max_depth_exceeded",
                "cannot_ban_self",
                "edit_window_closed",
                "course_not_found",
                "course_name_taken",
                "course_not_allowed",
                "invalid_cursor",
                "cannot_report_own",
                "already_reported",
                "report_not_found",
                "report_already_resolved",
                "notification_not_found",
                "rate_limited",
                "not_implemented",
                "method_not_allowed",
                "not_acceptable",
                "unsupported_media_type",
                "client_error",
                "internal_error",
            )

        fun codeFor(status: Int): String =
            when (status) {
                400 -> "validation_failed"
                401 -> "unauthenticated"
                403 -> "forbidden"
                404 -> "not_found"
                405 -> "method_not_allowed"
                406 -> "not_acceptable"
                415 -> "unsupported_media_type"
                500 -> "internal_error"
                in 400..499 -> "client_error"
                else -> "internal_error"
            }
    }
}
