package br.ufes.ct.ct_forum_backend.user.persistence;

import br.ufes.ct.ct_forum_backend.user.domain.UserAccount;
import br.ufes.ct.ct_forum_backend.user.domain.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

	Optional<UserAccount> findByUsername(String username);

	Optional<UserAccount> findByUsernameAndStatus(String username, UserStatus status);

	Optional<UserAccount> findByEmailAndStatus(String email, UserStatus status);

	boolean existsByEmail(String email);

	boolean existsByUsername(String username);
}
