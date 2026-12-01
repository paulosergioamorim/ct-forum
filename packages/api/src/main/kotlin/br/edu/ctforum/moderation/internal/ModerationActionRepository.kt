package br.edu.ctforum.moderation.internal

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ModerationActionRepository : JpaRepository<ModerationAction, UUID>
