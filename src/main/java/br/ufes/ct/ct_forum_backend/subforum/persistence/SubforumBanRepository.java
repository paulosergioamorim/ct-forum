package br.ufes.ct.ct_forum_backend.subforum.persistence;

import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumBan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SubforumBanRepository extends JpaRepository<SubforumBan, UUID> {

	Optional<SubforumBan> findBySubforum_IdAndUser_Id(UUID subforumId, UUID userId);
}
