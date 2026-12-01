package br.edu.ctforum.profile.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface UserProfileRepository : JpaRepository<UserProfile, UUID> {
    /** Returns 0 when the sub already has a row or the nickname is taken (case-insensitive); never throws on either. */
    @Modifying
    @Query(
        value = "INSERT INTO user_profile (sub, nickname, created_at) VALUES (:sub, :nickname, now()) ON CONFLICT DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("sub") sub: UUID,
        @Param("nickname") nickname: String,
    ): Int
}
