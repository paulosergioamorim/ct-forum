package br.edu.ctforum.moderation.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface ReportCaseRepository : JpaRepository<ReportCase, UUID> {
    /**
     * The id of the target's OPEN case, created when missing. The no-op `DO UPDATE` makes `RETURNING` answer in both
     * cases and keeps the row locked until the transaction ends; a concurrent first report waits on the unique index
     * and joins the same case (criterion 36).
     */
    @Query(
        value =
            "INSERT INTO report_case (id, target_type, target_id, status, created_at) " +
                "VALUES (uuidv7(), :type, :target, 'OPEN', now()) " +
                "ON CONFLICT (target_type, target_id) WHERE status = 'OPEN' DO UPDATE SET target_id = EXCLUDED.target_id " +
                "RETURNING id",
        nativeQuery = true,
    )
    fun openOrGet(
        @Param("type") type: String,
        @Param("target") target: UUID,
    ): UUID

    /** One report per user and target, across cases (criterion 37): 1 when inserted, 0 when the user already reported it. */
    @Modifying
    @Query(
        value =
            "INSERT INTO report (id, case_id, target_type, target_id, reporter_sub, reason, details, created_at) " +
                "VALUES (uuidv7(), :caseId, :type, :target, :reporter, :reason, :details, now()) " +
                "ON CONFLICT (reporter_sub, target_type, target_id) DO NOTHING",
        nativeQuery = true,
    )
    fun insertReportIfAbsent(
        @Param("caseId") caseId: UUID,
        @Param("type") type: String,
        @Param("target") target: UUID,
        @Param("reporter") reporter: UUID,
        @Param("reason") reason: String,
        @Param("details") details: String?,
    ): Int
}
