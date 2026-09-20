package br.ufes.ct.ct_forum_backend.subforum.persistence;

import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumMembership;
import br.ufes.ct.ct_forum_backend.subforum.domain.SubforumMembershipRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SubforumMembershipRepository extends JpaRepository<SubforumMembership, UUID> {

	Optional<SubforumMembership> findBySubforum_IdAndUser_IdAndRole(UUID subforumId, UUID userId,
			SubforumMembershipRole role);
}
