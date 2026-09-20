package br.ufes.ct.ct_forum_backend.subforum.persistence;

import br.ufes.ct.ct_forum_backend.subforum.domain.Subforum;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SubforumRepository extends JpaRepository<Subforum, UUID> {

	Optional<Subforum> findBySlug(String slug);

	boolean existsBySlug(String slug);
}
