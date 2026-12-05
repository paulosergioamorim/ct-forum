package br.edu.ctforum.moderation.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface ModerationActionRepository : JpaRepository<ModerationAction, UUID> {
    /** The actions on the user [sub] and on the given posts and comments, oldest first. One statement. */
    @Query(
        """
        SELECT a FROM ModerationAction a
        WHERE (a.targetType = br.edu.ctforum.moderation.internal.TargetType.USER AND a.targetId = :sub)
            OR (a.targetType = br.edu.ctforum.moderation.internal.TargetType.POST AND a.targetId IN :posts)
            OR (a.targetType = br.edu.ctforum.moderation.internal.TargetType.COMMENT AND a.targetId IN :comments)
        ORDER BY a.createdAt, a.id
        """,
    )
    fun findSuffered(
        @Param("sub") sub: UUID,
        @Param("posts") postIds: Collection<UUID>,
        @Param("comments") commentIds: Collection<UUID>,
    ): List<ModerationAction>
}
