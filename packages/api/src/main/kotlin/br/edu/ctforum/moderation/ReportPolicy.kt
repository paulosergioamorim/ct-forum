package br.edu.ctforum.moderation

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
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
}
