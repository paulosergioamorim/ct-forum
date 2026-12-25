package br.edu.ctforum.shared.error

import org.springframework.http.HttpStatus

/** A domain rule that failed: becomes a problem+json with this status and the stable [code] (plan phase-1 door 7). */
class ApiException(
    val status: HttpStatus,
    val code: String,
    val detail: String,
) : RuntimeException("$code: $detail") {
    init {
        require(code in CODES) { "Undocumented error code: $code" }
    }

    /** The errors that more than one place raises. */
    companion object {
        fun validation(detail: String) = ApiException(HttpStatus.BAD_REQUEST, "validation_failed", detail)

        fun contentRemoved() = ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")

        fun postNotFound() = ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")

        fun commentNotFound() = ApiException(HttpStatus.NOT_FOUND, "comment_not_found", "Comment not found.")

        /** Every `code` a problem may carry. */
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
                "email_type_not_found",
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
                "nickname_mismatch",
                "deletion_already_requested",
                "deletion_not_requested",
                "deletion_in_progress",
                "deletion_not_erased",
                "account_deleted",
                "attachment_not_found",
                "attachment_not_uploaded",
                "attachment_type_not_allowed",
                "attachment_content_mismatch",
                "attachment_not_usable",
                "attachment_too_large",
                "attachment_limit_exceeded",
                "method_not_allowed",
                "not_acceptable",
                "unsupported_media_type",
                "client_error",
                "internal_error",
            )
    }
}
