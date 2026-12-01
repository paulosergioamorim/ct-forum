package br.edu.ctforum.moderation

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.moderation.internal.CaseStatus
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.util.UUID

/** Pure rules of reports and their cases (AD-003, AD-014): no I/O, so unit tests reach every branch. */
object ReportPolicy {
    /** Reporting your own content is refused first (criterion 38); then the content must be `ACTIVE` (criterion 39). */
    fun requireReportable(
        authorSub: UUID,
        reporterSub: UUID,
        status: ContentStatus,
    ) {
        if (authorSub == reporterSub) {
            throw ApiException(HttpStatus.FORBIDDEN, "cannot_report_own", "You cannot report your own content.")
        }
        ContentPolicy.requireActive(status)
    }

    fun alreadyReported() = ApiException(HttpStatus.CONFLICT, "already_reported", "You already reported this content.")

    /** `ACTIONED` needs a `reason` of 3 to 300 characters (criteria 49-50); `DISMISSED` ignores it (criterion 48). */
    fun requireValidResolution(
        outcome: ReportOutcome,
        reason: String?,
    ) {
        if (outcome == ReportOutcome.ACTIONED && (reason == null || reason.length !in 3..300)) {
            throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "Removing needs a reason of 3 to 300 characters.")
        }
    }

    /** The case life cycle is `OPEN` -> `RESOLVED` and no way back (criterion 51). */
    fun requireOpen(status: CaseStatus) {
        if (status != CaseStatus.OPEN) throw alreadyResolved()
    }

    fun alreadyResolved() = ApiException(HttpStatus.CONFLICT, "report_already_resolved", "This report was already resolved.")

    fun notFound() = ApiException(HttpStatus.NOT_FOUND, "report_not_found", "Report not found.")
}
