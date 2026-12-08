package br.edu.ctforum.moderation.internal

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.UuidEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import org.springframework.http.HttpStatus
import java.time.Instant
import java.util.UUID

enum class CaseStatus {
    OPEN,
    RESOLVED,
    ;

    companion object {
        /** An absent parameter means [OPEN]; anything else that is not a name, empty included, is 400. */
        fun parse(value: String?): CaseStatus {
            if (value == null) return OPEN
            return entries.firstOrNull { it.name == value }
                ?: throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "status must be ${entries.joinToString(" or ")}.")
        }
    }
}

/**
 * The group of reports of one target. Cases and reports are written and aggregated by native SQL
 * ([ReportCaseRepository]) because the unique indexes decide who opens a case and who may report, so the entity is
 * read-only and there is no `Report` entity.
 */
@Entity
@Table(name = "report_case")
class ReportCase(
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, insertable = false, updatable = false)
    val targetType: TargetType,
    @Column(name = "target_id", nullable = false, insertable = false, updatable = false)
    val targetId: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, insertable = false, updatable = false)
    val status: CaseStatus,
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    val createdAt: Instant,
) : UuidEntity()
