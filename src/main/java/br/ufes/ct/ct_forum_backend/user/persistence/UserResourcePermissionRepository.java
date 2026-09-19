package br.ufes.ct.ct_forum_backend.user.persistence;

import br.ufes.ct.ct_forum_backend.user.domain.Permission;
import br.ufes.ct.ct_forum_backend.user.domain.ResourceType;
import br.ufes.ct.ct_forum_backend.user.domain.UserResourcePermission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserResourcePermissionRepository extends JpaRepository<UserResourcePermission, UUID> {

	Optional<UserResourcePermission> findByUser_IdAndResourceTypeAndResourceIdAndPermission(
			UUID userId, ResourceType resourceType, UUID resourceId, Permission permission);
}
